# Plan Template — S3 to Blob Storage

Copy the skeleton below to `<workspace-root-basename>-azure/plan.md`. Phases 1–3 fill it ([assessment](../assessment.md)); Implementation adds the base commit, branch, commits, and gap locations ([code migration](../code-migration.md)). Replace every `<placeholder>`. Keep the headings, table columns, and guidance comments: later phases and `azure-prepare` read them.

```markdown
# S3 to Azure Blob plan: <repository>

Mode: <dual mode | complete conversion> · Run: <interactive | unattended> · Base commit: <sha> · Branch: <name>

<!-- The mode comes only from the user. Implementation fills in the base commit and branch when it creates the branch. -->

## 1. Evidence

<!-- Paste the inventory script output unchanged: S3 calls by API (path:line), SDKs, abstraction, buckets, signals, tests. Add corrections beside findings. -->

## 2. Answers

<!-- Source: "inferred: <path:line>", "confirmed: <user or custom instructions>", or, in unattended runs only, "assumption: see section 8". The mode is always confirmed. -->

| # | Question | Answer | Source |
|---|---|---|---|
| 1 | Dual mode or complete conversion? | <answer> | confirmed: <source> |
| 2 | Where will the app run, and as which identity? | <answer> | <source> |
| 3 | Which storage target fits? | <answer> | <source> |
| 4 | Can the buckets share one storage account? | <answer> | <source> |
| 5 | Are bucket policies and S3 event notifications in scope? | <answer> | <source> |
| 6 | How will we validate? | <answer> | <source> |

## 3. Decisions

<!-- One row per rule family, plus the backend setting in dual mode. Write "n/a: <reason>" when no evidence triggers a row. Record the options the user chose between. -->

| Rule family | Decision | Rules | Evidence |
|---|---|---|---|
| Backend setting (dual mode only) | <setting name, default s3; dispatch point> | — | <path:line> |
| Credentials | <decision> | 2 | <path:line> |
| SAS | <decision> | 8 | <path:line> |
| Writes and copies | <decision> | 9–12, 16, 17 | <path:line> |
| Versions, immutability, and tiers | <decision> | 6, 7, 13 | <path:line> |
| Access control | <decision> | 14, 19, 28 | <path:line> |
| Events | <decision> | 29 | <path:line> |
| Addressing and storage targets | <decision> | 4, 5, 24 | <path:line> |
| Containers and accounts | <decision> | 18, 27 | <path:line> |
| Errors and ranges | <decision> | 21, 22 | <path:line> |
| Throughput and checksums | <decision> | 25 | <path:line> |
| Tests | <decision> | 15 | <path:line> |
| Cutover probes | <decision> | 26 | <path:line> |

## 4. Work items

<!-- Keep this order. Drop W1 when an abstraction exists; split large items, such as W4 per rule family. One commit each; Implementation fills Commit. -->

| ID | Work item | Rules | Verification | Commit |
|---|---|---|---|---|
| W1 | Storage abstraction (required for dual mode) | — | Builds; existing tests pass unchanged | |
| W2 | Dependencies from one release wave | — | Restore and build succeed with no downgrade warnings | |
| W3 | Client construction and credentials | 2 | <check> | |
| W4 | API mappings | <rules> | <check> | |
| W5 | Configuration and addresses | 5, 24, 27 | <check> | |
| W6 | Tests | 15 | Tests pass with Azurite; no assertion weakened | |

## 5. Resources

<!-- Fixed table that azure-prepare consumes: one row per resource, same columns; add rows for other resources a rule requires, such as a mount. Never record keys or connection strings. -->

| Resource | Name | Parent or scope | Settings | Source |
|---|---|---|---|---|
| Storage account | <name> | <resource group> | region: <region>; redundancy: <LRS, ZRS, or GRS>; hierarchical namespace: <on or off>; public access: <off>; shared key access: <off>; versioning: <on or off>; network: <rules>; encryption: <key> | Rule 27; buckets <names> |
| Container | <name> | <storage account> | public access: <none>; immutability: <none or policy> | bucket <name> |
| Role assignment | <role, such as Storage Blob Data Contributor> | <storage account or container> | principal: <app managed identity or workload identity, or a system topic identity> | Rule 2, 14, or 29 |
| Event Grid subscription | <name> | <storage account> system topic | event types: <Microsoft.Storage.BlobCreated, ...>; subject filters: <filters>; endpoint: <endpoint>; dead-letter: <container>; retry: <policy> | Rule 29; <path:line> |

## 6. Redesign items

<!-- Bucket-policy conditions (Rule 28) and event topology (Rule 29) that code can't translate. -->

| Source | Item | Azure primitive | Owner team |
|---|---|---|---|
| <path:line> | <IAM condition, such as aws:SourceIp; or event axis, such as FIFO> | <primitive> | <team> |

## 7. Gaps

<!-- One row per MIGRATION NOTE: comment in the code; the counts must match. Plan lists expected gaps; Implementation fills in File:line. -->

| Rule | File:line | S3 behavior | Azure behavior |
|---|---|---|---|
| <rule> | <path:line> | <S3 behavior> | <Azure behavior, or the 501 or not-supported error> |

## 8. Open questions

- <question; in unattended runs, the assumption taken and why>

## 9. Recommendations

- <recommendation>
```
