# Containers and Accounts — S3 to Blob Storage

Rules 18 and 27: how bucket lifecycle and bucket settings map to containers and storage accounts. Method names: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md). [Global rules](../global-rules.md) apply.

## Rule 18 — Container lifecycle differs from S3 buckets

Flag each difference to the user when converting bucket-management code:

1. **Non-empty delete.** S3 `DeleteBucket` fails with `BucketNotEmpty`; Delete Container silently removes every blob and version. If the caller relied on that guardrail, list one blob first and fail the same way; otherwise add a `MIGRATION NOTE:`. Containers with version-level immutability are the exception: empty them and delete them through the control plane (Rule 6, [versions, immutability, and tiers](versions-immutability-tiers.md)).
2. **Delayed name reuse.** After a delete, creating the same name fails with 409 `ContainerBeingDeleted` for at least 30 seconds, and blob calls may still succeed for up to 30 seconds ([Delete Container](https://learn.microsoft.com/rest/api/storageservices/delete-container#remarks)). Code that deletes and recreates a name, common in tests, retries with backoff or uses unique names.
3. **Region belongs to the account.** `CreateBucketConfiguration.LocationConstraint` and a per-bucket `region_name` have no container equivalent. Drop them with a `MIGRATION NOTE:` saying the account's location applies, or route to the account in that region (Rule 27).
4. **Names.** Containers take 3–63 lowercase letters, digits, and hyphens, starting and ending with a letter or digit, with no consecutive hyphens. S3 allows dots, and legacy buckets allow uppercase and underscores. Sanitize derived names (lowercase; `.` and `_` → `-`; collapse and trim hyphens) and fail on collisions. Container names are unique per account; account names, 3–24 lowercase letters and digits, are global.
5. **Anonymous access.** Creating a container with public access fails with `PublicAccessNotPermitted` when the account disallows it, the default for new accounts. Raise it as a control-plane prerequisite (Rule 19, [access control](access-control.md)).
6. **Existing names.** Create Container returns 409 `ContainerAlreadyExists` where S3 returns `BucketAlreadyOwnedByYou` or `BucketAlreadyExists` (Rule 22). Use create-if-not-exists only where the source ignored that error.
7. **Listing.** `ListBuckets` returns every bucket the AWS account owns; List Containers covers one account and filters by prefix on the server. Names are lowercase, so lowercase the prefix. With more than one account, list each through the router.

## Rule 27 — Map buckets to the right number of storage accounts

An S3 bucket carries its own region, replication, network, encryption, and access settings. In Azure most of these belong to the storage account, with no per-container override. Default: N buckets → one account, one container per bucket, but only when every account-scoped setting agrees. Split buckets into separate accounts when any of these differ:

| Setting | S3 evidence | Azure scope |
|---|---|---|
| Region | `get-bucket-location`, `LocationConstraint`, per-bucket `region_name` | Account; fixed at creation |
| Redundancy | `get-bucket-replication`, replication rules | Account: LRS, ZRS, GRS, GZRS |
| Network rules | Policy conditions `aws:SourceVpce`, `aws:SourceVpc`, `aws:SourceIp` | Account firewall, virtual network rules, private endpoints |
| Encryption keys | `get-bucket-encryption` with different KMS keys | Account key; an encryption scope enforced as a container's default can carry its own key. Split if the user rejects that |
| Public access | `get-public-access-block`; public and private buckets mixed | Account `allowBlobPublicAccess` |
| Versioning | `get-bucket-versioning` differs; Object Lock on some buckets | Account versioning, which Object Lock containers require |

Also account-scoped: shared-key access (`allowSharedKeyAccess`), kind and performance (standard or premium block blob), hierarchical namespace (Rule 24), SAS expiration policy (Rule 8), infrastructure encryption, default access tier, and request-rate [scalability targets](https://learn.microsoft.com/azure/storage/common/scalability-targets-standard-account). Split buckets owned by different trust boundaries too: an account-scope role assignment reaches every container. Lifecycle rules alone don't force a split: one account policy filters by prefix and blob index tag.

### Inventory

With more than one bucket, run this in Assess, before any dependency change:

1. List the buckets in code and configuration: `Bucket=`, `BucketName`, `bucket_name`, `.bucket(`, `s3://` URIs, and bucket names in configuration files.
2. Read each bucket's settings from infrastructure as code, or from read-only `aws s3api get-bucket-*` output that the user provides or approves running. Never change S3 resources.
3. Group buckets whose settings match: N buckets → M accounts. Record the setting that forced each split.
4. Check the quota: 250 storage accounts per region per subscription by default, up to 1,000 by request. If M exceeds it in a region, stop and ask; it's a planning prerequisite, not something to discover during conversion.

### Router

When M is 1, one client and one account setting suffice (Rule 5). When M is greater than 1:

- Configuration maps each original bucket ID to an account URL and a container name, in the project's configuration convention.
- Build one service client per account, once, and look it up by bucket ID. ⛔ Never route every bucket through one client: a client reaches one account.
- Replace clients keyed by `region` with this router (Rule 24).
- In dual mode, the router lives in the Azure implementation behind the dispatch point; the S3 path is unchanged.
- Add one `MIGRATION NOTE:` at the router, such as `// MIGRATION NOTE: [Rule 27] 5 buckets used one S3 client → 2 storage accounts, split by region. Confirm the bucket map in plan.md.`

⛔ Never:

- Merge all buckets into one account without checking the settings above
- Give every bucket its own account by default: differing settings decide splits, not bucket count
- Fake an account-scoped setting per container: there's no per-container firewall, redundancy, or shared-key switch
- Hit the account quota during code conversion

**Tests** (Rule 15, [tests](tests.md)): an assertion on a bucket name becomes an assertion on the account and container pair, never a weaker one. A test of per-bucket network isolation targets an account-level restriction, or its assertion is flagged untranslatable.

## Plan entries

Questionnaire question 4, "Can your buckets share one storage account?", is pre-filled from bucket configuration: per-bucket region, replication, encryption, public access, versioning, Object Lock, and policy network conditions. Record the answer as inferred, with its evidence, or confirmed.

- **Decisions:** the bucket-to-account grouping, the setting that forced each split (Rule 27), and each Rule 18 behavior change.
- **Resources:** per account, its name, region, redundancy, kind, hierarchical namespace, versioning, version-level immutability, network access, `allowBlobPublicAccess`, `allowSharedKeyAccess`, and keys or encryption scopes; per container, its name, source bucket, account, public access level, and version-level immutability. `azure-prepare` creates them; the conversion never does.
- **Gaps:** each Rule 18 and Rule 27 `MIGRATION NOTE:`.
- **Audit:** one client for several accounts, or a missing grouping in `plan.md`, is P1.
