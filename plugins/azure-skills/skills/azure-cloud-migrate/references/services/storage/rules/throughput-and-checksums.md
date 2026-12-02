# Throughput and Checksums — S3 to Blob Storage

Rule 25, Guiding Principle 5 (checksums), and the serial staging pitfall. [Global rules](../global-rules.md) apply. SDK details: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md).

## Rule 25 — Convert SDK-managed concurrency explicitly

S3 transfer managers and the AWS Common Runtime (CRT) split uploads into parts and downloads into ranges and run them concurrently; boto3 and `TransferUtility` default to 10 requests. Put Block, Put Block List, and ranged Get Blob are single requests with no internal parallelism, so a one-for-one port runs serially.

**Triggers:** `TransferUtility` (.NET); `S3TransferManager`, `TransferManager`, `S3AsyncClient.crtBuilder()` (Java); `upload_file`, `download_file`, `upload_fileobj`, `download_fileobj`, `TransferConfig`, `awscrt` (Python); hand-built concurrent `UploadPart` or ranged `GetObject`. Any trigger makes a serial port a P0 finding.

Pick a shape and record it in `plan.md` section 3: the S3 surface found, the shape, the concurrency, the block size, and why.

### Shape A — SDK transfer helpers with explicit concurrency

For a whole buffer, stream, or file:

| | Upload | Download |
|---|---|---|
| .NET | `UploadAsync(content, new BlobUploadOptions { TransferOptions = new StorageTransferOptions { MaximumConcurrency = 8, MaximumTransferSize = 8 * 1024 * 1024 } })` | `DownloadToAsync(path, new BlobDownloadToOptions { TransferOptions = ... })` |
| Java | `uploadFromFile` with `new ParallelTransferOptions().setMaxConcurrency(8).setBlockSizeLong(8L * 1024 * 1024)`, or `BlobParallelUploadOptions.setParallelTransferOptions` | `downloadToFileWithResponse(new BlobDownloadToFileOptions(path).setParallelTransferOptions(...), timeout, context)` |
| Python | `upload_blob(data, overwrite=True, max_concurrency=8)` | `download_blob(max_concurrency=8).readinto(stream)` |

- Python's `max_concurrency` defaults to 1: without it, every transfer is serial. .NET and Java defaults vary by version; set them anyway so the choice is visible.
- .NET parallelizes only async methods; `Upload` and `DownloadTo` ignore `MaximumConcurrency`.
- Overwrite flags follow Rule 16 ([writes and copies](writes-and-copies.md)).

### Shape B — staged blocks with bounded concurrency

For streaming sinks (log shippers, checkpoint writers, gateways), code that already orchestrated `UploadPart`, or a memory budget:

1. Build the block ID list in part order first ([writes and copies](writes-and-copies.md)).
2. Stage through a bounded pool: .NET `Parallel.ForEachAsync` with `MaxDegreeOfParallelism`, or a `SemaphoreSlim`; Java a fixed-size `ExecutorService`, or Reactor `flatMap(..., n)`; Python `ThreadPoolExecutor(max_workers=n)`. Surface every failure.
3. Commit the prebuilt list once.

```python
ids = [f"{part:06d}" for part in range(1, len(chunks) + 1)]  # the SDK Base64-encodes IDs
with ThreadPoolExecutor(max_workers=8) as pool:
    for f in [pool.submit(blob.stage_block, bid, c) for bid, c in zip(ids, chunks)]:
        f.result()
blob.commit_block_list(ids)
```

| Setting | Default when the source sets none | Why |
|---|---|---|
| Requests in flight | 8; 16 for one high-bandwidth client | Near S3's 10; more rarely helps one client |
| Block size | 8 MiB at concurrency 4 or more; 16–32 MiB when serial | Amortizes per-request latency; S3's 5 MiB minimum doesn't apply |
| Memory | In-flight count × block size, bounded | Unbounded fan-out exhausts memory and sockets and draws 503 `ServerBusy` |
| Checksums | On the upload worker | See Guiding Principle 5 |

- ⛔ No serial staging loop where the source used a transfer manager, the CRT, or concurrent parts.
- ⛔ No unbounded fan-out, such as `Task.WhenAll` over every part.
- ⛔ Never commit in completion order: `flatMap` results and lists filled by workers reorder blocks and corrupt the blob.
- Don't copy `TransferConfig` values without a benchmark. The post-checklist compares throughput with the S3 baseline ([validation](../validation.md)).

## Pitfall — a serial staging loop is a 2–4× regression

A loop that awaits each `StageBlock`, `stageBlock`, or `stage_block` writes a byte-identical blob, passes every test, and moves one block per round trip: 8 MiB blocks at a 30 ms round trip cap a stream near 270 MiB/s, against about 2 GiB/s at concurrency 8. Checksums computed on the same thread lower it further. In review, each staging call in a loop must sit inside a bounded concurrent construct or be replaced by Shape A; a bare `await`, `.block()`, or `.result()` per iteration is the bug.

## Guiding Principle 5 — Checksums differ

| | S3 | Blob Storage |
|---|---|---|
| Algorithms | SHA-1, SHA-256, CRC32, CRC32C, CRC64NVME | MD5, CRC64 (CRC-64/NVME) |
| Default | Recent AWS SDKs send a CRC with every upload and part | Off; opt in per client or call |
| Stored | With the object | `Content-MD5` (can be empty for staged blobs); CRC64 is checked per request, not stored |

- SHA-1, SHA-256, CRC32, and CRC32C have no Azure equivalent; CRC64NVME uses Azure's algorithm, but Azure doesn't store it. Flag code that sets or reads S3 checksums (`ChecksumAlgorithm`, `x-amz-checksum-*`) with a `MIGRATION NOTE:`; if the app needs the value, compute it client-side and store it as metadata.
- **Per-block CRC64 isn't automatic.** CRT-based callers, such as FUSE drivers and gateways, assume per-part checksums; when they're missing, failures surface only at the consumer, as `EIO` or a generic upload error. Opt in, and flag the change to the user:

| Language | Opt in |
|---|---|
| .NET | `StorageChecksumAlgorithm.StorageCrc64` in `BlobClientOptions.TransferValidation.Upload`, or per call in `TransferValidation` on `BlobUploadOptions` or `BlockBlobStageBlockOptions`; precomputed values go in `PrecalculatedChecksum` |
| Java | `setContentValidationAlgorithm(ContentValidationAlgorithm.CRC64)` on `BlockBlobStageBlockOptions` (`azure-storage-blob` 12.36.0 and later) |
| Python | `validate_content="crc64"` on `upload_blob` or `stage_block`, with `azure-storage-extensions` installed |

- **Off the critical path:** CRC over an 8–32 MiB block takes tens of milliseconds of CPU. Compute it on the worker that stages the block, never on the single chunker thread.
- **Hand-written CRC64:** use exactly CRC-64/NVME ([structured body format](https://learn.microsoft.com/rest/api/storageservices/structured-body-format)). CRC-64/XZ, ECMA-182, REDIS, and MS also yield valid-looking 8 bytes and fail only at the service.

| Parameter | Value |
|---|---|
| Polynomial | `0xAD93D23594C93659`; reflected `0x9A6C9329AC4BC9B5` |
| Init and XorOut | `0xFFFFFFFFFFFFFFFF` |
| RefIn and RefOut | true |
| Wire format | The 64-bit value as 8 little-endian bytes, Base64, in `x-ms-content-crc64` |

Test vectors: `123456789` → `0xae8b14860a799888`; `hello\n` → `0x6a43fb4bad5a5607` → bytes `07 56 5a ad 4b fb 43 6a` → `B1ZarUv7Q2o=`.

- **Failure signature:** 400 `Crc64Mismatch`, with the server-calculated value in the body. If your code passes the test vectors and mismatches continue, the bytes hashed differ from the bytes sent: check stream reuse (Rule 11) and block boundaries.
