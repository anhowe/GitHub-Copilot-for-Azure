# Access Control — S3 to Blob Storage

Bucket policy and ACL call sites fail loudly unless the user picks another Rule 14 option. The access design moves into `plan.md`: resources for `azure-prepare`, redesign items for owner teams. [Global rules](../global-rules.md) apply.

## Guiding Principle 3 — Use Azure RBAC, not S3 ACLs

New S3 buckets disable ACLs by default. Never emulate ACLs in code or metadata: grants become Azure RBAC role assignments; anonymous read becomes a container setting (Rule 19).

## Rule 14 — Bucket policy and object ACL APIs have no data-plane equivalent

`PutBucketPolicy`, `GetBucketPolicy`, `DeleteBucketPolicy`, `PutBucketAcl`, `GetBucketAcl`, `PutObjectAcl`, and `GetObjectAcl` grant or deny actions to principals under conditions, which the Blob SDKs can't express.

⛔ Never substitute:

- A stored access policy (`BlobSignedIdentifier`, `set_container_access_policy`, `setAccessPolicy`): a SAS template with no principals, actions, conditions, or deny
- SAS, which replaces presigned URLs ([SAS](sas.md)), not policies
- Anything that leaves the `policy` or `acl` parameter unused (Rule 3)

Ask the user to choose per call site; record it in `plan.md` decisions:

| Choice | Use when | Code |
|---|---|---|
| Not supported (default) | Access is designed outside the app | Throw or return 501 with a `MIGRATION NOTE:`; decompose the policy per Rule 28 |
| Remove | The user confirms access is managed elsewhere (infrastructure as code, portal) | Delete the call and its parameter; the `MIGRATION NOTE:` names who manages access |
| Management plane | The app changes access at runtime, and Rule 28 allows translation | `Azure.ResourceManager.Authorization`, `azure-mgmt-authorization`, or `azure-resourcemanager-authorization`; needs subscription ID and resource group settings and permission to write role assignments |
| SAS | The "policy" was really time-limited delegated access | Rule 8 |

In dual mode, only the Azure implementation changes; the S3 path keeps its calls.

```text
// MIGRATION NOTE: [Rule 14] PutBucketPolicy applied a caller-supplied policy → no data-plane equivalent; throws NotSupportedException. Apply the role assignments and redesign items in plan.md.
```

## Rule 19 — Canned ACLs map only partly to anonymous access

Azure allows anonymous **read** per container: never per blob, never for writes.

| S3 canned ACL | Azure | Do |
|---|---|---|
| `private` | No anonymous access (default) | Omit the argument |
| `public-read` | `blob` level: read without listing; `container` level: read and list | Use `container` only if the source allowed listing (a bucket ACL) |
| `public-read-write` | None: no anonymous write | Throw or return 501 |
| `authenticated-read` | None: "any AWS account" has no analog | Grant Storage Blob Data Reader to named principals (Rule 14) |
| `bucket-owner-read`, `bucket-owner-full-control` | Not needed: the account owns every blob | Drop with a `MIGRATION NOTE:` |
| `aws-exec-read`, `log-delivery-write` | None: AWS-internal grants | Drop with a `MIGRATION NOTE:` |

SDK values: .NET `PublicAccessType.None`, `Blob`, `BlobContainer`; Java `PublicAccessType.BLOB`, `CONTAINER`, or `null` for none; Python `PublicAccess.OFF`, `BLOB`, `CONTAINER`.

- **Per-object ACLs** (`PutObjectAcl` with `public-read`): move those blobs into a `blob`-level container, or issue SAS URLs per access (Rule 8). ⛔ Never emit a per-blob no-op.
- **Account setting:** when `AllowBlobPublicAccess` is false, any level other than none fails with `PublicAccessNotPermitted` ([anonymous read access](https://learn.microsoft.com/azure/storage/blobs/anonymous-read-access-configure)). Raise it as a prerequisite and record the setting in `plan.md` resources. ⛔ Never enable it just to make code pass.
- **Block Public Access** calls (`*PublicAccessBlock`) map to `AllowBlobPublicAccess`, a control-plane setting: handle them like Rule 14.

## Rule 28 — IAM policy and condition-key redesign boundary

A policy `Statement` bundles principal, action, resource, conditions, and effect. Azure splits them across RBAC, ABAC conditions, account and network settings, and Microsoft Entra ID. Per `Statement`:

1. `Effect: Deny` → redesign item. Role assignments only grant; record the lost explicit deny.
2. No `Condition` → translate: a role assignment in `plan.md` resources. `Principal: "*"` read grants are anonymous access instead (Rule 19).
3. All conditions map to one Storage primitive → translate: role assignment plus that setting in resources.
4. Otherwise → one redesign item per condition key.
5. Keys with no equivalent → residual gap in redesign items, with key, reason, and mitigation; never auto-translated.

| S3 actions | Role |
|---|---|
| Only `s3:GetObject*`, `s3:ListBucket*` | Storage Blob Data Reader |
| Also `s3:PutObject*`, `s3:DeleteObject*` | Storage Blob Data Contributor |
| `s3:*` | Storage Blob Data Owner: escalate, rarely justified |
| `s3:PutBucketPolicy`, `s3:PutBucketAcl` | No data role: role assignments are management-plane (Role Based Access Control Administrator, scoped). A redesign item, never the app's role |

Scope a bucket grant to its container; a key prefix adds an ABAC condition and a `MIGRATION NOTE:`.

| Condition keys | Azure primitive | Owner team |
|---|---|---|
| `aws:PrincipalArn`, `aws:userid` | Role assignment principal (Entra object ID) | Storage |
| `aws:PrincipalTag/*` | ABAC on the principal's custom security attributes | Storage, Entra |
| `aws:PrincipalAccount`, `aws:PrincipalOrgID` | Entra tenant boundary | Entra |
| `aws:SourceIp` | Account firewall IP rules, per account (Rule 27) | Storage, Network |
| `aws:SourceVpc` | Virtual network rules per account, or an ABAC subnet condition per container | Network |
| `aws:SourceVpce` | Private endpoint; ABAC private endpoint condition | Network |
| `aws:SecureTransport`, `s3:TlsVersion` | Account `supportsHttpsTrafficOnly`, `minimumTlsVersion` | Storage |
| `s3:x-amz-server-side-encryption`, `-aws-kms-key-id` | Always encrypted; customer-managed key per account, or encryption scope per container | Storage, Key Vault owner |
| `aws:MultiFactorAuth*` | Entra Conditional Access | Entra |
| `s3:ExistingObjectTag/*`, `s3:RequestObjectTag/*` | ABAC on blob index tags (flat namespace only); the app sets the tags | Storage, app |
| `s3:prefix` | ABAC blob prefix (listing) or blob path | Storage |
| `s3:signatureAge` | SAS expiration policy (Rule 8) | Storage |
| `s3:object-lock-*` | Container immutability (Rule 6) | Storage, compliance |
| `aws:CurrentTime`, `s3:VersionId` | ABAC `UtcNow` or version ID; check operators first | Storage |
| `aws:TokenIssueTime`, `s3:max-keys`, `s3:delimiter`, `s3:x-amz-content-sha256`, required SSE-C | None: residual gap | — |

⛔ Never:

- Translate a `Deny` or conditioned `Statement` into a bare role assignment: it over-grants
- Replace a condition with app code or an unrelated mechanism, such as checking `aws:SourceIp` in code, copying object tags into metadata, or requiring SAS for MFA

Route items to the owner teams above, not all to Storage. An open redesign item keeps confidence low until its owner confirms it's applied. See [ABAC attributes](https://learn.microsoft.com/azure/storage/blobs/storage-auth-abac-attributes).

## Plan entries

Questionnaire question 5, "Are bucket policies and S3 event notifications in scope?", is pre-filled from policy and ACL calls, policy JSON in code or infrastructure as code, canned ACLs, and Block Public Access settings.

- **In scope:** add role assignments (principal · role · scope) and account settings to resources, and each untranslated condition to redesign items (IAM condition · Azure primitive · owner team).
- **Out of scope:** still convert call sites per Rule 14, and list the access-design owner under open questions.
- **Audit:** each ⛔ violation is a P0 finding. The RBAC and public access [cutover probes](cutover-probes.md) check the deployed result.
