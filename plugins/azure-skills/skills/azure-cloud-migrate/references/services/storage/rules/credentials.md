# Credentials — S3 to Blob Storage

Rule 2 replaces AWS credential resolution with a Microsoft Entra token credential chosen from where the app runs. [Global rules](../global-rules.md) apply. Code for each SDK: [.NET](../languages/dotnet.md) · [Java](../languages/java.md) · [Python](../languages/python.md).

## Rule 2 — Choose the credential from the hosting environment

| Where the app runs | Identity | Production credential |
|---|---|---|
| App Service, Azure Functions, Container Apps, virtual machines | Managed identity, system- or user-assigned | `ManagedIdentityCredential`, with the client ID for a user-assigned identity |
| AKS | Microsoft Entra Workload ID | `WorkloadIdentityCredential` |
| Outside Azure: another cloud, on-premises, CI | Service principal; prefer a federated credential to a secret | `WorkloadIdentityCredential` with a federated token file, otherwise `EnvironmentCredential` |
| Developer machine | The developer's Entra account | A developer-tool credential, such as `AzureCliCredential` or `AzureDeveloperCliCredential` |

- Select the credential at runtime from the app's environment setting: `IHostEnvironment` (.NET), a Spring profile or environment variable (Java), or an environment variable (Python). Use the developer credential only when the setting says development; treat an unset value as production.
- Build the credential in one place, next to client construction, and reuse it for control-plane clients. Record the credential, identity, and roles in `plan.md`, not in code comments.
- **Complete conversion:** delete the AWS credential code — access-key checks (`AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`), profiles, and STS wrappers — and validate the Azure settings instead. **Dual mode:** leave the S3 credential path untouched; only the Azure implementation gets a token credential.

Add a `MIGRATION NOTE:` only for behavior one app identity can't preserve:

- Credentials supplied by callers, such as access keys passed as parameters or per-customer keys: a token credential can't take them, so remove the parameters or throw (Rule 3).
- Identity switching at runtime, such as STS `AssumeRole`, role chaining, or cross-account roles per call: for a fixed set of roles, use one user-assigned identity and client per role; otherwise note the gap.

```text
// MIGRATION NOTE: [Rule 2] S3 calls assumed a caller-chosen IAM role per request → every request uses the app's managed identity. Confirm its role assignments cover all callers, or split clients per identity.
```

⛔ Never:

- A bare `DefaultAzureCredential` in a production path, even as a hedge when the hosting environment is unknown. It tries credentials in sequence, which slows authentication, obscures failures, and lets host environment variables change the identity ([usage guidance](https://learn.microsoft.com/dotnet/azure/sdk/authentication/credential-chains#usage-guidance-for-defaultazurecredential)). It's acceptable only inside the explicit development branch; the audit reports it in production paths as P0.
- A managed identity credential without the client ID on a host with a user-assigned identity: it asks for the system-assigned identity and fails or uses the wrong one. Read the client ID from a setting such as `AZURE_CLIENT_ID`.
- Account keys, connection strings, or SAS tokens in production code or settings (`StorageSharedKeyCredential`, `AccountKey=`, `AZURE_STORAGE_CONNECTION_STRING`). Azurite's `UseDevelopmentStorage=true` belongs in local and test settings only.

## Question 2 — "Where will the app run, and as which identity?"

Pre-fill the answer from evidence. In `plan.md`, record its source as `inferred: <path:line>` or `confirmed`.

| Evidence | Suggests |
|---|---|
| Bicep, ARM, Terraform, or `azure.yaml` deploying App Service, Functions, Container Apps, or VMs; `userAssignedIdentities` blocks | Managed identity: record which kind and the client ID setting |
| Pod label `azure.workload.identity/use: "true"`, service account annotation `azure.workload.identity/client-id`, or `AZURE_FEDERATED_TOKEN_FILE` | Workload identity |
| Settings with `AZURE_CLIENT_ID`, `AZURE_TENANT_ID`, and `AZURE_CLIENT_SECRET` or a federated token file | Service principal |
| Only `launchSettings.json`, `.vscode/launch.json`, devcontainer, or `azd` environment files | Local development; production still unknown |
| AWS hint: EKS IRSA (`eks.amazonaws.com/role-arn`) | Workload identity; weak evidence, so confirm |
| AWS hint: ECS task role, EC2 instance profile, or Lambda execution role | Managed identity; weak evidence, so confirm |
| Nothing, such as static keys read from environment variables | Ask question 2 |

When the environment stays unknown — no answer, or an unattended run without evidence — don't fall back to `DefaultAzureCredential`. Use `WorkloadIdentityCredential` when `AZURE_FEDERATED_TOKEN_FILE` is set, otherwise `ManagedIdentityCredential` with the client ID from configuration (system-assigned when unset), and record the answer as an assumption under open questions.

## Roles

Assign data-plane roles to the app's identity at container scope when it uses one container, otherwise at account scope:

| The app | Role |
|---|---|
| Reads and lists blobs | Storage Blob Data Reader |
| Also writes, deletes, leases, or sets legal holds; creates or deletes containers (account scope) | Storage Blob Data Contributor |
| Uses blob index tags (Set Blob Tags, Get Blob Tags, Find Blobs by Tags) or blob immutability policies | Storage Blob Data Owner; Contributor lacks these permissions |
| Issues a user delegation SAS (Get User Delegation Key) | Storage Blob Delegator, or any Storage Blob Data role, at account scope or above — never container scope only |

- Control-plane calls, such as Rule 6 immutable containers or Rule 13 lifecycle policies, need a management role such as Storage Account Contributor. That role can read account keys, so prefer moving this work into the infrastructure that `azure-prepare` builds. Role-assignment writes (Rule 14): [access control](access-control.md).
- A valid token without the role fails with 403 `AuthorizationPermissionMismatch`. Role changes can take up to 10 minutes to apply ([assign roles](https://learn.microsoft.com/azure/storage/blobs/assign-azure-role-data-access)).
- Developer accounts often hold broader roles, so a missing production role surfaces only after deployment. Test with the production role set.

## Record in `plan.md`

| Section | Content |
|---|---|
| 2. Answers | Question 2: hosting environment, identity kind, and client ID setting, with its source |
| 3. Decisions | Credentials row: the chosen credential per environment, the identity, its required roles, the setting that selects the credential, and the settings the code reads, such as `AZURE_CLIENT_ID` |
| 5. Resources | A row for a user-assigned identity; one role assignment row per required role, with scope and principal; `shared key access: off` on the storage account, since a user delegation SAS keeps working ([prevent Shared Key](https://learn.microsoft.com/azure/storage/common/shared-key-authorization-prevent)) |
| 7. Gaps | Rule 2 gaps only, such as caller-supplied keys or runtime role switching |
| 8. Open questions | An unconfirmed hosting environment or identity, with the assumption taken |

The post-checklist's manual checks confirm that the app uses the credential `plan.md` records ([validation](../validation.md)).
