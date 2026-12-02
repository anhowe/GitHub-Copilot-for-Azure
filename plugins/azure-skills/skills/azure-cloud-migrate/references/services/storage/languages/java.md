# Java — S3 to Blob Storage

AWS SDK for Java 2.x (`software.amazon.awssdk:s3`) or 1.x (`com.amazonaws:aws-java-sdk-s3`) → `com.azure:azure-storage-blob` 12.x. [Global rules](../global-rules.md) apply; S3 operations map to Blob operations in [API mapping](../rules/api-mapping.md), and [credentials](../rules/credentials.md) picks the credential.

## Packages

| Need | Artifact |
|---|---|
| Blob data plane | `com.azure:azure-storage-blob` |
| Token credentials | `com.azure:azure-identity` |
| Blob Batch (`DeleteObjects`) | `com.azure:azure-storage-blob-batch` |
| Control plane (Rules 6, 13) | `com.azure.resourcemanager:azure-resourcemanager-storage` |
| Role assignments (Rule 14) | `com.azure.resourcemanager:azure-resourcemanager-authorization` |

Import `com.azure:azure-sdk-bom` in `dependencyManagement`, where the AWS BOM was, so client libraries come from one release wave; check `mvn dependency:tree` for conflicts. Complete conversion removes the S3 artifact and keeps the AWS BOM only for other AWS services; dual mode keeps both. If a shared parent POM declares the S3 artifact in `<dependencies>` and other modules still use S3, move it into those modules' POMs rather than leave the converted module inheriting it; record the move in `plan.md`, not as a `MIGRATION NOTE:`.

## Client

```java
TokenCredential credential = "development".equalsIgnoreCase(System.getenv("ENVIRONMENT"))
    ? new AzureCliCredentialBuilder().build()
    : new ManagedIdentityCredentialBuilder().clientId(System.getenv("AZURE_CLIENT_ID")).build();
BlobServiceClient service = new BlobServiceClientBuilder()
    .endpoint(accountUrl) // account URL setting (Rule 5)
    .credential(credential)
    .buildClient();
```

- AKS: `new WorkloadIdentityCredentialBuilder().build()`. System-assigned identity: omit `clientId`. Spring apps gate on a profile instead.
- `S3Client.builder()` settings: drop `region`; `endpointOverride` with `forcePathStyle(true)` (MinIO, LocalStack) → the account URL setting; `EnvironmentVariableCredentialsProvider` → the token credential. Local runs use Azurite through `.connectionString("UseDevelopmentStorage=true")` in local settings only.
- Azure clients aren't `AutoCloseable`: remove `try (S3Client s3Client = …)` resource blocks. Build one `BlobServiceClient` and reuse it; navigate with `getBlobContainerClient(name)`, `getBlobClient(name)`, and `blobClient.getBlockBlobClient()` for block operations.
- Control plane: `StorageManager.authenticate(credential, new AzureProfile(tenantId, subscriptionId, AzureCloud.AZURE_PUBLIC_CLOUD))` with configured IDs. With `AzureResourceManager` (artifact `azure-resourcemanager`), call `withSubscription(subscriptionId)`, never `withDefaultSubscription()`.

## Operations

`BlobClient` unless noted.

| REST operation | Java |
|---|---|
| Put Blob | `upload(data, length, true)`, `uploadFromFile(path, true)`; with metadata or headers, `uploadWithResponse(new BlobParallelUploadOptions(data).setMetadata(m).setHeaders(h), timeout, context)` |
| Put Block | `BlockBlobClient.stageBlock(base64Id, BinaryData.fromBytes(bytes))` |
| Put Block List | `BlockBlobClient.commitBlockList(base64Ids, true)` |
| Get Block List | `BlockBlobClient.listBlocks(BlockListType.ALL)` |
| Get Blob | `downloadContent()`, `downloadStream(out)`, `openInputStream()`; a range: `openInputStream(new BlobRange(offset, count), null)` |
| Get Blob Properties | `getProperties()`; existence: `exists()` |
| Set Blob Metadata | `setMetadata(map)` |
| Delete Blob | `deleteIfExists()`; a version: `getVersionClient(versionId).delete()` |
| Undelete Blob | `undelete()` |
| Blob Batch | `new BlobBatchClientBuilder(service).buildClient().deleteBlobs(urls, DeleteSnapshotsOptionType.INCLUDE)`, ≤ 256 per batch |
| List Blobs | `BlobContainerClient.listBlobs(new ListBlobsOptions().setPrefix(p).setDetails(details), timeout)`; `listBlobsByHierarchy(delimiter, options, timeout)` |
| Copy Blob | `beginCopy(sourceUrl, pollInterval)`, then `waitForCompletion()`; asynchronous, no 256 MiB limit |
| Copy Blob From URL | `copyFromUrl(sourceUrl)`; source ≤ 256 MiB |
| Put Blob From URL | `BlockBlobClient.uploadFromUrl(sourceUrl, true)`; source ≤ 5,000 MiB |
| Put Block From URL | `BlockBlobClient.stageBlockFromUrl(base64Id, sourceUrl, new BlobRange(offset, count))` |
| Set Blob Tags, Get Blob Tags | `setTags(map)`, `getTags()` |
| Find Blobs by Tags | `findBlobsByTags(query)` on the service or container client |
| Set Blob Tier | `setAccessTier(AccessTier.HOT)`; with a priority, `setAccessTierWithResponse(tier, RehydratePriority.STANDARD, null, timeout, context)` |
| Lease Blob | `new BlobLeaseClientBuilder().blobClient(blobClient).buildClient().acquireLease(seconds)` |
| Create Container | `BlobContainerClient.createIfNotExists()` |
| Get Container Properties | `BlobContainerClient.getProperties()`, `exists()` |
| Delete Container | `BlobContainerClient.delete()` |
| List Containers | `service.listBlobContainers(new ListBlobContainersOptions().setPrefix(p), timeout)` |
| Get User Delegation Key | `service.getUserDelegationKey(start, expiry)`; sign with `generateUserDelegationSas(values, key)` |
| Set Blob Immutability Policy | `setImmutabilityPolicy(new BlobImmutabilityPolicy().setExpiryTime(until).setPolicyMode(BlobImmutabilityPolicyMode.UNLOCKED))` |
| Delete Blob Immutability Policy | `deleteImmutabilityPolicy()` |
| Set Blob Legal Hold | `setLegalHold(hasLegalHold)` |

## Errors

- `S3Exception` and subclasses such as `NoSuchKeyException` (`awsErrorDetails().errorCode()`, `statusCode()`; 1.x: `AmazonS3Exception`) → `BlobStorageException`: `BlobErrorCode.BLOB_NOT_FOUND.equals(e.getErrorCode())`, `e.getStatusCode()`. Code mapping: Rule 22 in [errors and ranges](../rules/errors-and-ranges.md).
- Identity failures surface on the first request as `ClientAuthenticationException`, not at client construction.
- Not supported: `throw new UnsupportedOperationException(...)` under the `MIGRATION NOTE:`; Spring endpoints return `HttpStatus.NOT_IMPLEMENTED`.

## Async

- `S3Client` → `BlobServiceClient` (`buildClient()`); `S3AsyncClient` → `BlobServiceAsyncClient` (`buildAsyncClient()`), which returns Reactor `Mono` and `Flux`. Where callers expect a `CompletableFuture`, use `mono.toFuture()`; never call `block()` inside a reactive chain.
- `listBlobs` returns `PagedIterable` (async: `PagedFlux`), which follows continuation tokens, so delete manual `continuationToken` and `isTruncated` loops. When callers pass tokens through, use `iterableByPage(continuationToken)`.

## Pitfalls

- Overwrite defaults differ (Rule 16): `upload(data)`, `upload(data, length)`, `uploadFromFile(path)`, `commitBlockList(ids)`, and `uploadFromUrl(url)` fail with 409 when the blob exists. Pass `true` wherever S3 overwrote. See [writes and copies](../rules/writes-and-copies.md).
- Block IDs are Base64 and equal in length per blob: `Base64.getEncoder().encodeToString(String.format("%06d", part).getBytes(UTF_8))`.
- Versions: list with `BlobListDetails.setRetrieveVersions(true)`; the current version is `BlobItem.isCurrentVersion()` (Rule 7).
- `BlobRange(offset, count)` takes a length; S3's end is inclusive (Rule 21).
- A consumed `InputStream` uploads nothing: buffer it, or `mark` and `reset` (Rule 11).
- With a token credential, `generateSas` throws; use `generateUserDelegationSas` (Rule 8).
- Replacing `S3TransferManager`: set `ParallelTransferOptions.setMaxConcurrency` and the block size explicitly (Rule 25).
- Timestamps are `OffsetDateTime`, not `Instant`.

## Tests

- Run tests against Azurite with `UseDevelopmentStorage=true`; Azurite has no hierarchical namespace. Assertion rules: [tests](../rules/tests.md).
- Replace mocks of `S3Client` with mocks of the storage abstraction, or run against Azurite.
