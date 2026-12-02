# ListS3ObjectsByAge

Lists S3 objects newer than a specified number of days.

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
cd java\ListS3ObjectsByAge
runlists3blobsbyage.bat
```
