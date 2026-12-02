# Addressing and Storage Targets

[Global rules](../global-rules.md) apply.

## Storage target (questionnaire question 3)

Pre-fill from code signals. Record the answer, its evidence (file:line), and hierarchical namespace (HNS) on or off per account in `plan.md`; HNS can't be turned off later.

| Signals | Target |
|---|---|
| SDK object access only (default) | Blob Storage, flat namespace |
| Spark, Hadoop, Databricks (`pyspark`, `s3a://`, `fs.s3a.*`); Parquet, Delta, Iceberg; prefix renames via copy-then-delete | Blob Storage with HNS; `MIGRATION NOTE:` naming the signal |
| Mount (`mountpoint-s3`, `s3fs-fuse`, `goofys`) with file locks, atomic renames, links, `chmod`, `O_DIRECT`, or `mmap` | Azure Files: out of scope; stop and explain |
| Mount without those signals | BlobFuse2, or NFS 3.0 (needs HNS). No code change; list the mount in `plan.md` Resources |

⛔ Never put analytics on a flat namespace, enable HNS without a signal, or rewrite mount paths such as `/mnt/s3/...` to URLs.

## Rule 24 — Detect the regime, then translate addresses

| Regime | Azure address |
|---|---|
| SDK call; `s3://bucket/key` in config, env vars, arguments, docs; path-style (`s3.{region}.amazonaws.com/{bucket}`) or virtual-hosted (`{bucket}.s3.{region}.amazonaws.com`) URLs | `https://{account}.blob.core.windows.net/{container}/{blob}`: the container is always in the path |
| Endpoint override (`ServiceURL`, `endpoint_url`, `endpointOverride`, `withEndpointConfiguration`), such as MinIO's `http://localhost:9000` | Account URL setting (Rule 5) |
| fsspec: `s3fs`, pandas, Dask | `abfs://{container}/{blob}` (pitfall below) |
| Hadoop or Spark: `s3a://bucket/path` | `abfss://{container}@{account}.dfs.core.windows.net/{path}` on HNS, through the [ABFS driver](https://learn.microsoft.com/azure/storage/blobs/data-lake-storage-abfs-driver) |

- **Region → account URL.** Blob clients take no region: remove `region`, `RegionEndpoint`, `Region.US_EAST_1`, and `region_name` arguments and update callers. Region-based bucket choice becomes one client per account ([containers and accounts](containers-and-accounts.md), Rule 27).
- **Parsers keep their return shape** (`bucket, key = parse(uri)` still unpacks). Parse Azure URLs with `BlobUriBuilder`, `BlobUrlParts.parse`, or `BlobClient.from_blob_url`, not by splitting the host: Azurite puts the account in the path. Percent-encode `?` and `#` in blob names, or URL parsers truncate them.
- ⛔ Blob SDKs take only `https://` blob-endpoint URLs (`http://` for Azurite), never `dfs` ones, even on HNS. Never pass them `abfs(s)://`, `wasb(s)://`, or `azure://`; never emit deprecated `wasb(s)://`, turn `s3a://` into `https://`, or route Spark through the Blob SDK.
- **Dual mode:** the S3 path keeps its addressing (`s3://`, endpoint override, path style, region); only the Azure implementation uses Azure addresses and settings.

## Rule 5 — Update settings

| S3 setting | Complete conversion |
|---|---|
| Endpoint override, such as `ServiceURL` | One full account URL setting, such as `AccountUrl`: `https://{account}.blob.core.windows.net` |
| Bucket names (`BaseBucketName`, `S3_BUCKET`) | Container settings, such as `BaseContainerName`, holding the containers in `plan.md` Resources; check [container naming](containers-and-accounts.md) (Rule 18) |
| `AWS_REGION`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, profiles, and their startup checks | Remove; the account URL carries the region. Use an Entra ID credential ([credentials](credentials.md), Rule 2) |
| `ForcePathStyle`, `forcePathStyle(true)`, `withPathStyleAccessEnabled`, `addressing_style` | Remove: the container is always in the path |

- S3 clients fall back to the AWS endpoint; Blob clients have no default. Make the account URL required and fail fast, naming the setting. An account name alone can't express sovereign clouds or Azurite.
- Never point a Blob client at the MinIO URL. Local runs, including a source default that targeted a local S3 emulator, use [Azurite](https://learn.microsoft.com/azure/storage/common/storage-use-azurite) (`http://127.0.0.1:10000/devstoreaccount1`) through `UseDevelopmentStorage=true` in local settings only: over HTTP it takes Shared Key, not token credentials ([credentials](credentials.md)).
- **Dual mode:** keep the S3 settings and AWS variables for the S3 path; add a separate Azure section (account URL, container names) and `STORAGE_BACKEND=s3|azure`, defaulting to `s3`.

## Rule 4 — Rename identifiers (complete conversion only)

⛔ Never rename in dual mode: S3 identifiers are live code, and new Azure code uses Azure names (`container`, `blob`).

Rename S3 terms in all names (files, projects, namespaces, classes, functions, variables), config keys, literals, comments, and messages: `S3*` and `s3_*` → `AzureBlob*` and `azure_blob_*`, `bucket` → `container`, object `key` → `blob`, `region` → account URL, and `"s3"` → `"azure"`.

- **Often missed:** embedded names (`save_to_s3`, `LoadS3Settings`), `.key` on renamed objects (fails only at run time), `"s3"` in conditions (branches go silently dead), and `# e.g., us-east-1` comments.
- Update what each rename touches — imports, `.sln`, `.csproj`, `pom.xml`, Java package folders, main classes, run scripts — then build.

**Verification search** (from the assessed root, so other apps stay out of scope; bash or PowerShell):

```text
git --no-pager grep -nIiE --untracked 's3|bucket|region|amazon|aws|boto|(us|eu|ap|ca|sa)-[a-z]+-[0-9]' -- . ':(exclude)<workspace-root-basename>-azure'
```

Each hit is a defect unless it's in a `MIGRATION NOTE:`, a C# `#region`, or an unrelated word. In dual mode, hits belong only on the S3 path, reachable only when the backend setting selects `s3`.

## Pitfall — HNS directory markers and prefix self-match

On HNS, directories are real: listings return each as a zero-length blob named without the trailing slash, with metadata `hdi_isfolder=true`, in depth-first rather than lexicographic order, and writes create missing parents. Hadoop tools can leave markers on a flat namespace too.

- **Lost trailing slash:** `strip("/")` on a directory prefix lists the marker as an object. Strip only the leading `/`, then append `/`.
- **Self-match:** on HNS, `prefix=foo/` also returns `foo`, so a file-or-directory probe (HEAD plus a one-result listing) calls every file a directory.
- **HEAD on a marker** returns 200 with zero length, not 404; `rm -rf foo/*` leaves it, and the next `mkdir foo` fails.
- **Fix in the storage layer:** list with metadata (`BlobTraits.Metadata`, `BlobListDetails.setRetrieveMetadata(true)`, `include=["metadata"]`), drop entries named like the prefix without its slash or marked `hdi_isfolder=true`, and treat HEAD on a marker as not found. Apply always: the URL doesn't reveal HNS.
- Listing counts in tests gain one per directory. Azurite lacks HNS: verify on a non-production HNS account.

## Pitfall — fsspec needs `abfs://`, not `https://`

Libraries that route URLs through fsspec (pandas, Dask, PyTorch Lightning, Hugging Face `datasets`) send `https://` blob URLs to fsspec's anonymous HTTP backend: 409 `PublicAccessNotPermitted`, which looks like an RBAC problem, or anonymous reads where public access is on.

- Use `abfs://{container}/{blob}` and add `adlfs`. Pass `storage_options={"account_name": ..., "credential": ...}` with the deployment's `azure.identity.aio` credential. For URL-only APIs, such as Lightning's `ModelCheckpoint(dirpath=...)`, set `AZURE_STORAGE_ACCOUNT_NAME`; adlfs then uses `DefaultAzureCredential`, so set `AZURE_TOKEN_CREDENTIALS=prod` in deployed settings to limit it to deployed-service credentials ([credential chains](https://learn.microsoft.com/azure/developer/python/sdk/authentication/credential-chains#defaultazurecredential-overview)), and record both settings in `plan.md`.
- Replace `s3fs.S3FileSystem` with `adlfs.AzureBlobFileSystem`.
- Test a byte-for-byte round trip (Rule 15).
- ⛔ Never enable anonymous access to fix the 409.
