# TestTargetS3APIs

Validates S3 object and multipart APIs against a target S3-compatible endpoint.

## Build

```
cd java
mvn clean package
```

## MinIO
1. Start MinIO
```
minio server <data-folder>
```

## Run
```
cd java\TestTargetS3APIs
runtesttargets3apis.bat
```
