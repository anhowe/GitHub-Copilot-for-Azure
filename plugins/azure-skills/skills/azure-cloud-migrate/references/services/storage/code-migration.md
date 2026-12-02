# Code Migration — S3 to Blob Storage

Phase 4 of the [S3 to Blob Storage scenario](s3-to-blob.md). Start only when `plan.md` is complete and either `migration-status.md` shows Plan ✅ or the user asked for an unattended run and stated the mode; an unattended run skips only the approval, never assessment or planning. Otherwise, return to [assessment](assessment.md). [Global rules](global-rules.md) apply.

## Before starting

1. Run `git status`. Ask before committing or stashing uncommitted changes, and never discard them. If the folder isn't a git repository, ask before initializing one.
2. Record `git rev-parse HEAD` as the base commit in the `plan.md` header and in `migration-status.md`.
3. Create the branch, such as `git switch -c s3-to-blob-conversion`, and record its name in both files. Never push.
4. Mark Implementation 🔄.

`<workspace-root-basename>-azure/` holds artifacts, not code: leave it out of commits and out of the uncommitted-changes check.

## Work order

Follow `plan.md` section 4 in this order, with one commit per work item. After each commit, run the item's verification step, then record the commit in section 4 and as the last good commit in `migration-status.md`.

| ID | Work item | Apply |
|---|---|---|
| W1 | Storage abstraction, when missing | No behavior change; existing tests pass untouched |
| W2 | Dependencies | Packages from one release wave ([global rules](global-rules.md#packages)). With more than one bucket, first confirm `plan.md` holds the Rule 27 bucket-to-account grouping. |
| W3 | Client construction and credentials | Rule 2: [credentials](rules/credentials.md) |
| W4 | API mappings | [API mapping](rules/api-mapping.md), then the rule file each S3 operation points to |
| W5 | Configuration and addresses | Rules 5 and 24: [addressing and targets](rules/addressing-and-targets.md). Rule 27: [containers and accounts](rules/containers-and-accounts.md). |
| W6 | Tests | Rule 15: [tests](rules/tests.md), with Azurite for local runs |

Language specifics for each item: [.NET](languages/dotnet.md) · [Java](languages/java.md) · [Python](languages/python.md).

| Language | Add | Complete conversion removes |
|---|---|---|
| .NET | `Azure.Storage.Blobs`, `Azure.Identity` | `AWSSDK.S3` |
| Java | `com.azure:azure-storage-blob`, `com.azure:azure-identity` | `software.amazon.awssdk:s3`, `com.amazonaws:aws-java-sdk-s3` |
| Python | `azure-storage-blob`, `azure-identity` | `boto3`, `botocore` |

In W4, watch for the common silent regressions: SAS lifetime (Rule 8, [SAS](rules/sas.md)), stream reuse and overwrites (Rules 11 and 16, [writes and copies](rules/writes-and-copies.md)), temporary restore versus permanent tier change (Rule 13, [versions, immutability, and tiers](rules/versions-immutability-tiers.md)), ranges and exception types (Rules 21 and 22, [errors and ranges](rules/errors-and-ranges.md)), and serial block uploads (Rule 25, [throughput and checksums](rules/throughput-and-checksums.md)).

## Dual mode

- Keep every S3 dependency, identifier, `s3://` URI, `region` setting, and test untouched, apart from W1. Rule 4 doesn't apply: rename nothing.
- Add the Azure packages alongside the AWS ones.
- Add one backend setting that defaults to `s3`, in the project's configuration convention: a `STORAGE_BACKEND` environment variable, `Storage:Backend` in `appsettings.json`, or `storage.backend` in `application.yml`. Record its name and dispatch point in `plan.md` decisions.
- Add a parallel Azure implementation behind the abstraction, with Azure names such as `AzureBlobStore`, `container`, and `blob`. Every other rule applies to it.
- ⛔ Read the setting at exactly one dispatch point, such as a factory or DI registration. Never dispatch per call site; without an abstraction, build one first (W1).
- Add Azure-path tests parameterized by the backend setting. S3-path tests stay unchanged and must still pass.

## Complete conversion

- Apply every rule, including Rule 4 renames ([addressing and targets](rules/addressing-and-targets.md)).
- Remove the AWS SDK packages, AWS settings, and AWS credential code.

## Gaps

- **Unsupported operation:** throw `NotSupportedException` (.NET), `UnsupportedOperationException` (Java), or `NotImplementedError` (Python), or return HTTP 501 from a service. Never return success.
- **Partial mapping or behavior change:** implement it as its rule describes.
- Either way, add a `MIGRATION NOTE:` at the call site, in the [global rules](global-rules.md#migration-note-comments) format, and a row in `plan.md` section 7 with the rule and `file:line`: one row per note, so a gap at three call sites gets three rows.
- Use notes only for gaps; the mode and other decisions stay in `plan.md`.

## Self-check loop

After the last work item, run every check. Rate findings with the [severity rubric](validation.md#severity); fix P0 and P1 findings in new commits, record each as the last good commit once its check passes, then rerun the loop. Record one result per check in the Implementation notes of `migration-status.md`. A check that can't run is `skipped` with its reason, never passed.

| Check | Run | Passes when |
|---|---|---|
| Build | .NET: `dotnet restore`, `dotnet build`. Java: `mvn dependency:tree`, `mvn compile`. Python: `pip install --dry-run -r requirements.txt`, `pip check` | It builds, with no `NU1605` downgrade warning or mixed release waves |
| Tests | `dotnet test`, `mvn test`, or `pytest`, with Azurite for Blob tests | All pass, and no assertion is weaker than before (Rule 15) |
| Vulnerable packages | .NET: `dotnet list package --vulnerable --include-transitive`. Java: `mvn org.owasp:dependency-check-maven:check` (its first run downloads vulnerability data and is slow). Python: `pip-audit -r requirements.txt` | No added package has a known vulnerability. Report existing ones; don't fix them. |
| Consistency | Review `git --no-pager diff <base-commit> HEAD` against `plan.md` | Each changed S3 call keeps its behavior or has a note; no forbidden substitution from the global rules; no unrelated changes |
| Completeness | Rerun the inventory script on the same root, and run `git --no-pager grep -n "MIGRATION NOTE"` | Complete conversion: no S3 reference outside a `MIGRATION NOTE:`. Dual mode: S3 references only on the S3 path, one read of the backend setting, and an Azure implementation for every S3 entry point. Every hit is a literal `MIGRATION NOTE:`, and the count equals the gap rows in `plan.md`; on a mismatch, add the missing rows or move decisions out of notes, then recount. |

Ignore inventory findings under `<workspace-root-basename>-azure/`.

### Bounded retries

When the same check or work item fails three times with no new information, stop. Report what you tried, each failure, and the suspected rule, and let the user choose ([global rules](global-rules.md#principles)):

- **Fix manually:** wait for the user, then rerun the loop.
- **Retry from the last good commit:** run `git switch -c <branch>-retry <last-good-commit>`, record the new branch, and redo the remaining work items. Don't reset or delete the old branch.
- **Stop:** mark Implementation ❌ with the reason.

Never retry on your own.

## Finish

When every check passes, or is skipped with its reason (for example, no build tool or no Azurite), mark Implementation ✅, tell the user what changed and what's next, and continue with Phase 5: [validation](validation.md). A skipped check is a warn in `post-checklist.md` and caps confidence at medium.
