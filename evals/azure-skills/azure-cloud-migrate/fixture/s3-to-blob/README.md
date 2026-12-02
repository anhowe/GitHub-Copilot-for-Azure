# S3 sample apps for the S3 to Azure Blob Storage evals

These .NET, Java, and Python apps call Amazon S3 through the AWS SDKs. The `azure-cloud-migrate` S3 to Blob Storage evals copy one app into a workspace and grade its conversion.

| Folder | SDK and runtime | Build |
|---|---|---|
| `dotnet/` | `AWSSDK.S3` 4.x on .NET 10 | `dotnet build` in each app folder |
| `java/` | AWS SDK for Java 2.x (`software.amazon.awssdk:s3`) on Java 17 | `mvn -q package` in `java/` |
| `python/` | `boto3` on Python 3.14 | `pip install -r requirements.txt` in `python/` |

Each language has the same four apps:

| App | What it does |
|---|---|
| DeleteBucketsWithPrefix | Deletes buckets whose names start with a prefix, including objects under Object Lock |
| ListS3ObjectsByAge | Lists objects modified within a number of days |
| S3SyncDir | Uploads a local directory to a new bucket with Object Lock enabled |
| TestTargetS3APIs | Validates 17 object and 7 multipart S3 APIs against an endpoint |

The apps read `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` from the environment and the endpoint from `appsettings.json`, which defaults to a local MinIO server at `http://localhost:9000`.

Copied from the Azure Storage sample apps at commit `df8a732dc4865a13421c3e1bdf9f23316856b43c`, with local credentials and paths removed and generated `dependency-reduced-pom.xml` files left out. Update the copy deliberately and record the new commit here.
