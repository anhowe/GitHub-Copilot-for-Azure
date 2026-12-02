# This folder contains sample Java Apps

## Pre-reqs

* Java 17+ - openjdk-17-jdk - https://learn.microsoft.com/en-us/java/openjdk/download#openjdk-17
* Apache Maven 3.6+

## Build

From this directory, build all applications:
```
mvn clean package
```

This produces an executable uber-jar for each application under its `target/` directory.

## Applications

### DeleteBucketsWithPrefix
Deletes all S3 buckets matching a given prefix, including WORM-protected objects.
```
cd DeleteBucketsWithPrefix
runDeleteBucketsWithPrefix.bat
```

### ListS3ObjectsByAge
Lists S3 objects newer than a specified number of days.
```
cd ListS3ObjectsByAge
runlists3blobsbyage.bat
```

### S3SyncDir
Uploads a local directory to a new S3 bucket.
```
cd S3SyncDir
runsyncdir.bat
```

### TestTargetS3APIs
Validates S3 object and multipart APIs against a target endpoint.
```
cd TestTargetS3APIs
runtesttargets3apis.bat
```

## MinIO
1. Start MinIO
```
minio server <data-folder>
```
