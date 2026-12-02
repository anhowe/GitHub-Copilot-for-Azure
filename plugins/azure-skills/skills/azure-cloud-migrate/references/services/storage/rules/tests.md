# Tests — S3 to Blob Storage

Rule 15 governs tests converted in Phase 4 and audited in Phase 5. [Global rules](../global-rules.md) apply.

## Rule 15 — Preserve test assertion strength

Converted tests check the same behavior as the originals. A new response shape never justifies a weaker assertion, and a green suite proves nothing: a test weakened to `assertNotNull` passes too.

- **Keep equality.** Rebuild each S3-shaped fixture in the Azure shape and deep-compare against it. For example, `TEST_POLICY_TEXT`, an IAM document, becomes `TEST_AZURE_POLICY_JSON` with concrete principals, roles, scopes, and conditions. Renaming is fine; a stub (`""`, `null`, `{}`, one-line JSON) isn't.
- **Assert the stable subset.** When ETags, timestamps, or server IDs vary, parse the response and assert each deterministic field. Never fall back to `startsWith`, `contains`, or `in` on the serialized text.
- **Keep negative paths.** Assert the Azure exception type and keep the status-code or error-code assertion that followed; map codes with [errors and ranges](errors-and-ranges.md). Codes can change: an S3 create-only conflict (`If-None-Match: *`) is 412, and Blob returns 409 `BlobAlreadyExists`. Update expected values; never drop them.
- **Assert unsupported operations.** A not-supported path asserts the specific exception or HTTP 501, ideally with its message, never a null or empty result.
- **Follow the rename** in complete conversion (Rule 4). Message and log assertions move to the renamed text: `"Bucket should be specified"` → `"Container should be specified"`, `"NoSuchKey"` → `"BlobNotFound"`, `"Invalid S3 URI"` → `"Invalid blob URL"`, `<bucket=…, key=…>` → `<container=…, blob=…>`. Never delete one because its text changed.
- **Keep byte-range round trips.** They catch the Rule 21 off-by-one.
- **Flag untranslatable assertions.** When an assertion has no Azure analog, such as an S3-only header, keep the test, drop only that assertion, list the note as a gap in `plan.md`, and raise it with the user. Dropping more than 20% of a file's original assertions fails the file.

```text
// MIGRATION NOTE: [Rule 15] Test asserted the x-amz-request-charged header → Blob has no equivalent; assertion dropped. Confirm the coverage loss.
```

| Language | S3 exception | Azure exception | Code properties |
|---|---|---|---|
| .NET | `AmazonS3Exception` | `RequestFailedException` | `Status`, `ErrorCode` |
| Java | `S3Exception`, `NoSuchKeyException` (v2); `AmazonS3Exception` (v1) | `BlobStorageException` | `getStatusCode()`, `getErrorCode()` |
| Python | `botocore.exceptions.ClientError` | `ResourceNotFoundError`, `ResourceExistsError`, `HttpResponseError` | `status_code`, `error_code` |

## Detect weakened assertions

Strength, strongest first: equality, deep equality, collection equality, value predicate (contains, starts with, regex), shape predicate (has property), presence (not null, true), none.

Pair each test method on the branch with its version at the base commit (by name, or by position when Rule 4 renamed it). Assertions dropped under "Flag untranslatable assertions", with their note and `plan.md` gap, don't count against the method, within the 20% limit. The file fails when a method:

1. Has fewer assertions.
2. Has an assertion that ranks below the one at the same position in the base.
3. Replaces a fixture of 50 or more characters (JSON depth 3 or more) with one under that bar, such as `""`, `null`, or `{}`.
4. Loses an expected exception's specific type or the code assertion that followed it.

Use an AST walker where available (Roslyn, JavaParser, Python `ast`); otherwise scan the diff with regular expressions for the patterns below. Record which method ran.

| Language | Base pattern | Weakened: reject |
|---|---|---|
| .NET: xUnit, NUnit, MSTest, FluentAssertions | `Assert.Equal(expected, actual)`, `Assert.Equivalent`, `Should().BeEquivalentTo(expected)`, `Assert.Throws<AmazonS3Exception>` | `Assert.NotNull`, `Assert.True`, `Assert.StartsWith("{", …)`, `Assert.Contains("identifiers", …)`, `Should().NotBeNull()`, `Assert.Throws<Exception>`, `Assert.ThrowsAny<Exception>` |
| Java: JUnit 4/5, AssertJ | `assertEquals(expected, actual)`, `usingRecursiveComparison().isEqualTo(expected)`, `assertThrows(NoSuchKeyException.class, …)` | `assertNotNull`, `assertTrue(actual.startsWith("{"))`, `assertThat(actual).contains(…)`, `isNotNull()`, `assertThrows(Exception.class, …)`, `Throwable.class` |
| Python: pytest, unittest | `assert actual == EXPECTED`, `assertEqual`, `pytest.raises(ClientError)` | `assert actual is not None`, bare `assert actual`, `assertIsNotNone`, `actual.startswith("{")`, `"identifiers" in actual`, `pytest.raises(Exception)`, `assertRaises(Exception)` |

In Phase 4 the self-check fixes every failure. In Phase 5 each failure is a P0 finding. Confidence effects: [global rules](../global-rules.md).

## Local testing with Azurite

- Run integration tests against [Azurite](https://learn.microsoft.com/azure/storage/common/storage-use-azurite): Docker image `mcr.microsoft.com/azure-storage/azurite`, npm package `azurite`, or Visual Studio. Blob endpoint: `http://127.0.0.1:10000/devstoreaccount1`.
- Connect with `UseDevelopmentStorage=true` or the well-known `devstoreaccount1` key, from test configuration only. ⛔ Never let an emulator key or connection string reach production code ([credentials](credentials.md)).
- Know its limits. Azurite has no hierarchical namespace, so test that behavior on a non-production account. Its error messages can differ while status codes match, so assert codes, not service message text. It doesn't check token permissions, so RBAC is verified by [cutover probes](cutover-probes.md).
- In complete conversion, replace moto, other S3 emulators, and mocked S3 clients. Integration tests move to Azurite. Unit tests mock the app's storage abstraction or the Azure client; .NET clients have virtual members and protected constructors, and `BlobsModelFactory` builds response models ([mocking guide](https://learn.microsoft.com/dotnet/azure/sdk/unit-testing-mocking)). Change the test double, not the assertions.
- Keep at least one integration test on Azurite or a non-production account: mocks skip SAS signing, HTTP error paths, and the wire format.

## Dual mode

- Leave S3-path tests untouched. They must still pass, asserting S3 exceptions.
- Add Azure-path tests that set the backend setting to `azure` explicitly. Parameterize shared scenarios by backend with an explicit expected value or exception per backend.
- Keep the paths isolated: no shared fixtures, and no test that accepts whichever exception the active backend raised. Mixing them is a P1 finding.
- Rule 15 applies to Azure-path tests. Compare each with the S3-path test for the same scenario; record tests with no counterpart as new.
