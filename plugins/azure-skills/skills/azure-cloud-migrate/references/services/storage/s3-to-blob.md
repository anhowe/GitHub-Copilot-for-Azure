# AWS S3 → Azure Blob Storage

Converts application code that calls Amazon S3 to Azure Blob Storage for .NET, Java, and Python, and audits existing conversions. Data copy is out of scope: use [Azure Storage Mover](https://learn.microsoft.com/azure/storage-mover/cloud-to-cloud-migration) or [AzCopy](https://learn.microsoft.com/azure/storage/common/storage-use-azcopy-s3). Infrastructure goes to `azure-prepare`.

## Scope

| In scope | Out of scope — stop and explain |
|---|---|
| S3 SDK calls in .NET (`AWSSDK.S3`), Java (`software.amazon.awssdk:s3`, `com.amazonaws:aws-java-sdk-s3`), and Python (`boto3`, `botocore`) | S3 calls in any other language (JavaScript, TypeScript, Go, Rust, Ruby, C++) |
| Block blobs on flat-namespace or hierarchical-namespace accounts | Mounts that need file locks or atomic renames — that's Azure Files |
| Dual mode or complete conversion | Repositories with infrastructure as code but no application code |
| Standalone audit of an existing conversion | Copying the data itself |

Scope is decided per root folder: scan one app of a monorepo by passing its folder to the inventory scripts. Languages without S3 calls don't block a run.

## Output and branch

This scenario is the exception to the skill's output rule:

- **Code changes** land in place on a new git branch, such as `s3-to-blob-conversion`, created from the current commit. Ask before committing or stashing uncommitted changes. Never push, force-push, or rewrite history.
- **Artifacts** go to `<workspace-root-basename>-azure/` inside the workspace root, never beside it: for workspace `/src/myapp`, write `/src/myapp/myapp-azure/plan.md`, not `/src/myapp-azure/plan.md`. They are `plan.md`, `migration-status.md`, and `post-checklist.md`. Keep the folder out of commits.

## Phases

| Phase | Reference | Artifact | Gate |
|---|---|---|---|
| 1. Assess | [assessment](assessment.md) | Evidence in `plan.md` | Stop if out of scope |
| 2. Questionnaire | [assessment](assessment.md) | Answers in `plan.md` | User states the mode |
| 3. Plan | [assessment](assessment.md), [plan template](templates/plan.md) | `plan.md` | User approves the plan, unless the run is unattended |
| 4. Implementation | [code migration](code-migration.md) | Branch commits, `MIGRATION NOTE:` comments, self-check results | Self-check passes |
| 5. Post-checklist | [validation](validation.md), [post-checklist template](templates/post-checklist.md) | `post-checklist.md` | Verdict: pass, warn, or fail |

Record each phase and the last good commit in `migration-status.md` ([template](templates/migration-status.md)), so a later session resumes where this one stopped. [Global rules](global-rules.md) apply to every phase.

## Mode

| Mode | Use when | Result |
|---|---|---|
| **Dual mode** | Phased cutover, multicloud, or an optional Azure backend | S3 stays; Azure is added behind one backend setting, such as `STORAGE_BACKEND=s3\|azure`, defaulting to `s3`. Requires a storage abstraction. |
| **Complete conversion** | Permanent move to Azure | S3 is removed; S3 identifiers are renamed (Rule 4) |

- ⛔ **Never infer the mode** from code, hosting, or wording such as "migrate to Azure". The user states it, by name or plainly ("keep S3 working", "remove S3"), in the request, the repository's custom instructions, or questionnaire question 1. Offer both options with no default.
- Record the mode in the `plan.md` header.

## Unattended runs

Run without pausing only when the user asks for an unattended run **and** states the mode. ⛔ If the mode is missing, ask for it before changing anything, and wait: "don't ask me questions" doesn't cover the mode. With both:

- Record answers the evidence supports as inferred, with their evidence; never infer the mode.
- Skip plan approval; every other gate still applies.
- Stop on failure after three attempts with no new information, and report.
- Never take destructive actions or create Azure resources.

## Audit only

For prompts such as "audit my S3 to Blob conversion", run only Phase 5 against the branch or commit range the user names, read-only, and write `post-checklist.md`.

## Rule families

Rule numbers come from the original rule set and stay stable (Rule 1 and Rule 23 are unused).

| Family | Rules |
|---|---|
| [Global rules](global-rules.md) — fidelity, `MIGRATION NOTE:`, retries, confidence | 3 |
| [API mapping](rules/api-mapping.md) — S3 operations to Blob operations | All |
| [Credentials](rules/credentials.md) | 2 |
| [SAS](rules/sas.md) | 8 |
| [Writes and copies](rules/writes-and-copies.md) | 9–12, 16, 17 |
| [Versions, immutability, and tiers](rules/versions-immutability-tiers.md) | 6, 7, 13 |
| [Access control](rules/access-control.md) | 14, 19, 28 |
| [Events](rules/events.md) | 29 |
| [Addressing and storage targets](rules/addressing-and-targets.md) | 4, 5, 24 |
| [Containers and accounts](rules/containers-and-accounts.md) | 18, 27 |
| [Errors and ranges](rules/errors-and-ranges.md) | 21, 22 |
| [Throughput and checksums](rules/throughput-and-checksums.md) | 25 |
| [Tests](rules/tests.md) | 15 |
| [Cutover probes](rules/cutover-probes.md) | 26 |

## Languages

Client construction, package names, method names, and language-specific pitfalls: [.NET](languages/dotnet.md) · [Java](languages/java.md) · [Python](languages/python.md).

## Inventory scripts

Read-only scripts that print the Assess evidence as Markdown, with file and line references. Both read the same [pattern list](scripts/s3-patterns.txt) and print the same output.

| Shell | Command |
|---|---|
| bash | `bash` [s3-inventory.sh](scripts/s3-inventory.sh) `[root]` |
| PowerShell | `pwsh -File` [s3-inventory.ps1](scripts/s3-inventory.ps1) `[-Root <path>]` |

The root defaults to the current folder. Exit code 0 means the scan finished, even with findings.

## Hand-offs

| Need | Hand off to |
|---|---|
| Storage accounts, containers, role assignments, Event Grid | `azure-prepare`, with the Resources table from `plan.md` |
| Copying existing objects | Azure Storage Mover or AzCopy |
