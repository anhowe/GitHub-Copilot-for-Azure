# Status Template — S3 to Blob Storage

Copy the skeleton below to `<workspace-root-basename>-azure/migration-status.md` at the start of Phase 1 ([assessment](../assessment.md)). Update it when a phase starts, passes, or stops, and after every work item ([code migration](../code-migration.md)). Status values follow the [workflow details](../../../workflow-details.md): ⬜ Not Started → 🔄 In Progress → ✅ Complete → ❌ Failed.

```markdown
# Migration Status: S3 to Azure Blob

Branch: <name> · Base commit: <sha> · Last good commit: <sha>

| Phase | Status | Notes |
|-------|--------|-------|
| Assess | ⬜ Not Started | |
| Questionnaire | ⬜ Not Started | |
| Plan | ⬜ Not Started | |
| Implementation | ⬜ Not Started | |
| Post-checklist | ⬜ Not Started | |
```

Implementation fills in the header when it creates the branch. The last good commit is the latest commit whose verification step passed.

| Phase | Notes to record |
|---|---|
| Assess | Root folder scanned; the reason, if the run stopped as out of scope |
| Questionnaire | The mode and its source; questions still open |
| Plan | Approved by the user, or unattended |
| Implementation | Current work item; one result per self-check (build, tests, vulnerable packages, consistency, completeness); retries |
| Post-checklist | Verdict and confidence |

## Resume

A later session reads this file first and continues from the first phase that isn't ✅ Complete:

- Take the mode, answers, and work items from `plan.md`; don't ask again for what it records.
- In Implementation, switch to the recorded branch and continue after the last good commit. If `HEAD` differs from it, or there are uncommitted changes outside `<workspace-root-basename>-azure/`, ask the user before continuing.
- Resume a ❌ phase only after the user chooses how to proceed.
