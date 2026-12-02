# Versions, Immutability, and Tiers — S3 to Blob Storage

Rules 6, 7, 13, and Guiding Principle 4. Method names: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md). [Global rules](../global-rules.md) apply.

## Rule 6 — Object Lock becomes version-level immutability

Applies when the source uses `ObjectLockEnabledForBucket`, `*ObjectLockConfiguration`, `*ObjectRetention`, `*ObjectLegalHold`, or `BypassGovernanceRetention`. The target is [version-level immutability](https://learn.microsoft.com/azure/storage/blobs/immutable-version-level-worm-policies).

| S3 | Azure |
|---|---|
| `CreateBucket` with Object Lock | Control plane: create the container with `immutableStorageWithVersioning.enabled` |
| Default retention (`PutObjectLockConfiguration`) | Control plane: container default policy; new versions only |
| `PutObjectRetention`; lock headers on `PutObject` | Set Blob Immutability Policy (expiry, mode), or the upload option |
| `PutObjectLegalHold` | Set Blob Legal Hold |
| `GetObjectRetention`, `GetObjectLegalHold` | Get Blob Properties: policy and legal-hold flag |
| `BypassGovernanceRetention` | Delete Blob Immutability Policy, then the operation |
| `DeleteBucket` | Delete every version, then the container through the control plane |

- **Modes:** `GOVERNANCE` → `Unlocked`: Storage Blob Data Owner can shorten or delete it; no bypass header. `COMPLIANCE` → `Locked`: extend only; the version and its container stay until expiry. Locking is irreversible; flag each `Locked` site with a `MIGRATION NOTE:`.
- **Control plane:** add `Azure.ResourceManager.Storage`, `azure-mgmt-storage`, or `com.azure.resourcemanager:azure-resourcemanager-storage`, and `SubscriptionId` and `ResourceGroupName` settings. Use that subscription explicitly; ⛔ never `GetDefaultSubscriptionAsync()` or `withDefaultSubscription()`. The data plane can't delete these containers, and no plane can while a version remains, even with no policy.
- **Removing protection:** when the source releases a hold, shortens retention, or bypasses governance, do the same on Azure: per version on the data plane; the container default policy through the control plane, with its ETag. Don't port S3's shorten-sleep-bypass sequence.
- **Fidelity:** S3 errors with `NoSuchObjectLockConfiguration` when nothing is set; Azure returns an empty policy and `false`: keep the caller's not-set branch reachable. Before setting a policy, check the container has version-level immutability; throw if not.
- **Errors:** blocked deletes return 409 `BlobImmutableDueToPolicy` or `BlobImmutableDueToLegalHold`, not S3's `AccessDenied` or `InvalidRequest` (Rule 22). Check those codes, not any 409: a current-version delete by ID is also 409.

## Rule 7 — Delete versions by ID, the current version by name

`ListObjectVersions` → List Blobs with versions: `BlobStates.Version` (.NET), `BlobListDetails.setRetrieveVersions(true)` (Java), `include=["versions"]` (Python). The SDK pages (no `KeyMarker`) and lists the current version too.

| SDK | Current-version flag | Delete one version |
|---|---|---|
| .NET | `BlobItem.IsLatestVersion` | `WithVersion(id).DeleteIfExistsAsync()` |
| Java | `BlobItem.isCurrentVersion()` | `getVersionClient(id).delete()` |
| Python | `BlobProperties.is_current_version` | `delete_blob(version_id=id)` |

- ⛔ Never use another language's flag or read it from `BlobItemProperties`; it doesn't resolve.
- Deleting the current version by ID fails with 409 `OperationNotAllowedOnRootBlob`: delete it by name, which makes it a previous version, then by its ID. To purge a blob, delete it by name, then every version ID.
- No delete markers: drop delete-marker loops with a `MIGRATION NOTE:`. After a by-ID delete of the current version, S3 promotes the next-newest version; Azure leaves none current. If callers rely on that, copy the version over the base blob.
- Deleting previous versions needs Storage Blob Data Owner, not Contributor.

## Rule 13 — Temporary restore vs. permanent tier change

S3 `RestoreObject(Days=N)` makes a temporary copy for N days; the object stays archived. Set Blob Tier rehydrates permanently, and charges continue at the new tier.

Rehydrate only Archive blobs: S3 rejects others with `InvalidObjectState`, but Set Blob Tier silently re-tiers them. Check the tier and fail the same way. Then pick:

| Source signal | Emit |
|---|---|
| `Days` omitted, 0, or a "keep" sentinel | (a) Set Blob Tier to Hot; drop `days` from the signature |
| Finite `Days`, and the source re-archives the same key | (a) |
| Finite `Days`, no re-archive, reads use the same key | (b) Set Blob Tier plus a lifecycle rule that re-archives after N days |
| Finite `Days`, reads use another key or bucket | (c) Copy Blob there with a tier and rehydrate priority; a lifecycle rule deletes the copy after N days |
| Unbounded runtime `Days`, or conflicting signals | Ask: offer (a)–(d) and your default, (b) for finite `Days`, else (a) |

(d), throw or 501, only when the user says exact temporary semantics are a contract.

- **(b):** at rehydration, set a blob index tag with a fixed value per N, such as `restore-days=7`; lifecycle filters match tags by equality. Add the rule to resources: `blobIndexMatch` on the tag; `tierToArchive` with `daysAfterModificationGreaterThan: 0` and `daysAfterLastTierChangeGreaterThan: N`. Until it's deployed, the code is wrong.
- **Priority:** S3 retrieval tier `Expedited` → `High`; `Standard` and `Bulk` → `Standard`, up to 15 hours. Reads fail with 409 until rehydration finishes.
- Leaving Archive within 180 days incurs an early-deletion fee; (c) avoids it.
- Each `MIGRATION NOTE:` names the option and lifecycle rule.

⛔ Never: a bare `SetBlobTier(Hot)` for finite `Days` with no re-archive; `days` kept in the signature but ignored (Rule 3); (b) or (c) without its lifecycle rule in resources and a gap row; asking the user when a row matches.

## Guiding Principle 4 — Storage class → access tier

| S3 `StorageClass` | Azure tier |
|---|---|
| `STANDARD` | Hot |
| `STANDARD_IA`, `ONEZONE_IA` | Cool |
| `GLACIER_IR` | Cold |
| `GLACIER`, `DEEP_ARCHIVE` | Archive |
| `INTELLIGENT_TIERING`, `EXPRESS_ONEZONE` | None: throw or 501; suggest lifecycle management |

- Set the tier on uploads and copies that set `StorageClass`; otherwise blobs take the account default. Map back where code reads it.
- Bucket lifecycle transitions become lifecycle rules in resources.
- Archive needs LRS, GRS, or RA-GRS; ZRS, GZRS, and RA-GZRS don't support it.

## Pitfall — Cleanup must skip blobs already gone

A delete that falls back to removing protection must catch not-found first, or blobs deleted earlier in the run enter the removal path and fail again. Check inside the removal helper too.

```python
try:
    blob.delete_blob()
except ResourceNotFoundError:
    pass  # already deleted
except HttpResponseError:
    remove_protection_and_delete(blob)
```

.NET: `RequestFailedException` with `Status == 404`. Java: `BlobStorageException` with `getStatusCode() == 404`. Report `Locked` versions and move on; never loop or sleep on them.

## Plan entries

- **Resources:** versioning on; version-level immutability on the account (creation only) or each Object Lock container (at creation); hierarchical namespace off, as it supports neither; LRS, GRS, or RA-GRS for Archive; lifecycle rules; Storage Blob Data Owner for an app identity that sets immutability policies, deletes previous versions, or writes tags, plus a control-plane role for immutable containers ([credentials](credentials.md)); subscription and resource group values.
- **Gaps:** each note above, including each `Locked` site and Rule 13 choice.
- **Audit:** each ⛔ violation is P0. Before cutover, confirm Rule 13 lifecycle rules are deployed ([cutover probes](cutover-probes.md)).
