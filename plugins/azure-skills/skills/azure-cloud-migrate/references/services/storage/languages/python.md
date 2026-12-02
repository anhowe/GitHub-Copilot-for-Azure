# Python — S3 to Blob Storage

`boto3` and `botocore` → `azure-storage-blob` 12.x. [Global rules](../global-rules.md) apply; S3 operations map to Blob operations in [API mapping](../rules/api-mapping.md), and [credentials](../rules/credentials.md) picks the credential.

## Packages

| Need | Package |
|---|---|
| Blob data plane, including Blob Batch | `azure-storage-blob` |
| Token credentials | `azure-identity` |
| Async transport (Rule 20) | `aiohttp` |
| Control plane (Rules 6, 13) | `azure-mgmt-storage` |
| Role assignments (Rule 14) | `azure-mgmt-authorization` |

Update `requirements.txt` or `pyproject.toml`, then run `pip install --dry-run` and `pip check`. Complete conversion removes `boto3`, `botocore`, `aioboto3`, and `moto` unless other AWS code uses them; dual mode keeps them.

## Client

```python
from azure.identity import AzureCliCredential, ManagedIdentityCredential
from azure.storage.blob import BlobServiceClient

if os.environ.get("ENVIRONMENT", "").lower() == "development":
    credential = AzureCliCredential()
else:
    credential = ManagedIdentityCredential(client_id=os.environ.get("AZURE_CLIENT_ID"))
service = BlobServiceClient(account_url, credential=credential)  # account URL setting (Rule 5)
```

- AKS: `WorkloadIdentityCredential()`. System-assigned identity: omit `client_id`.
- `boto3.client("s3", endpoint_url=…, region_name=…, config=Config(s3={"addressing_style": "path"}))` → the account URL setting; drop the region and addressing style. Local runs use Azurite through `BlobServiceClient.from_connection_string("UseDevelopmentStorage=true")` in local settings only.
- Build one `BlobServiceClient` and reuse it; navigate with `get_container_client(name)` and `get_blob_client(name)`.
- Control plane: `StorageManagementClient(credential, subscription_id)` with the configured subscription ID.

## Operations

`BlobClient` unless noted.

| REST operation | Python |
|---|---|
| Put Blob | `upload_blob(data, overwrite=True, metadata=m, content_settings=ContentSettings(content_type=t))` |
| Put Block | `stage_block(block_id, data)` |
| Put Block List | `commit_block_list([BlobBlock(block_id=i) for i in ids])` |
| Get Block List | `get_block_list("all")` → `(committed, uncommitted)` |
| Get Blob | `download_blob(offset=o, length=n).readall()`, or `.readinto(stream)` |
| Get Blob Properties | `get_blob_properties()`; existence: `exists()` |
| Set Blob Metadata | `set_blob_metadata(metadata)` |
| Delete Blob | `delete_blob()`; a version: `delete_blob(version_id=v)` |
| Undelete Blob | `undelete_blob()` |
| Blob Batch | `ContainerClient.delete_blobs(*names)`, ≤ 256 per call |
| List Blobs | `ContainerClient.list_blobs(name_starts_with=p, include=["versions", "metadata"])`; `walk_blobs(name_starts_with=p, delimiter="/")` |
| Copy Blob | `start_copy_from_url(source_url)`, then poll `get_blob_properties().copy.status`; asynchronous, no 256 MiB limit |
| Copy Blob From URL | `start_copy_from_url(source_url, requires_sync=True)`; source ≤ 256 MiB |
| Put Blob From URL | `upload_blob_from_url(source_url, overwrite=True)`; source ≤ 5,000 MiB |
| Put Block From URL | `stage_block_from_url(block_id, source_url, source_offset=o, source_length=n)` |
| Set Blob Tags, Get Blob Tags | `set_blob_tags(tags)`, `get_blob_tags()` |
| Find Blobs by Tags | `find_blobs_by_tags(filter_expression)` on the service or container client |
| Set Blob Tier | `set_standard_blob_tier(StandardBlobTier.HOT, rehydrate_priority=RehydratePriority.STANDARD)` |
| Lease Blob | `acquire_lease(lease_duration=-1)` → `BlobLeaseClient` |
| Create Container | `ContainerClient.create_container()` |
| Get Container Properties | `ContainerClient.get_container_properties()`, `exists()` |
| Delete Container | `ContainerClient.delete_container()` |
| List Containers | `service.list_containers(name_starts_with=p)` |
| Get User Delegation Key | `service.get_user_delegation_key(start, expiry)`; sign with `generate_blob_sas(…, user_delegation_key=key)` |
| Set Blob Immutability Policy | `set_immutability_policy(ImmutabilityPolicy(expiry_time=until, policy_mode=BlobImmutabilityPolicyMode.UNLOCKED))` |
| Delete Blob Immutability Policy | `delete_immutability_policy()` |
| Set Blob Legal Hold | `set_legal_hold(legal_hold)` |

## Errors

- `botocore.exceptions.ClientError` (`e.response["Error"]["Code"]`) and modeled exceptions such as `NoSuchKey` → `azure.core.exceptions.HttpResponseError` (`e.error_code`, `e.status_code`) and its subclasses `ResourceNotFoundError`, `ResourceExistsError`, and `ResourceModifiedError` (412). Compare `e.error_code` with the code string, such as `"BlobNotFound"`. Code mapping: Rule 22 in [errors and ranges](../rules/errors-and-ranges.md).
- Identity failures surface on the first request as `ClientAuthenticationError`, not at client construction.
- Not supported: `raise NotImplementedError(...)` under the `# MIGRATION NOTE:`; web endpoints return 501.

## Rule 20 — Async code uses the `.aio` submodules

| Sync | Async |
|---|---|
| `azure.storage.blob`: `BlobServiceClient`, `ContainerClient`, `BlobClient`, `BlobPrefix` | `azure.storage.blob.aio`: same names |
| `azure.identity` credentials | `azure.identity.aio` credentials |

- Never mix sync clients into async code. Replace `aiobotocore` or `aioboto3` sessions and clients entirely; the async Azure client is asyncio-native.
- `list_blobs` and `walk_blobs` return `AsyncItemPaged`: iterate with `async for`.
- Close credentials and clients: `async with credential, BlobServiceClient(url, credential=credential) as service:`, or `await close()` on each; otherwise sessions leak with "Unclosed client session" warnings.
- `await blob.download_blob()` returns a downloader whose `readall()` and `read()` are coroutines. If callers expect S3's `response["Body"].read()`, make the wrapper's `read` awaitable; never call `asyncio.run()` inside a request handler.

## Pitfalls

- Overwrite defaults (Rule 16): `upload_blob` and `upload_blob_from_url` default to `overwrite=False` and raise `ResourceExistsError` when the blob exists; `commit_block_list` overwrites. Pass `overwrite=True` wherever S3 overwrote. See [writes and copies](../rules/writes-and-copies.md).
- The SDK Base64-encodes block IDs: pass plain strings of equal length per blob, such as `f"{part:06d}"`.
- `get_block_list()` defaults to committed blocks; `ListParts` needs `"uncommitted"` or `"all"`.
- Listing takes `name_starts_with=`, not `Prefix=`. Versions need `include=["versions"]`; the current one has `is_current_version` (Rule 7).
- `download_blob(offset, length)` takes a length; S3's end is inclusive (Rule 21).
- `max_concurrency` defaults to 1 on `upload_blob` and `download_blob`. Set it when replacing `upload_file`, `download_file`, or a `TransferConfig` (Rule 25); for files, pass an object opened with `"rb"`.
- Rewind a consumed stream with `seek(0)` before uploading it (Rule 11).
- With a token credential, `generate_blob_sas` needs `user_delegation_key=` (Rule 8).
- fsspec-based libraries (pandas, Dask, PyTorch Lightning) need `abfs://{container}/{path}` with `adlfs`, not the `https://` URL, which fsspec reads anonymously ([addressing](../rules/addressing-and-targets.md)).
- `last_modified` is a timezone-aware `datetime`.

### Enum comparisons

Azure SDK enums such as `BlobImmutabilityPolicyMode` subclass `str`, but the service can return lowercase values (`"unlocked"`), and `str()` on a member may return its qualified name. Never compare enum values with `==`; take the member's `.value` when it has one, lowercase it, and compare it with a lowercase literal:

```python
mode = getattr(policy.policy_mode, "value", policy.policy_mode)
mode_matches = str(mode).lower() == "unlocked"
```

## Tests

- moto (`mock_aws`, `mock_s3`) → Azurite with `UseDevelopmentStorage=true`, or a fake of the storage abstraction. Azurite has no hierarchical namespace. Assertion rules: [tests](../rules/tests.md).
