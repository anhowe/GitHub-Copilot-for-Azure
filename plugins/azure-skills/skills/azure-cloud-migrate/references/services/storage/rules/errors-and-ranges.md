# Errors and Ranges — S3 to Blob Storage

Rules 21 and 22. [Global rules](../global-rules.md) apply. SDK details: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md).

## Rule 21 — Convert inclusive ranges to offset and length

S3 `Range: bytes=START-END` includes `END`. Azure SDKs take an offset and a byte count: `length = END - START + 1`.

| S3 range | .NET (`HttpRange`) | Java (`BlobRange`) | Python |
|---|---|---|---|
| `bytes=0-99` (100 bytes) | `DownloadStreamingAsync(new BlobDownloadOptions { Range = new HttpRange(0, 100) })` | `downloadStreamWithResponse(out, new BlobRange(0, 100L), null, null, false, timeout, Context.NONE)` | `download_blob(offset=0, length=100)` |
| `bytes=100-` (to the end) | `new HttpRange(100)` | `new BlobRange(100)` | `download_blob(offset=100)` |
| `bytes=-50` (last 50) | No suffix ranges: read the size from Get Blob Properties, then `offset = max(0, size - 50)`, `length = size - offset` | Same | Same |

- ⛔ Never pass `END` as the length. A count isn't an end offset; the off-by-one breaks every ranged read and part copy.
- The same arithmetic applies to `UploadPartCopy` `CopySourceRange` (Rule 9) and to code that builds or parses `Content-Range`.
- For a suffix range, send the ETag from Get Blob Properties as `If-Match` on the download, so a concurrent write can't shift the bytes.
- A start past the end fails with 416 `InvalidRange` on both services.
- Keep byte-range round-trip tests; they catch this bug ([tests](tests.md)).

## Rule 22 — Preserve S3 exception semantics

Callers' `catch` and `except` blocks must fire for the same conditions after conversion. Each SDK raises one exception type; branch on the status and the error code:

| Language | Exception | Status | Error code |
|---|---|---|---|
| .NET | `RequestFailedException` | `Status` | `ErrorCode == BlobErrorCode.BlobNotFound` |
| Java | `BlobStorageException` | `getStatusCode()` | `BlobErrorCode.BLOB_NOT_FOUND.equals(getErrorCode())` |
| Python | `HttpResponseError` | `status_code` | `error_code == StorageErrorCode.BLOB_NOT_FOUND` |

Python raises subclasses: `ResourceNotFoundError` (`BlobNotFound`, `ContainerNotFound`, `CannotVerifyCopySource`), `ResourceExistsError` (`BlobAlreadyExists`, `ContainerAlreadyExists`, `ContainerBeingDeleted`), `ResourceModifiedError` (`ConditionNotMet`), and `ClientAuthenticationError` (`AuthenticationFailed`).

| S3 code (status) | Azure code (status) | Watch for |
|---|---|---|
| `NoSuchKey` (404); HEAD: `404` or `NotFound` | `BlobNotFound` (404) | S3 HEAD errors have no body, so code often matches the status |
| `NoSuchBucket` (404) | `ContainerNotFound` (404) | |
| `BucketAlreadyOwnedByYou`, `BucketAlreadyExists` (409) | `ContainerAlreadyExists` (409) | Container names are per account, so "owned by another account" doesn't arise |
| `BucketNotEmpty` (409) | None | Azure deletes non-empty containers (Rule 18) |
| `PreconditionFailed` (412) on `If-Match` | `ConditionNotMet` (412) | |
| `PreconditionFailed` (412) on a create-only write | `BlobAlreadyExists` (409) | Status differs (Rule 16) |
| `NotModified` (304) | `ConditionNotMet` (304) | |
| `InvalidRange` (416) | `InvalidRange` (416) | |
| `AccessDenied` (403) | `AuthorizationPermissionMismatch` (role or SAS too narrow), `AuthorizationFailure` (network rules), `AuthenticationFailed` (bad credential), all 403 | Keep the distinction in messages |
| `AccessDenied` (403) deleting a retained or held object | `BlobImmutableDueToPolicy`, `BlobImmutableDueToLegalHold` (409) | Status differs (Rule 6) |
| `InvalidObjectState` (403) reading an archived object | `BlobArchived` (409) | Status differs (Rule 13) |
| `NoSuchObjectLockConfiguration` (404) | None: the property is empty | Test for null instead of catching |
| `NoSuchUpload` (404); `EntityTooSmall`, `InvalidPartOrder` (400) | None | No upload IDs, part-size minimum, or order rule |
| `InvalidPart` (400) | `InvalidBlockList` (400) | A listed block was never staged |
| `SlowDown` (503) | `ServerBusy` (503) | The SDK retries it |
| None: `DeleteObject` on a missing key succeeds | `BlobNotFound` (404) | Treat as success |
| None | `ContainerBeingDeleted` (409) | Azure only; retry after the delete finishes |

- Catch the Azure exception, test the status and code, and raise what callers already catch, keeping the status, request ID, and message.
- In dual mode, map both backends to one domain exception at the abstraction. In complete conversion, don't keep S3 SDK types alive to throw them: add a domain exception, such as `ObjectNotFoundException`, and update callers.
- ⛔ Never widen a typed S3 catch to `catch (Exception)` or `except Exception:`; it hides real failures.
- Never swallow an Azure-only code (immutability, `BlobArchived`, `ContainerBeingDeleted`): rethrow it with a `MIGRATION NOTE:`.
- Writes are two-mode (Rule 16): an unconditional write never fails on conflict and needs no catch; only conditional writes map to `BlobAlreadyExists` or `ConditionNotMet`.
- Tests keep asserting the specific type and code ([tests](tests.md)).

```text
// MIGRATION NOTE: [Rule 22] S3 returned 403 AccessDenied for a retained object → Blob returns 409 BlobImmutableDueToPolicy. Confirm callers handle the new status.
```
