# Writes and Copies — S3 to Blob Storage

Rules 9–12, 16, and 17, plus multipart uploads. [Global rules](../global-rules.md) apply. SDK details: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md).

## Multipart uploads

| S3 | Blob operation | Do |
|---|---|---|
| `CreateMultipartUpload` | None: no upload session | Keep metadata, headers, and conditions until commit; return a local GUID if callers need an `UploadId` |
| `UploadPart` | Put Block | Block ID from the part number |
| `UploadPartCopy` | Put Block From URL | Rule 9 |
| `CompleteMultipartUpload` | Put Block List | IDs in part order; Rules 10 and 16 |
| `AbortMultipartUpload` | None | No-op with a `MIGRATION NOTE:`; uncommitted blocks expire a week after the last Put Block |
| `ListParts` | Get Block List, uncommitted | Part numbers from the IDs; sizes, no ETags |
| `ListMultipartUploads` | None | Throw or 501. Listing uncommitted blobs finds only names with staged blocks, without upload IDs; use it only if the user agrees |

- **Block IDs:** Base64, at most 64 bytes before encoding, one length per blob, including stale blocks from earlier attempts (else 400). Use one fixed-width scheme app-wide: a zero-padded part number (`000001`), prefixed with a local upload GUID if `ListParts` must separate uploads. .NET and Java take Base64; Python encodes IDs itself.
- **Order:** commit IDs in part order, never in worker completion order. Get Block List returns uncommitted blocks alphabetically: sort by decoded part number.
- **One name, one pool:** a commit discards every uncommitted block it doesn't list, so concurrent uploads to one name destroy each other. Serialize them, with a `MIGRATION NOTE:` if callers relied on parallel uploads.
- Up to 50,000 committed blocks of up to 4,000 MiB each; S3's 5 MiB part minimum doesn't apply. Put Block returns no ETag: track block IDs instead of part ETags.

## Rule 9 — Copy part ranges server-side

`UploadPartCopy` becomes Put Block From URL on the destination's block blob client: `StageBlockFromUriAsync` with `SourceRange` (.NET), `stageBlockFromUrl` with a `BlobRange` (Java), `stage_block_from_url` with `source_offset` and `source_length` (Python).

- ⛔ Never download and re-upload: it doubles egress and holds the bytes in memory.
- `CopySourceRange=bytes=a-b` is inclusive: `offset = a`, `length = b - a + 1` (Rule 21). Split ranges over 4,000 MiB.
- **Source authorization** (also Rule 17): use a user delegation SAS on the source URL ([SAS](sas.md)), or a Microsoft Entra bearer token (scope `https://storage.azure.com/.default`) in `SourceAuthentication` (.NET), `setSourceAuthorization` (Java), or `source_authorization="Bearer <token>"` (Python). For a source in another account, use a SAS. A missing grant fails with `CannotVerifyCopySource` (Python: `ResourceNotFoundError`).

## Rule 10 — Set metadata in the upload call

Pass metadata and content headers in the call that writes the content: `Metadata` and `HttpHeaders` on `BlobUploadOptions` or `CommitBlockListOptions` (.NET); `setMetadata` and `setHeaders` on the upload or commit options (Java); `metadata=` and `content_settings=` (Python).

- ⛔ Never upload and then set metadata: readers see the blob without it, and it costs a second request.
- Metadata names must be valid C# identifiers; S3 keys with hyphens, such as `content-owner`, fail with 400 `InvalidMetadata`. Rename them the same way on write and read, with a `MIGRATION NOTE:`.

## Rule 11 — Never upload a consumed stream

Hashing, measuring, logging, or compressing a stream before the upload leaves it at the end; the upload then sends zero bytes or throws.

- Buffer once (`byte[]`, `bytes`) and give each consumer a fresh `MemoryStream`, `ByteArrayInputStream`, or `io.BytesIO`; or rewind: `Position = 0` when `CanSeek` (.NET), `mark()` and `reset()` (Java), `seek(0)` (Python); or pass content the SDK can reread: `BinaryData`, a byte array, or a file path.
- `Stream.Length` and `InputStream.available()` don't read; `CopyToAsync`, `ReadAsync`, `readAllBytes()`, and Python `read()` do.

## Rule 12 — One object, one blob

A chunked or streaming `PutObject` (unknown length, `aws-chunked`, `Transfer-Encoding: chunked`) becomes one blob: the SDK upload helper with the stream, or one Put Block per chunk and one Put Block List.

- ⛔ Never write chunks as separate blobs, such as `name.0` and `name.1`.
- A serial staging loop is correct but slow: apply Rule 25 ([throughput and checksums](throughput-and-checksums.md)).

## Rule 16 — Preserve overwrite semantics

S3 `PutObject`, `CopyObject`, and `CompleteMultipartUpload` overwrite unless the request sets a condition. Azure defaults vary by call:

- **Create-only** (409 `BlobAlreadyExists`): .NET `BlobClient.UploadAsync(content)`, `BlobContainerClient.UploadBlobAsync`, `SyncUploadFromUriAsync`; Java `upload(data)`, `uploadFromFile(path)`, `BlockBlobClient.upload(stream, length)`, `commitBlockList(ids)`, `uploadFromUrl(url)`; Python `upload_blob`, `upload_blob_from_url`. For S3's overwrite, pass `overwrite: true` (.NET), the `true` overload (Java), or `overwrite=True` (Python).
- **Overwrite:** .NET options overloads without `Conditions`, `BlockBlobClient.UploadAsync`, `CommitBlockListAsync`, `SyncCopyFromUriAsync`; Java options overloads without request conditions, `copyFromUrl`; Python `commit_block_list`, `start_copy_from_url`.

| S3 condition | .NET `BlobRequestConditions` | Java `BlobRequestConditions` | Python | Azure conflict |
|---|---|---|---|---|
| `If-None-Match: *` | `IfNoneMatch = ETag.All` | `setIfNoneMatch("*")` | `upload_blob(data)` | 409 `BlobAlreadyExists` (S3: 412) |
| `If-Match` | `IfMatch = new ETag(etag)` | `setIfMatch(etag)` | `overwrite=True, etag=etag, match_condition=MatchConditions.IfNotModified` | 412 `ConditionNotMet` |

- Search the source for `IfNoneMatch` and `IfMatch`, ignoring case. Catch conflicts and raise what callers expect ([errors and ranges](errors-and-ranges.md)).
- ⛔ Never add `overwrite: true` where the source sent `If-None-Match`: it silently clobbers.
- ⛔ Never add a create-only condition "to be safe" to an unconditional source: every re-upload fails.
- `overwrite: true` is C# only, and no options class has an `Overwrite` property. When an options overload hides the intent, add a plain comment (`// Overwrites, as S3 PutObject did`); it isn't a gap, so no `MIGRATION NOTE:`.

## Rule 17 — Copy objects synchronously from URL

S3 `CopyObject` returns once the copy exists. Pick by source size:

| Source | Blob operation | .NET | Java | Python | Metadata and properties |
|---|---|---|---|---|---|
| ≤ 256 MiB | Copy Blob From URL | `SyncCopyFromUriAsync` | `copyFromUrl` | `start_copy_from_url(url, requires_sync=True)` | Copies source metadata (unless the call sets some) and system properties; overwrites |
| ≤ 5,000 MiB | Put Blob From URL | `BlockBlobClient.SyncUploadFromUriAsync` | `BlockBlobClient.uploadFromUrl` | `upload_blob_from_url` | Copies standard properties; call metadata replaces the source's; create-only: set overwrite |
| Larger | Copy Blob, awaited | `StartCopyFromUriAsync`, then `WaitForCompletionAsync()` | `beginCopy(url, interval).waitForCompletion()` | `start_copy_from_url(url)`, then poll `get_blob_properties().copy.status` | As Copy Blob From URL; fallback only |

- ⛔ Never download and re-upload.
- ⛔ Never return from Copy Blob before its status is `success`; raise on `failed` or `aborted`.
- `MetadataDirective=COPY` (the default): prefer Copy Blob From URL; with Put Blob From URL, pass the source metadata explicitly. `REPLACE`: pass the new metadata.
- S3 copies tags; Azure doesn't unless the copy-source tags mode is `COPY`.
- Map `CopySourceIf*` to the call's source conditions; destination conditions follow Rule 16.
- Source authorization as in Rule 9. Copy Blob in the same account uses the caller's Microsoft Entra authorization; another account's source needs a SAS.
