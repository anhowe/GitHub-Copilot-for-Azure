# SAS — S3 to Blob Storage

## Rule 8 — Replace presigned URLs with a user delegation SAS

An S3 presigned GET or PUT URL becomes a user delegation SAS: call Get User Delegation Key with the app's token credential ([credentials](credentials.md)), then sign the SAS with that key. SDK methods: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md). Gaps follow Rule 3 in [global rules](../global-rules.md).

- With a token credential, the shared-key SAS methods throw at run time (.NET `InvalidOperationException`, Java `IllegalStateException`, Python `ValueError`). Get a user delegation key first.
- ⛔ Never sign a SAS with an account key or connection string in production code.
- Use public SDK APIs only, never internal helpers such as Java `BlobSasImplUtil`, underscore-prefixed Python modules, or internal .NET namespaces.
- Set the protocol to HTTPS only.
- Set the start time to now minus 5 minutes for clock skew. SDKs omit it by default, and under a SAS expiration policy a SAS without a start time is out of policy: logged, or denied when the action is Block.
- Keep each SAS inside its key's window (key start ≤ SAS start, SAS expiry ≤ key expiry); a SAS fails once its key expires. Request a key per SAS with the same window, or cache the key, refresh it well before expiry, and clamp each SAS expiry to the key expiry minus a margin.

### Permissions

Grant only what the presigned operation needed:

| Presigned S3 operation | SAS permission |
|---|---|
| `GetObject`, `HeadObject` | Read (`r`) |
| `PutObject`, `UploadPart` | Write (`w`) |
| `DeleteObject` | Delete (`d`) |

The SAS grants the intersection of its permissions and the signer's RBAC data permissions, checked at use, not at signing. A `w` SAS signed by an identity holding only Storage Blob Data Reader fails on use with `AuthorizationPermissionMismatch`. Match the role to the SAS and record both in the `MIGRATION NOTE:`.

### Lifetime — never copy `ExpiresIn` literally

An S3 URL lives min(`ExpiresIn`, remaining credential session, 7 days). A user delegation SAS outlives the token that requested its key, so a literal port can extend the lifetime: a security and behavior regression. Classify the credential that reaches each presign call:

| Credential | Signals | Session bound |
|---|---|---|
| IAM user access keys | Access keys without a session token, in code, environment, or `~/.aws/credentials` | None |
| AssumeRole | `assume_role`, `AssumeRoleCredentialsProvider`, `STSAssumeRoleSessionCredentialsProvider`, `role_arn` with `source_profile` | Role session: 1 hour by default, up to 12 with `DurationSeconds` |
| Web identity, OIDC, IRSA | `assume_role_with_web_identity`, `WebIdentityTokenFileCredentialsProvider`, `AWS_WEB_IDENTITY_TOKEN_FILE`, `eks.amazonaws.com/role-arn` | Web identity session, 1 hour by default |
| EC2 instance profile | `InstanceProfileCredentialsProvider`, IMDS (`169.254.169.254`), no explicit credential on EC2 | 6 hours unless documented otherwise |
| ECS task role, EKS pod identity | `ContainerCredentialsProvider`, `AWS_CONTAINER_CREDENTIALS_RELATIVE_URI` or `_FULL_URI` | Remaining task credential lifetime, about 1–6 hours |
| `GetSessionToken` | `get_session_token`, `GetSessionTokenRequest` | `DurationSeconds`: 12 hours by default, 36 at most |
| Refresh wrapper | `RefreshableCredentials`, `DeferredRefreshableCredentials` | The inner credential's bound |
| Unknown | — | Stop and ask, or return 501 |

Set the SAS expiry to min(`ExpiresIn`, session bound, 7 days). The session bound is the maximum; URLs signed late in a session lived less, so say so in the note. Seven days from the start time is a hard cap for both the SAS and its key: validate at the method boundary and reject longer requests explicitly.

⛔ Rule 3 violations:

- Converting `ExpiresIn` to the SAS expiry without classifying the credential
- Keeping `ExpiresIn` in the signature but ignoring it, or hard-coding a "safe" expiry instead of deriving the clamp from the credential class
- Emitting SAS code for an unknown credential class

Record the clamp at the call site:

```python
# MIGRATION NOTE: [Rule 8] generate_presigned_url(ExpiresIn=604800) under sts:AssumeRole (1-hour session) lived min(604800 s, 3600 s, 7 d) = 3600 s → user delegation SAS expires at now + 3600 s. Grant the identity generateUserDelegationKey at account scope, for example Storage Blob Delegator.
start, expiry = now - timedelta(minutes=5), now + timedelta(hours=1)
udk = service_client.get_user_delegation_key(start, expiry)
sas = generate_blob_sas(account, container, blob, user_delegation_key=udk,
    permission=BlobSasPermissions(read=True), start=start, expiry=expiry, protocol="https")
```

### Preconditions

Both pass local tests and fail in production; add them to the `plan.md` Resources table and the `post-checklist.md` manual checks:

1. **Key permission.** The signing identity needs `Microsoft.Storage/storageAccounts/blobServices/generateUserDelegationKey/action` at storage account, resource group, or subscription scope; container scope isn't enough. Storage Blob Delegator, Storage Blob Data Reader, Storage Blob Data Contributor, and Storage Blob Data Owner include it ([roles with this action](https://learn.microsoft.com/rest/api/storageservices/create-user-delegation-sas#assign-permissions-with-rbac)). Without it, Get User Delegation Key fails with 403 `AuthorizationPermissionMismatch`.
2. **Data permission.** The identity also needs a data role covering the SAS permissions. Storage Blob Delegator, Contributor, and Storage Account Contributor grant no data access on their own.

If the source bucket policy denies on `s3:signatureAge`, record the bound, propose a matching [SAS expiration policy](https://learn.microsoft.com/azure/storage/common/sas-expiration-policy), and keep expiry minus start within it. An existing account policy can also cap a SAS below 7 days.

### Revocation

An S3 URL dies when its signing credential is revoked. Azure caches user delegation keys and role assignments, so revocation takes effect after a delay. If the source relied on revoking credentials as a kill switch, record the gap, keep lifetimes short, and add [Revoke User Delegation Keys](https://learn.microsoft.com/rest/api/storagerp/storageaccounts/revokeuserdelegationkeys), the fastest Azure action, to the `plan.md` recommendations.

### Presigned POST

No equivalent: Blob Storage has no HTML form upload, and a SAS can't carry POST policy conditions such as `content-length-range` or a key prefix. Ask the user (Rule 3), and record the choice in the `plan.md` gaps:

1. A user delegation SAS with Write (`w`) on one blob name; the client uploads with HTTP PUT (Put Blob, header `x-ms-blob-type: BlockBlob`), and browsers need CORS rules on the account. Enforce the policy conditions in the app, for example by validating the blob after upload.
2. Proxy the upload through the app.
3. Throw, or return 501.

### Copy sources

When the destination identity can't read a copy source, a SAS it signs can't help: a user delegation SAS never exceeds its signer's permissions. Grant it read access on the source, or use a source SAS from an identity that can read it; record the prerequisite in `plan.md`.

### Tests (Rule 15)

- Assert the clamped lifetime as a duration, not the literal `ExpiresIn` and not just a non-null URL.
- Pair permission assertions with a request that uses the SAS and succeeds.
- A test expecting the URL to fail right after credential rotation tests S3 semantics: poll within a bound, or trigger Revoke User Delegation Keys.

### Audit

| Finding | Severity |
|---|---|
| SAS on a token-credential path without a user delegation key | P0 |
| Internal SDK helper builds the SAS | P0 |
| Expiry copies `ExpiresIn` without a credential-class clamp | P0 |
| Expiry minus start exceeds 7 days | P0 |
| Protocol isn't HTTPS only | P1 |
| SAS site lacks its `MIGRATION NOTE:` (credential class, clamp, role) | P1 |
