# API Mapping — S3 to Blob Storage

Maps S3 operations to Blob Storage REST operations; load the row's rule file before converting a call. SDK method names: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md).

| Rules | File |
|---|---|
| 3 | [Global rules](../global-rules.md) |
| 4, 5, 24 | [Addressing and storage targets](addressing-and-targets.md) |
| 6, 7, 13 | [Versions, immutability, and tiers](versions-immutability-tiers.md) |
| 8 | [SAS](sas.md) |
| 9–12, 16, 17 | [Writes and copies](writes-and-copies.md) |
| 14, 19, 28 | [Access control](access-control.md) |
| 18, 27 | [Containers and accounts](containers-and-accounts.md) |
| 21, 22 | [Errors and ranges](errors-and-ranges.md) |
| 25 | [Throughput and checksums](throughput-and-checksums.md) |
| 29 | [Events](events.md) |

**No equivalent** rows follow Rule 3: throw or return 501, add a `MIGRATION NOTE:`, and suggest the closest alternative. For an unlisted operation, check the [Blob Storage REST operations](https://learn.microsoft.com/rest/api/storageservices/operations-on-blobs), then Rule 3.

## Objects

| S3 operation | Blob operation | Rule | Notes |
|---|---|---|---|
| `PutObject` | Put Blob; Put Block + Put Block List for large or unknown-length bodies | 10–12, 16, 25 | Metadata in the same call; keep overwrite semantics; one object is one blob. `StorageClass` → access tier (Rule 13) |
| `PostObject` (HTML form) | **No equivalent** | 3, 8 | A `PutObject` simulation converts as `PutObject`; browser uploads: presigned POST in [SAS](sas.md) |
| `GetObject` | Get Blob | 21, 22 | S3 range end is inclusive; Azure takes offset + length |
| `HeadObject`, `GetObjectAttributes` | Get Blob Properties | 22, 24 | Hierarchical namespace: a directory marker returns 200; report not found. `ObjectParts` → Get Block List |
| `CopyObject` | Copy Blob From URL (≤ 256 MiB) or Put Blob From URL (≤ 5,000 MiB); otherwise Copy Blob, polled to completion | 17 | Never download and re-upload; an unreadable source needs a read SAS (Rule 8) |
| `CopyObject` onto itself | Set Blob Metadata (`MetadataDirective=REPLACE`) or Set Blob Tier (new `StorageClass`) | 10, 13 | Azure changes these in place |
| `DeleteObject` | Delete Blob | 7 | Missing key: S3 succeeds, Azure returns 404; treat it as success. Delete the current version by name, not version ID |
| `DeleteObjects` | Blob Batch of Delete Blob, ≤ 256 per batch (S3: 1,000) | 7, 22 | Not atomic; report per-key errors as S3 did |
| `ListObjectsV2`, `ListObjects` | List Blobs | 24 | Continuation token → marker. Hierarchical namespace: `prefix=foo/` also returns `foo`, and directory markers list as 0-byte blobs |
| `ListObjectVersions` | List Blobs with versions | 7 | No delete markers: a deleted blob has versions but no current version. Drop delete-marker loops with a `MIGRATION NOTE:` |
| Undelete (delete a delete marker) | Copy Blob from the newest previous version onto the base blob | 7 | Undelete Blob restores only soft-deleted items |
| `PutObjectTagging`, `GetObjectTagging`, `DeleteObjectTagging` | Set Blob Tags, Get Blob Tags, Set Blob Tags with an empty set | 3 | Unsupported on hierarchical namespace. Only ASCII letters, digits, space, and `+ - . / : = _`. Needs Storage Blob Data Owner; Storage Blob Data Contributor can't read or set tags |
| `PutObjectRetention`, `GetObjectRetention` | Set Blob Immutability Policy, Get Blob Properties | 6 | Needs version-level immutability. GOVERNANCE ≈ unlocked, COMPLIANCE ≈ locked. `BypassGovernanceRetention` → Delete Blob Immutability Policy (unlocked only) |
| `PutObjectLegalHold`, `GetObjectLegalHold` | Set Blob Legal Hold, Get Blob Properties | 6 | |
| `RestoreObject` | Set Blob Tier, or Copy Blob with a rehydrate priority | 13 | S3 restore is temporary, Azure rehydration permanent; never a bare tier change |
| `PutObjectAcl`, `GetObjectAcl` | **No equivalent** | 14, 19 | Azure RBAC (control plane) or container public access |
| `SelectObjectContent` | Query Blob Contents | 3 | CSV and JSON only; no Parquet |
| Presigned GET or PUT URL | Get User Delegation Key, then a user delegation SAS | 8 | Never copy `ExpiresIn` literally |
| Presigned POST | **No equivalent** | 8 | |

## Multipart uploads

| S3 operation | Blob operation | Rule | Notes |
|---|---|---|---|
| `CreateMultipartUpload` (`InitiateMultipartUpload`) | None needed | 12, 25 | No upload ID; note callers that kept one. Blocks belong to the blob name: serialize concurrent uploads to one name |
| `UploadPart` | Put Block | 12, 25 | Block IDs are Base64 and equal in length per blob; zero-pad the part number. ≤ 50,000 blocks (S3: 10,000 parts). Stage concurrently |
| `UploadPartCopy` | Put Block From URL | 9 | Server-side range copy |
| `CompleteMultipartUpload` | Put Block List | 12, 16 | Blocks in part order; unlisted blocks are discarded. The ETag has no `-N` suffix |
| `AbortMultipartUpload` | **No equivalent** | 3 | Uncommitted blocks expire a week after the last Put Block. Keep a no-op with a `MIGRATION NOTE:`; flag callers needing immediate cleanup |
| `ListParts` | Get Block List (uncommitted) | 12 | Block IDs and sizes; no part ETags |
| `ListMultipartUploads` | **No equivalent** | 3 | No upload sessions; List Blobs with uncommitted blobs finds only names with staged blocks. Throw unless the user accepts that |

## Buckets

| S3 operation | Blob operation | Rule | Notes |
|---|---|---|---|
| `CreateBucket` | Create Container | 18, 19, 27 | Lowercase letters, digits, and hyphens; 3–63 characters. `LocationConstraint` is an account property |
| `CreateBucket` with Object Lock | Create the container through the control plane with version-level immutability | 6 | Needs subscription and resource group settings |
| `DeleteBucket` | Delete Container | 6, 18 | Azure deletes non-empty containers; S3 fails with `BucketNotEmpty`. Immutable containers go through the control plane |
| `ListBuckets` | List Containers | 27 | One account per call |
| `HeadBucket` | Get Container Properties | 22 | |
| Bucket policy APIs | **No equivalent** | 14, 28 | Azure RBAC (control plane); never SAS or a stored access policy |
| Bucket ACL APIs | Container public access (partial) | 19 | |
| Bucket notification APIs | Event Grid subscriptions | 29 | |

## Mappings with subtle caveats

| S3 feature | Azure | Caveat | Rule |
|---|---|---|---|
| Versioning | Blob versioning (account setting) | Delete-by-version semantics differ | 7 |
| SHA-1, SHA-256, CRC32, CRC32C checksums | MD5 and CRC64 | Gap; per-block CRC64 isn't automatic | 25 |
| Conditional requests | `If-Match`, `If-None-Match` | Create-only conflict is 409, not 412 | 16, 22 |
| ETags | Opaque ETags | Never the body's MD5; check integrity with Content-MD5 or CRC64 | 25 |
| Requester Pays, Express One Zone | **No equivalent** | Throw or 501 | 3 |
| Intelligent-Tiering | **No equivalent** | Throw or 501; suggest lifecycle management | 13 |
| CRT or transfer manager | Concurrent Put Block or ranged Get Blob, or the SDK transfer helpers | Set concurrency explicitly; a serial port silently loses throughput | 25 |

## Management features

Principle 2 in [global rules](../global-rules.md): configure Blob-native features on the account; don't reimplement S3 management APIs. Lifecycle → lifecycle management policies; replication → object replication; inventory → blob inventory; CORS → Blob service CORS rules; logging and metrics → Azure Monitor; versioning, encryption, and public access block → account properties.

- Record each setting in the `plan.md` Resources table for `azure-prepare`.
- On the Azure path, replace a runtime configuration call with a `MIGRATION NOTE:` naming the account setting. If the app must change settings at run time, use the storage management SDK (subscription and resource group settings) or throw (Rule 3).
