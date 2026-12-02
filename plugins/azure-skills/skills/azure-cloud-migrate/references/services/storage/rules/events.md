# Events — S3 to Blob Storage

S3 event notifications become Event Grid subscriptions on the storage account's system topic. Convert the boundary — event types, filters, handler payloads, dead-lettering, and the webhook handshake — and record delivery semantics Event Grid can't match as redesign items. [Global rules](../global-rules.md) apply.

## Rule 29 — Event topology redesign boundary

Evidence: `PutBucketNotificationConfiguration` calls, notification configuration in infrastructure as code, and handlers that read S3 records (`Records[].s3`).

| Part | Conversion | Lands in |
|---|---|---|
| Each binding (bucket, events, filter, destination) | Subscription: event types, subject filters, endpoint, dead-letter container, retry policy | `plan.md` resources, for `azure-prepare` |
| Handlers | Parse the Event Grid schema; add the webhook handshake | Code and tests |
| Runtime `PutBucketNotificationConfiguration` or `GetBucketNotificationConfiguration` calls | No data-plane equivalent: throw or return 501 | Code, with a `MIGRATION NOTE:` |
| Semantics Event Grid lacks | Recorded, never approximated | `plan.md` redesign items, with owner team |

Prefer infrastructure as code through `azure-prepare` over the CLI or portal for subscriptions. In dual mode, keep the S3 handler and add an Event Grid handler behind the backend setting. An S3-triggered Lambda moves under [Lambda to Functions](../../functions/lambda-to-functions.md); this file still governs payloads and redesign items.

### Event types

| S3 event | Event Grid event type | Notes |
|---|---|---|
| `s3:ObjectCreated:*` | `Microsoft.Storage.BlobCreated` | Fires once the blob is committed; branch on `data.api` (`PutBlob`, `PutBlockList`, `CopyBlob`) where code branched on the `eventName` suffix |
| `s3:ObjectRemoved:*` | `Microsoft.Storage.BlobDeleted` | |
| `s3:ObjectRestore:Post` | `Microsoft.Storage.AsyncOperationInitiated` | Rehydration from archive started |
| `s3:ObjectRestore:Completed` | `Microsoft.Storage.BlobTierChanged` | Set Blob Tier rehydration finished; a copy-based restore (Rule 13) raises `BlobCreated` |
| `s3:LifecycleTransition`, `s3:LifecycleExpiration:*` | `Microsoft.Storage.LifecyclePolicyCompleted` | One summary per policy run, not per blob: a gap if handlers expect per-object events |
| `s3:ObjectRestore:Delete`, `s3:ObjectTagging:*`, `s3:ObjectAcl:Put`, `s3:Replication:*`, `s3:MultipartUpload:*`, and other types | None | Gap: `MIGRATION NOTE:` and a redesign item |

### Filters

- `prefix` → `subjectBeginsWith` `/blobServices/default/containers/<container>/blobs/<prefix>`: the subject is the full path, not the key.
- `suffix` → `subjectEndsWith`.
- S3 filter values are URL-encoded (a space is `+`): decode them.
- S3 keys are case-sensitive; subject filters aren't unless `isSubjectCaseSensitive` is true. Set it.
- SNS `FilterPolicy` → `advancedFilters`: at most 25 filters and 25 values per subscription, with case-insensitive strings. Anything beyond that, or on fields Event Grid doesn't emit, is a redesign item.

### Delivery semantics

| Axis | S3 side | Event Grid | Redesign target | Owner team |
|---|---|---|---|---|
| Retry | SNS delivery policy; Lambda or EventBridge retries | At most 30 attempts within 24 hours, fixed schedule | Record a gap where the source retried longer | Integration |
| Ordering, deduplication | SQS FIFO through EventBridge, content-based deduplication | At least once, unordered | Service Bus sessions and duplicate detection; order by `data.sequencer` | Architecture |
| Dead letters | SQS dead-letter queue read with `ReceiveMessage` | Blob container; off by default, so failed events drop | Rewrite the consumer to list and download blobs | Consumer |
| Caller identity | `userIdentity.principalId`, `requestParameters.sourceIPAddress` | Absent | Correlate storage logs by `data.requestId` | Consumer, security |
| Throughput | SNS and EventBridge quotas | [Event Grid quotas](https://learn.microsoft.com/azure/event-grid/quotas-limits) | Split across storage accounts (Rule 27) | Architecture |
| Cross-account | EventBridge cross-account or cross-region buses | No native equivalent | Logic Apps or a Functions bridge | Integration |

⛔ Never:

- Map a FIFO or deduplicated binding to a plain Event Grid subscription
- Wire a dead-letter container without flagging its `ReceiveMessage` consumer
- Port reads of absent payload fields; they fail at runtime

An open redesign item keeps confidence low until its owner confirms it's applied.

```text
# MIGRATION NOTE: [Rule 29] EventBridge fed an SQS FIFO queue (ordered, deduplicated) → Event Grid delivers at least once, unordered. Redesign item: Service Bus sessions, owner Architecture.
```

### Payload fields

| S3 record | Event Grid event |
|---|---|
| `eventName` | `eventType` plus `data.api` |
| `s3.bucket.name` | Container segment of `subject` |
| `s3.object.key` | Blob name after `/blobs/` in `subject` |
| `s3.object.size` | `data.contentLength` |
| `s3.object.eTag` | `data.eTag`: opaque, never an MD5 |
| `s3.object.sequencer` | `data.sequencer`: compare as strings, same blob only |
| `responseElements.x-amz-request-id` | `data.requestId` |

S3 URL-encodes keys (`red flower.jpg` arrives as `red+flower.jpg`), so handlers often decode them. Test names with spaces and `+` before keeping that decoding. EventBridge-format handlers read `detail.bucket.name` and `detail.object.key`; map them the same way.

## Webhook subscription validation

A subscription to a generic HTTPS endpoint (App Service, API Management, an HTTP-triggered function, a third-party URL) fails to provision until the endpoint proves ownership. Prefer handlers that skip the handshake: the Azure Functions Event Grid trigger, or Storage queue, Service Bus, and Event Hubs destinations. If the source fanned out to SQS, route Event Grid to a Storage queue or Service Bus instead of a webhook.

For a webhook, before parsing blob events:

1. Detect validation: header `aeg-event-type: SubscriptionValidation`, or `eventType` `Microsoft.EventGrid.SubscriptionValidationEvent`.
2. Within 30 seconds, return HTTP 200 (202 fails) with `{"validationResponse": "<data.validationCode>"}`, and skip the pipeline.
3. CloudEvents 1.0 schema: answer the HTTP `OPTIONS` request carrying `WebHook-Request-Origin` with `WebHook-Allowed-Origin` (that origin or `*`) and `WebHook-Allowed-Rate` headers.
4. Add a test that posts a synthetic validation event and asserts the echo.

The handshake is a new control-flow branch that blocks deployment even when no redesign item exists; it replaces any `s3:TestEvent` skip. Details: [endpoint validation](https://learn.microsoft.com/azure/event-grid/end-point-validation-event-grid-events-schema).

## Plan entries

Questionnaire question 5, "Are bucket policies and S3 event notifications in scope?", is pre-filled from the Rule 29 evidence.

- **Resources**, per binding: an Event Grid subscription row (event types · subject filters · endpoint · dead-letter container · retry policy), plus a role assignment for the system topic identity: Storage Queue Data Message Sender, Azure Service Bus Data Sender, Azure Event Hubs Data Sender, or Storage Blob Data Contributor on the dead-letter container.
- **Redesign items:** each unmatched axis, with its source, Azure primitive, and owner team.
- **Out of scope:** still convert handler code; list the bindings and their owner under open questions.
- **Audit:** each ⛔ violation, and a webhook subscription without a handshake test, is a P0 finding. The events [cutover probe](cutover-probes.md) compares subscriptions with the source bindings.
