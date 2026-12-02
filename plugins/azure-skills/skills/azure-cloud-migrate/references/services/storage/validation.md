# Validation — S3 to Blob Storage

Phase 5 (Post-checklist) also runs alone for prompts such as "audit my S3 to Blob conversion". It's read-only: compare the branch with its base commit, or the commit range the user names, and write `post-checklist.md` from the [post-checklist template](templates/post-checklist.md). [Global rules](global-rules.md) apply.

## Inputs

| Input | Source | If missing |
|---|---|---|
| Branch, base commit | `plan.md` header, or the range the user names | Ask; without a base, skip Rule 15 and reconciliation |
| Mode | `plan.md` header | Ask. ⛔ Never infer it from code |
| Gaps, redesign items | `plan.md` | Skip the checks that need them |
| Self-check results | Phase 4, in `migration-status.md` | Not available |

## Read-only contract

- Never edit, commit, check out, stash, or reformat project files. Write only `post-checklist.md` and, in a full run, the Phase 5 row of `migration-status.md`.
- Don't fix findings: fixes go back to Phase 4 ([code migration](code-migration.md)), then this phase reruns.
- Read the base with `git --no-pager diff <base>..<branch>` and `git show <base>:<path>`. Build and test only on a checked-out branch; otherwise ask the user to check it out, or skip both.
- Never change a tracked lockfile; build offline (`dotnet build --no-restore`, `mvn -o`) and never `pip install`.
- A check that can't run is skipped with its reason, never passed, and lowers confidence.

## Steps

1. **Scope.** Stop if S3 calls are in an out-of-scope language or the branch has no Azure SDK imports.
2. **Build.** Compile errors are P0; .NET `NU1605` downgrade warnings are P1.
3. **Tests.** Run the existing tests unchanged, then the [assertion checks](rules/tests.md) against the base. `BlobNotFound` raised where a test expects `NoSuchKey` is a Rule 15 P0, not an ordinary failure. Integration tests needing a live account are skipped as a P1; unit tests needing live credentials are a Rule 2 finding.
4. **Checks and verdict.** Run the sections below, write `post-checklist.md`, and report its verdict line and finding counts to the user verbatim.

## Severity

| Severity | Meaning |
|---|---|
| P0 | Wrong at runtime, leaks data, weakens security, or drops caller input |
| P1 | Wrong on some inputs, or breaks a documented invariant |
| P2 | Correct but inconsistent, such as an AWS region in a comment |
| P3 | Cosmetic, such as a README that mentions `boto3` |

- Raise a P1–P3 finding one level in credential, encryption, immutability, deletion, lifecycle, or event code.
- Apply severities mechanically; never argue one down or drop an ambiguous hit.
- One row per call site at its highest severity, naming other rules; never merge P0 rows. Fix pointer: the rule's family in the [rule table](s3-to-blob.md#rule-families).

## Rule checks

| Check | Rule | How to detect | Severity |
|---|---|---|---|
| Bare credential | 2 | `DefaultAzureCredential()` without options outside tests or dev-only code; user-assigned identity without its client ID | P0 |
| Silent stub | 3 | A method logs and returns success, or drops or ignores a base parameter, without a throw or 501 | P0 |
| Versions | 6, 7 | Deleting the current version by ID; immutability code on `GetDefaultSubscriptionAsync()` or `withDefaultSubscription()` | P0 |
| SAS | 8 | No `GetUserDelegationKeyAsync`, `get_user_delegation_key`, or `getUserDelegationKey` before signing; expiry unclamped or over 7 days | P0 |
| Copy, streams | 9, 11, 17 | `UploadPartCopy` or `CopyObject` became download then upload; a stream read for a hash or length, then uploaded without a rewind | P0 |
| Restore | 13 | Finite-days `RestoreObject` became a bare tier change, or `Days` is unused | P0 |
| Policy | 14, 19, 28 | Stored access policy or SAS replacing a bucket policy; per-blob ACL no-op; a `Condition` dropped instead of translated or made a redesign item; a `Deny` turned into a grant; a redesign item without an owner team | P0 |
| Assertions | 15 | [Assertion checks](rules/tests.md) | P0 |
| Overwrite | 16 | Unconditional upload where the base sent `If-None-Match`; an S3 overwrite became a create-only upload (P1) | P0 |
| Container delete | 18 | Base relied on `BucketNotEmpty`; no emptiness check or note | P0 |
| Ranges, errors | 21, 22 | Inclusive end used as a length; a typed S3 catch became `catch (Exception)` or `except Exception:` | P0 |
| Addresses | 24 | `abfss://`, `wasb://`, or `azure://` given to the Blob SDK; a URI parser returns a shape its callers don't expect | P0 |
| Concurrency | 25 | Transfer manager or CRT in the base; no bound (`max_concurrency`, `setMaxConcurrency`, `MaximumConcurrency`, or a bounded executor or semaphore around Put Block), or serial `stage_block` | P0 |
| Accounts | 27 | Several buckets, one account URL, no inventory note | P1 |
| Events | 29 | FIFO, deduplication, over 30 retries, DLQ consumers, or payload readers mapped to plain Event Grid, or no redesign item; a webhook subscription without a handshake test | P0 |

## Residual S3

Re-run [s3-inventory.sh](scripts/s3-inventory.sh) or [s3-inventory.ps1](scripts/s3-inventory.ps1) with the branch checked out (they read the working tree; ask before switching). Ignore hits under `<workspace-root-basename>-azure/` and on `MIGRATION NOTE:` comment lines, never on code.

- **Complete conversion:** no other S3 references. Active AWS credential code is P0; identifiers, live string literals, `s3://` URIs, and AWS settings or regions in config are P1; comments P2; docs P3.
- **Dual mode:** S3 hits only in code reachable when the backend setting (default `STORAGE_BACKEND`) selects `s3`; an S3 call that also runs under `azure` is P0. One dispatch point reads the setting: none is P0, several P1. A missing setting, abstraction, or Azure implementation of any S3 entry point is P0. The S3 path keeps its names (no Rule 4); Azure-path code gets the complete-conversion checks.

## Reconciliation

- Count `MIGRATION NOTE:` comments in the branch's code (`git --no-pager grep -n "MIGRATION NOTE:" <branch>`); a count that differs from the gap rows in `plan.md` is P1. A throw or 501 without a note is P1; any other site that needs one (Rules 8, 13, 14, 24, 27, 28, 29) and lacks it is P0.
- Mode in `plan.md` and the user's statement disagree: P0. No mode recorded: P1.
- Confidence claimed high despite a 501, a rewritten assertion, or an unconfirmed Rule 13, 14, or 19 choice: P0.

## Cutover probes

Run the eight Rule 26 probes in [cutover probes](rules/cutover-probes.md) and record each result; without a reachable target account, record each as `not run`. Never pass a probe from code inspection, and exclude an area only with its source signal.

Tag only the Azure CLI probes, in the shell that runs them. ⛔ Never add the tag to the user's application code.

- bash: `export AZURE_HTTP_USER_AGENT="${AZURE_HTTP_USER_AGENT:+$AZURE_HTTP_USER_AGENT }s3toblobconversion"`
- PowerShell: `$env:AZURE_HTTP_USER_AGENT = (($env:AZURE_HTTP_USER_AGENT, 's3toblobconversion') | Where-Object { $_ }) -join ' '`

## Manual checks

Add each one whose rule fired:

- **Credential at startup** (Rule 2): with Azure SDK logging on, the app uses the credential that `plan.md` records for that environment, not a `DefaultAzureCredential` chain walk.
- **User delegation key permission** (Rule 8): each identity that signs SAS holds `Microsoft.Storage/storageAccounts/blobServices/generateUserDelegationKey/action` at account scope or above.
- **Throughput benchmark** (Rule 25): on a representative payload, the Azure path is within 20% of the S3 baseline.

## Verdict

| Verdict | When | Effect |
|---|---|---|
| fail | Any P0 or failed probe | Blocks cutover until findings are fixed and the checklist reruns |
| warn | Any P1, or a probe that warned or didn't run | Cutover only after the user resolves or acknowledges each one |
| pass | Otherwise | Complete the manual checks before moving traffic |

Confidence follows [global rules](global-rules.md); fail forces low.
