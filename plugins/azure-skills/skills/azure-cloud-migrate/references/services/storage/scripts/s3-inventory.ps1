#Requires -Version 7.0
<#
.SYNOPSIS
    Prints a read-only inventory of Amazon S3 usage under a folder as Markdown.
.DESCRIPTION
    Prints the evidence for the Assess phase of the S3 to Azure Blob Storage scenario.
    Detection rules come from s3-patterns.txt next to this script. s3-inventory.sh reads the
    same file and prints the same output.

    Sections, in order: S3 calls by API, SDKs, Abstraction, Buckets, Signals, Tests, Out of
    scope. Each finding is "- path:line: text" under a "### label" heading, sorted by path
    (byte order) and line number. Findings in test files are listed under Tests, except Out
    of scope findings. The text is the matched line, trimmed and cut to 160 bytes.

    The scan only reads files. It skips the directories listed in s3-patterns.txt, the
    scenario's <root-name>-azure artifact folder, symbolic links, paths that contain control
    characters, and binary files (files with a NUL byte before their last byte).
.PARAMETER Root
    Folder to scan. Defaults to the current folder.
.EXAMPLE
    pwsh -File s3-inventory.ps1 -Root ./src/orders
.NOTES
    Exit codes: 0 = scan completed, with or without findings; 1 = scan failure;
    2 = invalid arguments or root folder not found.
#>
param(
    [Parameter(Position = 0)]
    [string]$Root = '.',

    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ExtraArguments
)

Set-StrictMode -Version 3.0
$ErrorActionPreference = 'Stop'

$maxTextBytes = 160
$sectionKeys = @('calls', 'sdks', 'abstraction', 'buckets', 'signals', 'tests', 'out-of-scope')
$sectionTitles = @('S3 calls by API', 'SDKs', 'Abstraction', 'Buckets', 'Signals', 'Tests', 'Out of scope')

# Paths and file contents are held as Latin-1 strings, one character per byte, so that
# matching, sorting, trimming, and cutting work on bytes, as grep and sort do in the C locale.
$latin1 = [Text.Encoding]::GetEncoding(28591)
$utf8 = [Text.UTF8Encoding]::new($false)

function Stop-Inventory([string]$Message, [int]$ExitCode = 1) {
    [Console]::Error.WriteLine("s3-inventory: $Message")
    exit $ExitCode
}

function ConvertTo-ByteString([string]$Value) {
    $latin1.GetString($utf8.GetBytes($Value))
}

# Returns one regex that matches when any of the patterns matches, as grep -e does.
function New-UnionRegex([string[]]$Patterns, [Text.RegularExpressions.RegexOptions]$Options = 'None') {
    $Options = $Options -bor [Text.RegularExpressions.RegexOptions]::CultureInvariant
    [regex]::new('(?:' + ($Patterns -join ')|(?:') + ')', $Options)
}

$usage = 'Usage: pwsh -File s3-inventory.ps1 [-Root <path>]'
$helpRequested = $Root -cin '-h', '--help'
foreach ($argument in $ExtraArguments) {
    if ($argument -cin '-h', '--help') { $helpRequested = $true }
}
if ($helpRequested) {
    $usage
    exit 0
}
foreach ($argument in $ExtraArguments) {
    if ($argument.StartsWith('-')) {
        [Console]::Error.WriteLine("s3-inventory: unknown option: $argument")
    } else {
        [Console]::Error.WriteLine('s3-inventory: expected at most one root folder')
    }
    [Console]::Error.WriteLine($usage)
    exit 2
}

$rootItem = $null
if ($Root) {
    try { $rootItem = Get-Item -LiteralPath $Root -Force } catch { $rootItem = $null }
}
if ($rootItem -isnot [IO.DirectoryInfo]) {
    Stop-Inventory "root folder not found: $Root" 2
}

# --- Read s3-patterns.txt -----------------------------------------------------------------

$patternsPath = Join-Path $PSScriptRoot 's3-patterns.txt'
if (-not (Test-Path -LiteralPath $patternsPath -PathType Leaf)) {
    Stop-Inventory "pattern file not found: $patternsPath"
}

$skipDirs = [Collections.Generic.List[Management.Automation.WildcardPattern]]::new()
$scopes = [Collections.Generic.Dictionary[string, Collections.Generic.List[string]]]::new([StringComparer]::Ordinal)
$skipFilePatterns = [Collections.Generic.List[string]]::new()
$testPatterns = [Collections.Generic.List[string]]::new()
$groups = [Collections.Generic.List[object]]::new()
$allPatterns = [Collections.Generic.List[string]]::new()
$recordRegex = [regex]'^([^ \t]+)[ \t]+([^ \t]+)[ \t]+(.*[^ \t])$'
$findingRegex = [regex]'^([^ \t]+)[ \t]+(.*)$'
$trimChars = [char[]](0x20, 0x09)

$lineNumber = 0
foreach ($rawLine in $latin1.GetString([IO.File]::ReadAllBytes($patternsPath)).Split("`n")) {
    $lineNumber++
    $line = $rawLine
    if ($line.EndsWith("`r")) { $line = $line.Substring(0, $line.Length - 1) }
    $line = $line.Trim($trimChars)
    if ($line.Length -eq 0 -or $line.StartsWith('#')) { continue }
    $record = $recordRegex.Match($line)
    if (-not $record.Success) { Stop-Inventory "s3-patterns.txt:${lineNumber}: expected at least three fields" }
    $kind = $record.Groups[1].Value
    $name = $record.Groups[2].Value
    $value = $record.Groups[3].Value.Replace('\t', "`t")
    switch -CaseSensitive ($kind) {
        'skip-dir' {
            foreach ($directory in ($record.Groups[3].Value -split '[ \t]+')) {
                $skipDirs.Add([Management.Automation.WildcardPattern]::new($directory, 'None'))
            }
        }
        'scope' {
            if (-not $scopes.ContainsKey($name)) { $scopes[$name] = [Collections.Generic.List[string]]::new() }
            $scopes[$name].Add($value)
        }
        'skip-file' { $skipFilePatterns.Add($value) }
        'test-path' { $testPatterns.Add($value) }
        { $_ -cin $sectionKeys } {
            $finding = $findingRegex.Match($record.Groups[3].Value)
            if (-not $finding.Success) { Stop-Inventory "s3-patterns.txt:${lineNumber}: expected scopes and a regex" }
            $scopeList = $finding.Groups[1].Value
            $regex = $finding.Groups[2].Value.Replace('\t', "`t")
            $group = $null
            foreach ($candidate in $groups) {
                if ($candidate.Section -ceq $kind -and $candidate.Label -ceq $name) { $group = $candidate; break }
            }
            if ($null -eq $group) {
                $group = [pscustomobject]@{
                    Section  = $kind
                    Label    = $name
                    Scopes   = $scopeList
                    Patterns = [Collections.Generic.List[string]]::new()
                    Regex    = $null
                    Main     = [Collections.Generic.List[string]]::new()
                    Test     = [Collections.Generic.List[string]]::new()
                }
                $groups.Add($group)
            } elseif ($group.Scopes -cne $scopeList) {
                Stop-Inventory "s3-patterns.txt:${lineNumber}: $kind $name must list the scopes $($group.Scopes)"
            }
            $group.Patterns.Add($regex)
            $allPatterns.Add($regex)
            break
        }
        default { Stop-Inventory "s3-patterns.txt:${lineNumber}: unknown record type: $kind" }
    }
}

if ($scopes.Count -eq 0) { Stop-Inventory 's3-patterns.txt: no scope records' }
if ($allPatterns.Count -eq 0) { Stop-Inventory 's3-patterns.txt: no finding records' }
foreach ($group in $groups) {
    foreach ($scope in $group.Scopes.Split(',')) {
        if ($scope -cne 'any' -and -not $scopes.ContainsKey($scope)) {
            Stop-Inventory "s3-patterns.txt: $($group.Section) $($group.Label) uses an unknown scope: $scope"
        }
    }
}

$everyPattern = @($scopes.Values | ForEach-Object { $_ }) + $skipFilePatterns + $testPatterns + $allPatterns
foreach ($pattern in $everyPattern) {
    try { $null = [regex]::new($pattern) } catch { Stop-Inventory "invalid regex in s3-patterns.txt: $pattern" }
}

# --- Find the files in scope --------------------------------------------------------------

function Test-Link([IO.FileSystemInfo]$Entry) {
    if (-not $Entry.Attributes.HasFlag([IO.FileAttributes]::ReparsePoint)) { return $false }
    try { return $null -ne $Entry.LinkTarget } catch { return $true }
}

function Test-SkipDir([string]$Name) {
    foreach ($pattern in $skipDirs) {
        if ($pattern.IsMatch($Name)) { return $true }
    }
    return $false
}

$enumeration = [IO.EnumerationOptions]::new()
$enumeration.AttributesToSkip = [IO.FileAttributes]::None
$enumeration.IgnoreInaccessible = $true
$enumeration.RecurseSubdirectories = $false
$enumeration.ReturnSpecialDirectories = $false

$artifactDir = if ($rootItem.Name) { $rootItem.Name + '-azure' } else { $null }
$controlChars = [regex]'[\x00-\x1F\x7F]'
$scopeRegex = New-UnionRegex @($scopes.Values | ForEach-Object { $_ })
$skipFileRegex = if ($skipFilePatterns.Count -gt 0) { New-UnionRegex $skipFilePatterns } else { $null }
$fullPaths = [Collections.Generic.Dictionary[string, string]]::new([StringComparer]::Ordinal)
$pending = [Collections.Generic.Stack[object]]::new()
$pending.Push(@($rootItem, ''))
while ($pending.Count -gt 0) {
    $directory, $prefix = $pending.Pop()
    foreach ($entry in $directory.EnumerateFileSystemInfos('*', $enumeration)) {
        if (Test-Link $entry) { continue }
        $relative = $prefix + (ConvertTo-ByteString $entry.Name)
        if ($entry -is [IO.DirectoryInfo]) {
            if ($prefix.Length -eq 0 -and $entry.Name -ceq $artifactDir) { continue }
            if (Test-SkipDir $entry.Name) { continue }
            $pending.Push(@($entry, ($relative + '/')))
        } elseif (-not $controlChars.IsMatch($relative) -and $scopeRegex.IsMatch($relative) -and
            -not ($skipFileRegex -and $skipFileRegex.IsMatch($relative))) {
            $fullPaths[$relative] = $entry.FullName
        }
    }
}
$files = [string[]]@($fullPaths.Keys)
[Array]::Sort($files, [StringComparer]::Ordinal)

# --- Search the files ---------------------------------------------------------------------

$scopeRegexes = [Collections.Generic.Dictionary[string, regex]]::new([StringComparer]::Ordinal)
foreach ($name in $scopes.Keys) { $scopeRegexes[$name] = New-UnionRegex $scopes[$name] }
$testRegex = if ($testPatterns.Count -gt 0) { New-UnionRegex $testPatterns } else { $null }
foreach ($group in $groups) { $group.Regex = New-UnionRegex $group.Patterns }
$anyRegex = New-UnionRegex $allPatterns ([Text.RegularExpressions.RegexOptions]'Multiline, Compiled')
$bom = $latin1.GetString([byte[]](0xEF, 0xBB, 0xBF))
$spaceChars = [char[]](0x20, 0x09, 0x0A, 0x0B, 0x0C, 0x0D)
$cutTail = [regex]'[^!-~]+$'

# Trims the line and cuts it to $maxTextBytes without splitting a UTF-8 character, the same
# way as s3-inventory.sh.
function Format-Finding([string]$Path, [int]$Number, [string]$Text) {
    $Text = $Text.Replace([string][char]0, '')
    if ($Number -eq 1 -and $Text.StartsWith($bom, [StringComparison]::Ordinal)) { $Text = $Text.Substring(3) }
    $Text = $Text.Trim($spaceChars)
    if ($Text.Length -gt $maxTextBytes) {
        $Text = $cutTail.Replace($Text.Substring(0, $maxTextBytes), '') + '...'
    }
    "- ${Path}:${Number}: $Text"
}

foreach ($relative in $files) {
    try { $bytes = [IO.File]::ReadAllBytes($fullPaths[$relative]) } catch { continue }
    # Binary files have a NUL byte before their last byte.
    $nul = [Array]::IndexOf($bytes, [byte]0)
    if ($nul -ge 0 -and $nul -lt $bytes.Length - 1) { continue }
    $content = $latin1.GetString($bytes)
    if (-not $anyRegex.IsMatch($content)) { continue }

    $fileScopes = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
    $null = $fileScopes.Add('any')
    foreach ($name in $scopeRegexes.Keys) {
        if ($scopeRegexes[$name].IsMatch($relative)) { $null = $fileScopes.Add($name) }
    }
    $isTest = $null -ne $testRegex -and $testRegex.IsMatch($relative)
    $fileGroups = @(foreach ($group in $groups) {
        foreach ($scope in $group.Scopes.Split(',')) {
            if ($fileScopes.Contains($scope)) { $group; break }
        }
    })
    if ($fileGroups.Count -eq 0) { continue }

    $lines = $content.Split("`n")
    $lineCount = $lines.Length
    if ($lines[$lineCount - 1].Length -eq 0) { $lineCount-- }
    for ($index = 0; $index -lt $lineCount; $index++) {
        $line = $lines[$index]
        if (-not $anyRegex.IsMatch($line)) { continue }
        foreach ($group in $fileGroups) {
            if (-not $group.Regex.IsMatch($line)) { continue }
            $finding = Format-Finding $relative ($index + 1) $line
            if ($isTest -and $group.Section -cne 'tests' -and $group.Section -cne 'out-of-scope') {
                $group.Test.Add($finding)
            } else {
                $group.Main.Add($finding)
            }
        }
    }
}

# --- Print the inventory ------------------------------------------------------------------

$output = [Collections.Generic.List[string]]::new()
# Adds a block of lines, separated from the previous block by a blank line.
function Add-Block([string[]]$Lines) {
    if ($output.Count -gt 0) { $output.Add('') }
    $output.AddRange($Lines)
}

Add-Block '# S3 inventory'
Add-Block "Root: $(ConvertTo-ByteString $Root)"
Add-Block "Files in scope: $($files.Length)"
for ($index = 0; $index -lt $sectionKeys.Count; $index++) {
    $key = $sectionKeys[$index]
    Add-Block "## $($sectionTitles[$index])"
    $found = $false
    foreach ($group in $groups) {
        if ($key -ceq 'tests') {
            if ($group.Section -ceq 'tests') { $list = $group.Main } else { $list = $group.Test }
        } elseif ($group.Section -ceq $key) {
            $list = $group.Main
        } else {
            continue
        }
        if ($list.Count -eq 0) { continue }
        Add-Block "### $($group.Label)"
        Add-Block $list.ToArray()
        $found = $true
    }
    if (-not $found) { Add-Block '_None found._' }
}

if ([Console]::IsOutputRedirected) {
    try { [Console]::OutputEncoding = $utf8 } catch { Write-Verbose 'Could not set the output encoding.' }
}
foreach ($line in $output) {
    $utf8.GetString($latin1.GetBytes($line))
}
