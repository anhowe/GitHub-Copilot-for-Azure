# DeleteBucketsWithPrefix

Deletes all S3 buckets matching a given prefix, including WORM-protected objects.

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
cd java\DeleteBucketsWithPrefix
runDeleteBucketsWithPrefix.bat
```
