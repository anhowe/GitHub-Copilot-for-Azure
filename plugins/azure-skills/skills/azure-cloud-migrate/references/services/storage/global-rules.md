# Global Rules — S3 to Blob Storage

These rules apply to every phase of the [S3 to Blob Storage scenario](s3-to-blob.md).

## Behavioral fidelity (Rule 3)

Every S3 call becomes an equivalent Azure call, or it fails loudly. Silent drops are defects.

⛔ **Forbidden silent substitutions** — never emit these without explicit user confirmation:

| Pattern | Example | Do instead |
|---|---|---|
| Ignoring a caller's parameter | Hard-coding a SAS expiry, retention period, or permission set while the parameter stays in the signature | Honor the input, remove the parameter with a `MIGRATION NOTE:`, or throw |
| Print-and-return stubs | Logging a bucket policy and returning success | Throw, or return HTTP 501 |
| Wrong-category substitution | SAS for a bucket policy, stored access policy for an IAM policy, a tier change for a temporary restore | Stop and flag |

**Unsupported operations** throw `NotSupportedException` (.NET), `UnsupportedOperationException` (Java), or `NotImplementedError` (Python); services return HTTP 501 (Not Implemented). Never return success for work that didn't happen.

## `MIGRATION NOTE:` comments

Every gap — a missing equivalent, a partial mapping, or a behavior change — gets a comment at the call site:

```text
// MIGRATION NOTE: [Rule 13] S3 RestoreObject made a temporary copy for Days=7; Azure rehydrates permanently. Confirm the cost impact.
```

- Use the language's comment prefix (`//` or `#`), keep the literal `MIGRATION NOTE:` with the rule in brackets after it, never `MIGRATION NOTE (Rule 6):`, so searches find every note.
- Use notes only for gaps. Record ordinary decisions, such as the mode or the credential choice, in `plan.md`.
- List every note in `plan.md` under gaps. **Reconciliation:** the number of `MIGRATION NOTE:` comments in the code equals the number of gaps in `plan.md`; a mismatch means the conversion is incomplete.

## Principles

1. **Unsupported means 501.** Raise each unconvertible API with the user and suggest the closest Azure alternative.
2. **Use Blob-native management features.** Lifecycle, replication, inventory, CORS, logging, and monitoring map to Azure features configured on the account; don't reimplement S3 management APIs in code.
3. **Bounded retries.** When the same gate — build, tests, residual-S3 scan, or one work item — fails three times with no new information, stop. Report what was tried, each failure, and the suspected rule. The user chooses: fix manually, retry from the last good commit, or stop. Never retry on your own, and never weaken a rule to pass.
4. **State confidence.** `post-checklist.md` and the final message to the user carry `confidence: high | medium | low`:

| Condition | Confidence |
|---|---|
| No gaps, all checks pass | high |
| Any `MIGRATION NOTE:` emitted | medium at most |
| Any 501 or not-supported stub, any test assertion rewritten (Rule 15), any Rule 13, 14, or 19 choice made without user confirmation, or a post-checklist verdict of fail | low |

Record the reason for every drop below high.

## Safety

Use `ask_user` before:

- Committing, stashing, or discarding the user's uncommitted changes
- Deleting files outside the conversion branch's own edits
- Running anything against a production storage account
- Creating, changing, or deleting Azure resources — hand infrastructure to `azure-prepare`

⛔ Never delete or change S3 resources. Never push, force-push, rewrite history, or touch the default branch. Assess and Post-checklist are read-only except for writing their artifacts.

## Identity first

Use Microsoft Entra ID with a managed identity or workload identity chosen from the hosting environment; never ship account keys or connection strings in production code, and never ship a bare `DefaultAzureCredential` to production. Details: [credentials](rules/credentials.md).

## Packages

Add Azure Storage packages from the same release wave: pick the newest version of any sub-package (such as `Azure.Storage.Blobs.Batch`), then upgrade the core package to the version it demands. Mismatched waves can pass restore yet fail at runtime with a service-version error. Resolve downgrade warnings (`NU1605` on .NET) by upgrading, never by pinning down.

## SDK verification

The rules were verified against `Azure.Storage.Blobs` 12.x, `azure-storage-blob` 12.x, and `com.azure:azure-storage-blob` 12.x. For materially different versions, re-check API names and signatures with `mcp_azure_mcp_documentation` before relying on a rule's details.
