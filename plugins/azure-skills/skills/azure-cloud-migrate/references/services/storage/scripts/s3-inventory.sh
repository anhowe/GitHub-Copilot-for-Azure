#!/usr/bin/env bash
# s3-inventory.sh
# Prints a read-only inventory of Amazon S3 usage under a folder as Markdown: the evidence
# for the Assess phase of the S3 to Azure Blob Storage scenario. Detection rules come from
# s3-patterns.txt next to this script. s3-inventory.ps1 reads the same file and prints the
# same output.
#
# Sections, in order: S3 calls by API, SDKs, Abstraction, Buckets, Signals, Tests, Out of
# scope. Each finding is "- path:line: text" under a "### label" heading, sorted by path
# (byte order) and line number. Findings in test files are listed under Tests, except Out
# of scope findings. The text is the matched line, trimmed and cut to 160 bytes.
#
# The scan only reads files. It skips the directories listed in s3-patterns.txt, the
# scenario's <root-name>-azure artifact folder, symbolic links, paths that contain control
# characters, and binary files (files with a NUL byte before their last byte).
#
# Usage:
#   bash s3-inventory.sh [root]        # root defaults to the current folder
#
# Exit codes: 0 = scan completed, with or without findings; 1 = scan failure;
#             2 = invalid arguments or root folder not found.

set -euo pipefail
export LC_ALL=C
unset CDPATH

MAX_TEXT_BYTES=160
SECTION_KEYS=(calls sdks abstraction buckets signals tests out-of-scope)
SECTION_TITLES=("S3 calls by API" "SDKs" "Abstraction" "Buckets" "Signals" "Tests" "Out of scope")
TAB=$'\t'
WS=$' \t'
BOM=$'\xef\xbb\xbf'

usage() {
    echo "Usage: bash s3-inventory.sh [root]"
}

fail() {
    echo "s3-inventory: $1" >&2
    exit 1
}

while [ $# -gt 0 ]; do
    case "$1" in
        -h|--help) usage; exit 0 ;;
        --) shift; break ;;
        -?*) echo "s3-inventory: unknown option: $1" >&2; usage >&2; exit 2 ;;
        *) break ;;
    esac
done
if [ $# -gt 1 ]; then
    echo "s3-inventory: expected at most one root folder" >&2
    usage >&2
    exit 2
fi
ROOT=${1-.}

case "${BASH_SOURCE[0]}" in
    */*) SCRIPT_DIR=${BASH_SOURCE[0]%/*} ;;
    *) SCRIPT_DIR=. ;;
esac
PATTERNS_FILE="$(cd -- "$SCRIPT_DIR" && pwd)/s3-patterns.txt"
[ -f "$PATTERNS_FILE" ] || fail "pattern file not found: $PATTERNS_FILE"

if [ -z "$ROOT" ] || [ ! -d "$ROOT" ] || ! cd -- "$ROOT" 2>/dev/null; then
    echo "s3-inventory: root folder not found: $ROOT" >&2
    exit 2
fi
ARTIFACT_DIR=""
if [ -n "${PWD##*/}" ]; then
    ARTIFACT_DIR="${PWD##*/}-azure"
fi

# --- Read s3-patterns.txt -----------------------------------------------------------------

SKIP_DIRS=()
SCOPE_NAMES=()   # one entry per scope record
SCOPE_RES=()
SKIP_FILE_RES=()
TEST_RES=()
G_SECTION=()     # one entry per group (section + label)
G_LABEL=()
G_SCOPES=()
P_GROUP=()       # one entry per finding record
P_RE=()

record_re="^([^$WS]+)[$WS]+([^$WS]+)[$WS]+(.*[^$WS])\$"
finding_re="^([^$WS]+)[$WS]+(.*)\$"
line_no=0
while IFS= read -r line || [ -n "$line" ]; do
    line_no=$((line_no + 1))
    line=${line%$'\r'}
    line=${line#"${line%%[!$WS]*}"}
    line=${line%"${line##*[!$WS]}"}
    case $line in ''|'#'*) continue ;; esac
    [[ $line =~ $record_re ]] || fail "s3-patterns.txt:$line_no: expected at least three fields"
    kind=${BASH_REMATCH[1]}
    name=${BASH_REMATCH[2]}
    value=${BASH_REMATCH[3]//\\t/$TAB}
    case $kind in
        skip-dir)
            set -f
            for dir in ${BASH_REMATCH[3]}; do SKIP_DIRS+=("$dir"); done
            set +f
            ;;
        scope) SCOPE_NAMES+=("$name"); SCOPE_RES+=("$value") ;;
        skip-file) SKIP_FILE_RES+=("$value") ;;
        test-path) TEST_RES+=("$value") ;;
        calls|sdks|abstraction|buckets|signals|tests|out-of-scope)
            [[ ${BASH_REMATCH[3]} =~ $finding_re ]] || fail "s3-patterns.txt:$line_no: expected scopes and a regex"
            scopes=${BASH_REMATCH[1]}
            regex=${BASH_REMATCH[2]//\\t/$TAB}
            g=0
            while [ $g -lt ${#G_LABEL[@]} ]; do
                if [ "${G_SECTION[g]}" = "$kind" ] && [ "${G_LABEL[g]}" = "$name" ]; then break; fi
                g=$((g + 1))
            done
            if [ $g -eq ${#G_LABEL[@]} ]; then
                G_SECTION+=("$kind")
                G_LABEL+=("$name")
                G_SCOPES+=("$scopes")
            elif [ "${G_SCOPES[g]}" != "$scopes" ]; then
                fail "s3-patterns.txt:$line_no: $kind $name must list the scopes ${G_SCOPES[g]}"
            fi
            P_GROUP+=("$g")
            P_RE+=("$regex")
            ;;
        *) fail "s3-patterns.txt:$line_no: unknown record type: $kind" ;;
    esac
done < "$PATTERNS_FILE"

[ ${#SCOPE_RES[@]} -gt 0 ] || fail "s3-patterns.txt: no scope records"
[ ${#P_RE[@]} -gt 0 ] || fail "s3-patterns.txt: no finding records"

SCOPE_LIST=" "   # unique scope names
for name in "${SCOPE_NAMES[@]}"; do
    case $SCOPE_LIST in *" $name "*) ;; *) SCOPE_LIST+="$name " ;; esac
done
for ((g = 0; g < ${#G_LABEL[@]}; g++)); do
    for scope in ${G_SCOPES[g]//,/ }; do
        case "$SCOPE_LIST any " in
            *" $scope "*) ;;
            *) fail "s3-patterns.txt: ${G_SECTION[g]} ${G_LABEL[g]} uses an unknown scope: $scope" ;;
        esac
    done
done

# grep_args <regex>...: sets GREP_ARGS to "-e <regex>" pairs.
grep_args() {
    GREP_ARGS=()
    local re
    for re in "$@"; do GREP_ARGS+=(-e "$re"); done
}

# Fails with the first invalid regex. grep exits 2 for an invalid regex and 1 for no match.
check_regexes() {
    local re status=0
    grep_args "$@"
    grep -E "${GREP_ARGS[@]}" </dev/null >/dev/null 2>&1 || status=$?
    [ $status -le 1 ] && return 0
    for re in "$@"; do
        status=0
        grep -E -e "$re" </dev/null >/dev/null 2>&1 || status=$?
        [ $status -le 1 ] || fail "invalid regex in s3-patterns.txt: $re"
    done
    fail "invalid regex in s3-patterns.txt"
}
check_regexes "${SCOPE_RES[@]}" ${SKIP_FILE_RES[@]+"${SKIP_FILE_RES[@]}"} ${TEST_RES[@]+"${TEST_RES[@]}"} "${P_RE[@]}"

# grep_files <option>... -- <file>...: runs grep with the options, then GREP_ARGS, over the
# files in batches that keep each command line short. Unreadable files are skipped. If grep
# itself fails, prints an empty file name, which every reader treats as a scan failure.
grep_files() {
    local options=() batch=() size=0 status
    while [ "$1" != -- ]; do options+=("$1"); shift; done
    shift
    while [ $# -gt 0 ]; do
        batch+=("$1")
        size=$((size + ${#1} + 1))
        shift
        if [ $size -ge 65536 ] || [ $# -eq 0 ]; then
            status=0
            grep "${options[@]}" "${GREP_ARGS[@]}" -- "${batch[@]}" || status=$?
            [ $status -le 2 ] || printf '\0\n'
            batch=()
            size=0
        fi
    done
}

# --- Find the files in scope --------------------------------------------------------------

FIND_ARGS=(. -mindepth 1)
if [ ${#SKIP_DIRS[@]} -gt 0 ]; then
    FIND_ARGS+=( \( -type d \( )
    for ((i = 0; i < ${#SKIP_DIRS[@]}; i++)); do
        [ $i -eq 0 ] || FIND_ARGS+=(-o)
        FIND_ARGS+=(-name "${SKIP_DIRS[i]}")
    done
    FIND_ARGS+=( \) -prune \) -o )
fi
FIND_ARGS+=(-type f -print0)

ALL_PATHS=()
while IFS= read -r -d '' path; do
    path=${path#./}
    case $path in *[[:cntrl:]]*) continue ;; esac
    if [ -n "$ARTIFACT_DIR" ]; then
        case $path in "$ARTIFACT_DIR"/*) continue ;; esac
    fi
    ALL_PATHS+=("$path")
done < <(find "${FIND_ARGS[@]}")

# skip_files: drops paths that match a skip-file regex.
skip_files() {
    if [ ${#SKIP_FILE_RES[@]} -eq 0 ]; then
        cat
    else
        grep_args "${SKIP_FILE_RES[@]}"
        grep -v -E "${GREP_ARGS[@]}" || true
    fi
}

FILES=()
if [ ${#ALL_PATHS[@]} -gt 0 ]; then
    grep_args "${SCOPE_RES[@]}"
    while IFS= read -r path; do
        FILES+=("$path")
    done < <(printf '%s\n' "${ALL_PATHS[@]}" | { grep -E "${GREP_ARGS[@]}" || true; } | skip_files | sort)
fi

# --- Find candidate files: text files with at least one matching line ---------------------

CANDIDATES=()
if [ ${#FILES[@]} -gt 0 ]; then
    grep_args "${P_RE[@]}"
    MATCHED=()
    while IFS= read -r -d '' path; do
        [ -n "$path" ] || fail "grep failed while scanning $PWD"
        MATCHED+=("$path")
    done < <(grep_files -l -a -s --null -E -- "${FILES[@]}")
    # Binary files have a NUL byte before their last byte, so they hold two or more
    # NUL-terminated records.
    if [ ${#MATCHED[@]} -gt 0 ]; then
        while IFS= read -r -d '' path && IFS= read -r records; do
            [ -n "$path" ] || fail "grep failed while scanning $PWD"
            [ "$records" -ge 2 ] || CANDIDATES+=("$path")
        done < <(GREP_ARGS=(-e ""); grep_files -c -z -a -s -H --null -- "${MATCHED[@]}")
    fi
fi

CAND_SCOPES=()   # per candidate: " scope scope "
CAND_TEST=()     # per candidate: 1 for a test file
for ((i = 0; i < ${#CANDIDATES[@]}; i++)); do
    CAND_SCOPES[i]=" any "
    CAND_TEST[i]=0
done
if [ ${#CANDIDATES[@]} -gt 0 ]; then
    for scope in $SCOPE_LIST; do
        res=()
        for ((j = 0; j < ${#SCOPE_NAMES[@]}; j++)); do
            [ "${SCOPE_NAMES[j]}" = "$scope" ] && res+=("${SCOPE_RES[j]}")
        done
        grep_args "${res[@]}"
        while IFS=: read -r index _; do
            CAND_SCOPES[index - 1]+="$scope "
        done < <(printf '%s\n' "${CANDIDATES[@]}" | grep -n -E "${GREP_ARGS[@]}" || true)
    done
    if [ ${#TEST_RES[@]} -gt 0 ]; then
        grep_args "${TEST_RES[@]}"
        while IFS=: read -r index _; do
            CAND_TEST[index - 1]=1
        done < <(printf '%s\n' "${CANDIDATES[@]}" | grep -n -E "${GREP_ARGS[@]}" || true)
    fi
fi

# --- Search each group --------------------------------------------------------------------

# format_text <line-number>: trims TEXT and cuts it to MAX_TEXT_BYTES without splitting a
# UTF-8 character, the same way as s3-inventory.ps1.
format_text() {
    if [ "$1" = 1 ]; then TEXT=${TEXT#"$BOM"}; fi
    TEXT=${TEXT#"${TEXT%%[![:space:]]*}"}
    TEXT=${TEXT%"${TEXT##*[![:space:]]}"}
    if [ ${#TEXT} -gt $MAX_TEXT_BYTES ]; then
        TEXT=${TEXT:0:$MAX_TEXT_BYTES}
        while [[ $TEXT == *[![:graph:]] ]]; do TEXT=${TEXT%?}; done
        TEXT="$TEXT..."
    fi
}

# search <file>...: sets FOUND to the formatted findings of the current group's regexes.
search() {
    local path rest line_number
    FOUND=""
    [ $# -gt 0 ] || return 0
    while IFS= read -r -d '' path && IFS= read -r rest; do
        [ -n "$path" ] || fail "grep failed while scanning $PWD"
        line_number=${rest%%:*}
        TEXT=${rest#*:}
        format_text "$line_number"
        FOUND+="- $path:$line_number: $TEXT"$'\n'
    done < <(grep_files -n -H -a -s --null -E -- "$@")
}

G_MAIN=()   # per group: findings for the group's own section
G_TEST=()   # per group: findings in test files, listed under Tests
for ((g = 0; g < ${#G_LABEL[@]}; g++)); do
    G_MAIN[g]=""
    G_TEST[g]=""
    [ ${#CANDIDATES[@]} -gt 0 ] || continue
    res=()
    for ((p = 0; p < ${#P_RE[@]}; p++)); do
        [ "${P_GROUP[p]}" -eq $g ] && res+=("${P_RE[p]}")
    done
    grep_args "${res[@]}"
    case ${G_SECTION[g]} in tests|out-of-scope) moves_tests=0 ;; *) moves_tests=1 ;; esac
    main_files=()
    test_files=()
    for ((i = 0; i < ${#CANDIDATES[@]}; i++)); do
        in_scope=0
        for scope in ${G_SCOPES[g]//,/ }; do
            case ${CAND_SCOPES[i]} in *" $scope "*) in_scope=1; break ;; esac
        done
        [ $in_scope -eq 1 ] || continue
        if [ $moves_tests -eq 1 ] && [ "${CAND_TEST[i]}" -eq 1 ]; then
            test_files+=("${CANDIDATES[i]}")
        else
            main_files+=("${CANDIDATES[i]}")
        fi
    done
    search ${main_files[@]+"${main_files[@]}"}
    G_MAIN[g]=$FOUND
    search ${test_files[@]+"${test_files[@]}"}
    G_TEST[g]=$FOUND
done

# --- Print the inventory ------------------------------------------------------------------

PRINTED=0
# print_lines <line>...: prints a block, separated from the previous block by a blank line.
print_lines() {
    [ $PRINTED -eq 0 ] || printf '\n'
    PRINTED=1
    printf '%s\n' "$@"
}

print_lines "# S3 inventory"
print_lines "Root: $ROOT"
print_lines "Files in scope: ${#FILES[@]}"
for ((s = 0; s < ${#SECTION_KEYS[@]}; s++)); do
    key=${SECTION_KEYS[s]}
    print_lines "## ${SECTION_TITLES[s]}"
    found=0
    for ((g = 0; g < ${#G_LABEL[@]}; g++)); do
        if [ "$key" = tests ]; then
            if [ "${G_SECTION[g]}" = tests ]; then text=${G_MAIN[g]}; else text=${G_TEST[g]}; fi
        elif [ "${G_SECTION[g]}" = "$key" ]; then
            text=${G_MAIN[g]}
        else
            continue
        fi
        [ -n "$text" ] || continue
        print_lines "### ${G_LABEL[g]}"
        printf '\n%s' "$text"
        found=1
    done
    [ $found -eq 1 ] || print_lines "_None found._"
done
