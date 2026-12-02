# Assessment — S3 to Blob Storage

Phases 1–3 of the [S3 to Blob Storage scenario](s3-to-blob.md): Assess, Questionnaire, and Plan. [Global rules](global-rules.md) apply. These phases change no code; they write only `plan.md` and `migration-status.md` in `<workspace-root-basename>-azure/`.

## Start or resume

- If `migration-status.md` exists, continue from the first phase that isn't ✅ Complete. Otherwise, create it from the [status template](templates/migration-status.md).
- Mark each phase 🔄 when it starts, ✅ when its gate passes, or ❌ with the reason when it stops, and tell the user what's next.

## Phase 1: Assess

Gather evidence before asking anything.

1. Run the read-only inventory on the app's root folder, or on one app's folder in a monorepo: `bash` [inventory script](scripts/s3-inventory.sh) `<root>`, or `pwsh -File` [PowerShell inventory script](scripts/s3-inventory.ps1) `-Root <root>`.
2. Start `plan.md` from the [plan template](templates/plan.md) and paste the output, with its `file:line` references, into section 1. Don't drop or summarize findings, however long the output.
3. Read the code behind each finding. Record corrections next to the finding instead of deleting it.

### Storage abstraction

Check for one before anything else:

| Sign | Example |
|---|---|
| A non-SDK type whose methods mirror S3 verbs | `get_object`, `put_object`, `list_objects` on a `StorageClient` or `ObjectStore` |
| S3 SDK imports concentrated in one or two files | Every `boto3` import is in `s3_wrapper.py` |
| A test double much smaller than the SDK | `moto`, `mock_s3`, a fake S3 class |
| A DI registration that binds an interface to an S3 class | `IS3Service` → `S3Service` |

- **Found:** convert only its implementation. Keep the interface, add an Azure implementation, swap the registration or factory, and leave call sites untouched, apart from Rule 4 renames in complete conversion.
- **Not found:** flag it to the user. Dual mode requires an abstraction, so introducing one becomes the first work item. Complete conversion can proceed per call site; recommend an abstraction first when S3 calls are spread across many files.

### Scope gate

Stop, explain why, and mark Assess ❌ when the evidence shows:

- S3 calls in a language other than .NET, Java, or Python. Offer to rescan a root folder that excludes them.
- Mounts that need file locks, atomic renames, or other POSIX file semantics. That's Azure Files.
- Infrastructure as code with no S3 calls in application code.

Languages without S3 calls don't block the run.

## Phase 2: Questionnaire

Ask only what the evidence can't answer.

- Pre-fill each answer from its source below, and record it in `plan.md` section 2 as **inferred** (cite `file:line`) or **confirmed** (stated in the user's request, in an answer, or in repository custom instructions such as `.github/copilot-instructions.md` or `AGENTS.md`).
- Ask the open questions together. Don't ask the user to confirm inferred answers one by one; approving the plan confirms them.
- When a finding has more than one valid Azure design, such as a choice under Rules 13, 14, or 19, show the options with no default and record the choice in section 3.

| # | Question | Pre-fill from | Rules |
|---|---|---|---|
| 1 | Dual mode or complete conversion? | Never inferred: the user's request, custom instructions, or this question | [Mode](s3-to-blob.md#mode) |
| 2 | Where will the app run, and as which identity? | Infrastructure as code, Kubernetes manifests, app settings | [Credentials](rules/credentials.md) |
| 3 | Which storage target fits? | Storage-target signals in code | [Addressing and targets](rules/addressing-and-targets.md) |
| 4 | Can your buckets share one storage account? | Bucket configuration | [Containers and accounts](rules/containers-and-accounts.md) |
| 5 | Are bucket policies and S3 event notifications in scope? | Policy and notification code | [Access control](rules/access-control.md), [events](rules/events.md) |
| 6 | How will we validate? | Tests and emulator use | [Tests](rules/tests.md) |

1. **Mode.** ⛔ Never infer the mode from code or wording, or pick it for the user. Offer dual mode and complete conversion with no default, and don't proceed without an answer. If dual mode is chosen and no abstraction exists, say that building one comes first.
2. **Hosting and identity.** The answer selects a managed identity or workload identity for production and a separate credential for local development, never a bare `DefaultAzureCredential` in production. With no deployment evidence, ask.
3. **Storage target.** SDK object access → Blob Storage with a flat namespace, the default. Spark, Hadoop, Parquet, or directory renames → hierarchical namespace. Mounts that need file locks or atomic renames → Azure Files, which is out of scope: stop.
4. **Buckets and accounts.** Different regions, redundancy, network rules, public access, or versioning require separate accounts; different encryption keys can stay in one account with a per-container encryption scope ([Rule 27](rules/containers-and-accounts.md)). With more than one bucket, run the Rule 27 inventory now, before any dependency changes, and record the bucket-to-account grouping and the setting that forced each split in sections 3 and 5.
5. **Policies and events.** Bucket policy and notification settings become Azure resources, not code. Role assignments, account settings, and Event Grid subscriptions go in section 5; conditions (Rule 28) and event semantics (Rule 29) that Azure can't express go in section 6, each with its Azure primitive and an owner team. Policy API calls fail loudly (Rule 14). If they're out of scope, record that.
6. **Validation.** Record the existing tests and how they run, [Azurite](https://learn.microsoft.com/azure/storage/common/storage-use-azurite) for local runs (it doesn't support hierarchical namespace), a non-production storage account for cutover probes, and when and how the data will be copied, which is outside this scenario.

**Unattended runs:** don't pause for questions 2–6. Record an answer the evidence can't support as an assumption in section 2, and list it in section 8, Open questions, with why you chose it.

## Phase 3: Plan

Fill in the rest of `plan.md` from the [plan template](templates/plan.md):

| Section | Content |
|---|---|
| Header | Mode and run (interactive or unattended). Base commit and branch stay empty until Implementation creates the branch. |
| 3. Decisions | One row per rule family in the [scenario's rule table](s3-to-blob.md#rule-families): decision, rule IDs, and evidence; `n/a` with a reason when no evidence triggers it |
| 4. Work items | Ordered: abstraction (when missing), dependencies, client construction and credentials, API mappings, configuration and addresses, tests. Each has a verification step. |
| 5. Resources | Storage accounts and their settings, containers, role assignments, and Event Grid subscriptions: the table `azure-prepare` consumes |
| 6. Redesign items | IAM conditions and event topology, each with its Azure primitive and owner team |
| 7. Gaps | Expected `MIGRATION NOTE:` comments; Implementation adds each `file:line` |
| 8–9. Open questions, Recommendations | Anything unresolved; advice such as introducing an abstraction or copying data with Storage Mover or AzCopy |

**Gate:** present the plan and stop. Nothing changes until the user approves it. If the user changes an answer, update the affected sections and ask again. Skip approval only when the user asked for an unattended run and stated the mode.

After approval, mark Plan ✅ and continue with [code migration](code-migration.md), which records the base commit and branch.
