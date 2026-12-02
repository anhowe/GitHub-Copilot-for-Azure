# Post-Checklist Template — S3 to Blob Storage

Copy the skeleton below to `<workspace-root-basename>-azure/post-checklist.md`. The agent fills it in during Phase 5 (Post-checklist) from the [validation](../validation.md) checks, including the [cutover probes](../rules/cutover-probes.md) in section 3; confidence follows the [global rules](../global-rules.md). Replace every `<placeholder>` and keep the headings and table columns.

```markdown
# S3 to Azure Blob post-checklist: <repository>

Verdict: <pass | warn | fail> · Confidence: <high | medium | low> · Mode: <dual mode | complete conversion> · Base commit: <sha> · Branch: <name>
Confidence reasons: <each reason confidence is below high, or none>
<!-- Verdict per validation.md; a fail blocks cutover until the findings are fixed and this checklist reruns. -->

## 1. Self-check

<!-- Copy the Phase 4 self-check results from migration-status.md; for an audit-only run, record what the audit ran. A check that didn't run is "not run", never pass. -->

| Check | Command | Result | Notes |
|---|---|---|---|
| Build | <command> | pass / fail / not run | <errors, or downgrade warnings such as `NU1605`> |
| Tests | <command> | <passed>/<total> | <failures and any weakened assertions (Rule 15)> |
| Vulnerable packages | <command> | pass / fail / not run | <package, version, advisory> |
| Consistency review | `git diff <base-commit>...<branch>` | pass / fail | <behavior changes with no `MIGRATION NOTE:`> |
| Completeness | Inventory script rerun | pass / fail | <S3 references outside the dual-mode S3 path; notes in section 5> |

## 2. Audit findings

<!-- One row per finding, sorted P0 to P3, then by rule number. Write a single "none" row when clean. -->

| Severity | Rule | File:line | Expected | Fix pointer |
|---|---|---|---|---|
| <P0 / P1 / P2 / P3> | Rule <N> | <path>:<line> | <what the rule requires> | <rule family reference> |

## 3. Cutover probes

Target: <account> in <resource group> (non-production), or none · Overall: <pass | warn | fail>

<!-- Copy each probe and rule with real names. Result: pass, warn, fail, or not run with evidence; or excluded with its source signal. Not run never counts as pass. -->

| Area | Probe | Rule | Result |
|---|---|---|---|
| Object inventory | <probe> | <rule> | <result> |
| Metadata parity | <probe> | <rule> | <result> |
| Content integrity | <probe> | <rule> | <result> |
| Case sensitivity | <probe> | <rule> | <result> |
| Lifecycle policy | <probe> | <rule> | <result> |
| Event wiring | <probe> | <rule> | <result> |
| Public-access posture | <probe> | <rule> | <result> |
| RBAC | <probe> | <rule> | <result> |

## 4. Manual checks

<!-- Steps the user runs in Azure. Record the result, "not run", or "not applicable" with the reason. -->

| Check | Applies when | How to verify | Result |
|---|---|---|---|
| Credential used at startup | Always | Start the app in a non-production environment with Azure SDK logging on; it uses the credential `plan.md` records for that environment, not a `DefaultAzureCredential` chain walk | <result> |
| User delegation key permission | The code issues user delegation SAS (Rule 8) | `az role assignment list --assignee <principal-id> --scope <account-id> --include-inherited` shows a role with `generateUserDelegationKey`, such as Storage Blob Delegator, at account scope or above | <result> |
| Throughput benchmark | The source used a transfer manager, such as `TransferUtility` or boto3 `upload_file`, or the AWS CRT (Rule 25) | Move a representative payload through both paths; Azure MB/s is within 20% of S3 | <result> |

## 5. Reconciliation

<!-- Count notes in source files only, not in this folder. A mismatch is a P1 finding: the conversion is incomplete. -->

- `MIGRATION NOTE:` comments in code: <n> · Gaps in plan.md: <n> · Match: <yes | no>
- Notes with no gap entry: <file:line, or none>
- Gap entries with no note: <gap, or none>
```
