# S3SyncDir

Uploads a local directory recursively to a new S3 bucket with object lock enabled.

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
cd java\S3SyncDir
runsyncdir.bat
```
