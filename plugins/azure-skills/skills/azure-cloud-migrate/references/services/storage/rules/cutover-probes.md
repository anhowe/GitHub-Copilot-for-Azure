# Cutover Probes — S3 to Blob Storage

## Rule 26 — Probe the target account before cutover

Eight read-only probes compare the target account with the S3 source. [Validation](../validation.md) records each probe, rule, and result in section 3 of the [post-checklist](../templates/post-checklist.md).

### Before running

- Probe a non-production account only; production needs `ask_user` ([global rules](../global-rules.md)).
- Use `az login` and `--auth-mode login`; never keys, SAS tokens, or connection strings. The probe identity needs Reader and Storage Blob Data Reader.
- Tag probe commands in the shell that runs them. ⛔ Never tag the user's code or configuration.
  - bash: `export AZURE_HTTP_USER_AGENT="${AZURE_HTTP_USER_AGENT:+$AZURE_HTTP_USER_AGENT }s3toblobconversion"`
  - PowerShell: `$env:AZURE_HTTP_USER_AGENT = (($env:AZURE_HTTP_USER_AGENT, 's3toblobconversion') | Where-Object { $_ }) -join ' '`
- S3 inputs: an `aws s3api` capture of each bucket's objects, lifecycle, notifications, public access block, and policy. Sample 100 keys with a fixed seed; in-flight tolerance is 0 without a dual-write window.
- No reachable target account, as in evals: record each probe as `not run` in `post-checklist.md`. ⛔ Code inspection never passes an area.

### 1. Object inventory

Per container, compare with the S3 count and total `Size`:

```bash
az storage blob list --account-name <account> -c <container> --auth-mode login --num-results "*" --query "{count: length(@), bytes: sum([].properties.contentLength)}"
```

- Without `--num-results "*"`, listing stops at 5,000. Hierarchical namespace also lists directories; count files only.
- **Fail:** counts differ by more than the in-flight tolerance. **Warn:** total bytes differ by more than 0.01%.

### 2. Metadata parity

S3 returns metadata keys in lowercase; Azure keeps the writer's case, so a lookup of `contentowner` misses `ContentOwner`. Per sampled key:

```bash
az storage blob show --account-name <account> -c <container> -n <blob> --auth-mode login --query "{metadata: metadata, settings: properties.contentSettings}"
aws s3api head-object --bucket <bucket> --key <key>
```

- Compare keys case-folded, values exactly, and content type, encoding, language, disposition, and cache control.
- **Fail:** a missing key, a value mismatch, or a key whose case differs from a literal the code reads.

### 3. Content integrity

Per sampled key, download both copies outside the repository, compare SHA-256 hashes, then delete them:

```bash
az storage blob download --account-name <account> -c <container> -n <blob> --file <scratch>/azure.bin --auth-mode login
aws s3 cp s3://<bucket>/<key> <scratch>/s3.bin
```

- **Fail:** any hash mismatch. **Warn:** migrated code compares an ETag with a content hash; Azure ETags are opaque.

### 4. Case sensitivity

- Each container the code uses exists (`az storage container exists --account-name <account> -n <container> --auth-mode login`) and is 3–63 characters matching `^[a-z0-9]+(-[a-z0-9]+)*$`.
- S3 keys that differ only in case stay distinct: `az storage blob exists --account-name <account> -c <container> -n <blob> --auth-mode login` finds each.
- **Fail:** a missing or illegal container, or a collapsed key pair. **Warn:** migrated code lowercases, percent-decodes, or Unicode-normalizes blob names before SDK calls.

### 5. Lifecycle policy

```bash
az storage account management-policy show --account-name <account> -g <rg> --query "policy.rules"
```

Match each S3 rule to an enabled rule (paths under `definition`, days in `daysAfterModificationGreaterThan`):

| S3 | Azure |
|---|---|
| `Filter.Prefix` | `filters.prefixMatch` as `<container>/<prefix>` |
| `Filter.Tag` | `filters.blobIndexMatch` |
| Transition to `STANDARD_IA`, `GLACIER_IR`, `GLACIER` or `DEEP_ARCHIVE` | `actions.baseBlob.tierToCool`, `tierToCold`, `tierToArchive` |
| `Expiration.Days` | `actions.baseBlob.delete` |

- **Fail:** a missing rule (one listed in `plan.md` but not deployed still fails: the Rule 13 code is wrong until it exists), days off by more than 1, or an untranslated filter.

### 6. Event wiring

```bash
az eventgrid system-topic list --query "[?ends_with(source, '/<account>')].[name, resourceGroup]"
az eventgrid system-topic event-subscription list -g <rg> --system-topic-name <topic> --query "[].{name: name, types: filter.includedEventTypes, subject: filter.subjectBeginsWith, case: filter.isSubjectCaseSensitive, state: provisioningState, dlq: deadLetterDestination || deadLetterWithResourceIdentity, retry: retryPolicy}"
```

- Event types, per [events](events.md): `s3:ObjectCreated:*` → `Microsoft.Storage.BlobCreated`; `s3:ObjectRemoved:*` → `BlobDeleted`; `s3:ObjectRestore:Post`/`Completed` → `AsyncOperationInitiated`/`BlobTierChanged`; `s3:Lifecycle*` → only the per-run `LifecyclePolicyCompleted`. A key prefix becomes `/blobServices/default/containers/<container>/blobs/<prefix>`, with `isSubjectCaseSensitive` true.
- **Fail:** a source binding, filter, or delivery semantic (FIFO, deduplication, over 30 retries, `userIdentity` consumers) with neither an Azure match nor a redesign item in `plan.md` (Rule 29); `provisioningState` not `Succeeded` (a failed webhook handshake); or no dead-letter destination.
- **Warn:** retries weaker than the source's; Event Grid caps at 30 attempts and 1,440 minutes.

### 7. Public-access posture

```bash
az storage account show -n <account> -g <rg> --query allowBlobPublicAccess
az storage container list --account-name <account> --auth-mode login --query "[?properties.publicAccess].[name, properties.publicAccess]"
```

- A bucket denied public access if Block Public Access is on and no policy statement allows `"Principal": "*"`.
- **Fail:** a public container whose bucket denied public access. **Warn:** `allowBlobPublicAccess` is `true` or `null` and no container needs it.

### 8. RBAC

```bash
az role assignment list --scope <account-id> --include-inherited --query "[].{who: principalName, role: roleDefinitionName, scope: scope, condition: condition}"
```

Repeat at `--scope <account-id>/blobServices/default/containers/<container>`. Least-privileged role per source IAM principal (see `plan.md` resources):

| S3 actions | Role |
|---|---|
| Only `s3:GetObject*`, `s3:ListBucket*` | Storage Blob Data Reader |
| Adds `s3:PutObject*` or `s3:DeleteObject*` | Storage Blob Data Contributor |
| `s3:*` | Storage Blob Data Owner; confirm with the user |
| `s3:PutBucketPolicy`, `s3:PutBucketAcl` | No data role; expect a redesign item in `plan.md` instead |

Condition keys need primitives (`az storage account show`): `aws:SourceIp` → IP rules with default action `Deny`; `aws:SourceVpc`/`aws:SourceVpce` → virtual network rules or a private endpoint; `aws:SecureTransport` → `enableHttpsTrafficOnly`; `s3:ExistingObjectTag` → an ABAC `condition`; signature age → `sasPolicy`.

- **Fail:** a role or scope broader than the source allowed, or a condition key with no primitive and no redesign item in `plan.md` (Rule 28).
- **Warn:** a source principal with no Azure assignment; the user confirms it's deliberate.

### Exclusions

Exclude an area only with a named source-side signal, recorded beside it:

| Area | Signal |
|---|---|
| Metadata | No S3 write passes user metadata |
| Content integrity | S3 source decommissioned; record the date |
| Lifecycle | `get-bucket-lifecycle-configuration` returned `NoSuchLifecycleConfiguration` |
| Events | `get-bucket-notification-configuration` returned an empty configuration |
| Inventory, case sensitivity, public access, RBAC | Never |

Without AWS access, cite `plan.md` evidence and say the bucket wasn't queried. ⛔ Never exclude an area because its probe is hard to run; record `not run`.

### Overall result

- **Fail** if any area fails; **warn** if any area warns or is `not run`; **pass** only when every non-excluded area passes.
- A fail drops confidence to low and blocks cutover until the infrastructure is fixed and the probes rerun.
