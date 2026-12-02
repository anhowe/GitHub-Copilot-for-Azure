# .NET — S3 to Blob Storage

`AWSSDK.S3` → `Azure.Storage.Blobs` 12.x. [Global rules](../global-rules.md) apply; S3 operations map to Blob operations in [API mapping](../rules/api-mapping.md), and [credentials](../rules/credentials.md) picks the credential.

## Packages

| Need | Package |
|---|---|
| Blob data plane | `Azure.Storage.Blobs` |
| Token credentials | `Azure.Identity` |
| Blob Batch (`DeleteObjects`) | `Azure.Storage.Blobs.Batch` |
| Control plane (Rules 6, 13) | `Azure.ResourceManager.Storage` |
| Role assignments (Rule 14) | `Azure.ResourceManager.Authorization` |

Add packages with `dotnet add package`, from one release wave. Complete conversion removes `AWSSDK.S3`, keeping AWS packages that other services still use; dual mode keeps it.

## Client

```csharp
TokenCredential credential = hostEnvironment.IsDevelopment()
    ? new AzureCliCredential()
    : new ManagedIdentityCredential(
        ManagedIdentityId.FromUserAssignedClientId(configuration["AZURE_CLIENT_ID"]));
var service = new BlobServiceClient(new Uri(configuration["Storage:AccountUrl"]), credential); // account URL setting (Rule 5)
```

- AKS: `new WorkloadIdentityCredential()`. System-assigned identity: `ManagedIdentityId.SystemAssigned`. A console app without a generic host reads `DOTNET_ENVIRONMENT` itself.
- Build one `BlobServiceClient` per account and reuse it. Navigate with `GetBlobContainerClient(name)` and `GetBlobClient(name)`; block operations need `GetBlockBlobClient(name)` from `Azure.Storage.Blobs.Specialized`.
- Azure clients aren't `IDisposable`: remove `using var s3Client = …`. Pass `BlobServiceClient` or `BlobContainerClient` where code passed `IAmazonS3`.
- `AmazonS3Config.ServiceURL` and `ForcePathStyle` (MinIO, LocalStack) have no equivalent: the account URL comes from settings, and local runs use Azurite through `new BlobServiceClient("UseDevelopmentStorage=true")` in development settings only.
- Control plane: `new ArmClient(credential)`, then `GetSubscriptionResource(new ResourceIdentifier($"/subscriptions/{subscriptionId}"))` with the configured ID. Never `GetDefaultSubscriptionAsync()`.

## Operations

`BlobClient` unless noted.

| REST operation | .NET |
|---|---|
| Put Blob | `UploadAsync(stream, overwrite: true)`; with metadata or headers, `UploadAsync(stream, new BlobUploadOptions { Metadata = m, HttpHeaders = h })` |
| Put Block | `BlockBlobClient.StageBlockAsync(base64Id, stream)` |
| Put Block List | `BlockBlobClient.CommitBlockListAsync(base64Ids, options)` |
| Get Block List | `BlockBlobClient.GetBlockListAsync(BlockListTypes.All)` |
| Get Blob | `DownloadStreamingAsync(new BlobDownloadOptions { Range = new HttpRange(offset, length) })`, `DownloadContentAsync()`, `DownloadToAsync(path)` |
| Get Blob Properties | `GetPropertiesAsync()`; existence: `ExistsAsync()` |
| Set Blob Metadata | `SetMetadataAsync(metadata)` |
| Delete Blob | `DeleteIfExistsAsync()`; a version: `WithVersion(versionId).DeleteAsync()` |
| Undelete Blob | `UndeleteAsync()` |
| Blob Batch | `service.GetBlobBatchClient().DeleteBlobsAsync(uris)`, ≤ 256 per batch |
| List Blobs | `BlobContainerClient.GetBlobsAsync(traits, states, prefix)` or its `GetBlobsOptions` overload; `GetBlobsByHierarchyAsync` with a delimiter |
| Copy Blob | `StartCopyFromUriAsync(source)`, then `WaitForCompletionAsync()`; asynchronous, no 256 MiB limit |
| Copy Blob From URL | `SyncCopyFromUriAsync(source)`; source ≤ 256 MiB |
| Put Blob From URL | `BlockBlobClient.SyncUploadFromUriAsync(source, overwrite: true)`; source ≤ 5,000 MiB |
| Put Block From URL | `BlockBlobClient.StageBlockFromUriAsync(source, base64Id, options)` |
| Set Blob Tags, Get Blob Tags | `SetTagsAsync(tags)`, `GetTagsAsync()` → `Value.Tags` |
| Find Blobs by Tags | `FindBlobsByTagsAsync(expression)` on the service or container client |
| Set Blob Tier | `SetAccessTierAsync(AccessTier.Hot, rehydratePriority: RehydratePriority.Standard)` |
| Lease Blob | `GetBlobLeaseClient().AcquireAsync(duration)` |
| Create Container | `BlobContainerClient.CreateIfNotExistsAsync()` |
| Get Container Properties | `BlobContainerClient.GetPropertiesAsync()`, `ExistsAsync()` |
| Delete Container | `BlobContainerClient.DeleteAsync()` |
| List Containers | `service.GetBlobContainersAsync(prefix: prefix)` |
| Get User Delegation Key | `service.GetUserDelegationKeyAsync(startsOn, expiresOn)`; sign with `BlobSasBuilder.ToSasQueryParameters(key, accountName)` |
| Set Blob Immutability Policy | `SetImmutabilityPolicyAsync(new BlobImmutabilityPolicy { ExpiresOn = until, PolicyMode = BlobImmutabilityPolicyMode.Unlocked })` |
| Delete Blob Immutability Policy | `DeleteImmutabilityPolicyAsync()` |
| Set Blob Legal Hold | `SetLegalHoldAsync(hasLegalHold)` |
| Immutable container (control plane, Rule 6) | `BlobContainerCollection.CreateOrUpdateAsync(WaitUntil.Completed, name, new BlobContainerData { ImmutableStorageWithVersioning = new() { IsEnabled = true } })` |

## Errors

- `AmazonS3Exception` (`ErrorCode`, `StatusCode`) → `RequestFailedException` (`ErrorCode`, `Status`): `catch (RequestFailedException ex) when (ex.ErrorCode == BlobErrorCode.BlobNotFound)`. Code mapping: Rule 22 in [errors and ranges](../rules/errors-and-ranges.md).
- Identity failures surface on the first request as `AuthenticationFailedException` from `Azure.Identity`, not at client construction.
- Not supported: `throw new NotSupportedException(...)` under the `MIGRATION NOTE:`; ASP.NET Core endpoints return `StatusCodes.Status501NotImplemented`.

## Async

- Keep the async shape: `*Async` methods, `await`, and a `CancellationToken`. Never block on `.Result` or `.Wait()`.
- Listings return `AsyncPageable<T>`: `await foreach` follows continuation tokens, so delete manual `ContinuationToken` and `IsTruncated` loops. When callers pass tokens through, use `AsPages(continuationToken)`.

## Pitfalls

- Overwrite defaults differ (Rule 16): `UploadAsync(stream)` without `overwrite` fails with 409 on an existing blob, as does `SyncUploadFromUriAsync` without `overwrite: true`; the `BlobUploadOptions` overload and `CommitBlockListAsync` overwrite. `BlockBlobClient.UploadAsync` has no `overwrite` parameter. See [writes and copies](../rules/writes-and-copies.md).
- Block IDs are Base64 and equal in length per blob: `Convert.ToBase64String(Encoding.UTF8.GetBytes(partNumber.ToString("D6")))`.
- Versions: list with `BlobStates.Version`; the current version is `BlobItem.IsLatestVersion` (Rule 7).
- `HttpRange` takes offset and length: `new HttpRange(start, end - start + 1)` (Rule 21).
- Rewind a consumed stream (`Position = 0` when `CanSeek`) before uploading it (Rule 11).
- `GenerateSasUri` needs a shared key; with a token credential `CanGenerateSasUri` is false, so use a user delegation key (Rule 8).
- Replacing `TransferUtility`: set `StorageTransferOptions.MaximumConcurrency` in the upload or download options (Rule 25).
- Results sit in `Response<T>.Value`; `LastModified` is a `DateTimeOffset`.

## Tests

- Run tests against Azurite with `UseDevelopmentStorage=true`; Azurite has no hierarchical namespace. Assertion rules: [tests](../rules/tests.md).
- Replace `IAmazonS3` mocks with mocks of the storage abstraction, or of the Azure clients, whose methods are virtual; build results with `BlobsModelFactory`.
