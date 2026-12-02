# ListS3ObjectsByAge

Lists S3 objects in a bucket that were modified within a specified number of days.

## MinIO

1. Start MinIO
```
minio server <data-folder>
```

## Setup

```
cd python
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
```

## Run

```
cd python\ListS3ObjectsByAge
runlists3blobsbyage.bat
```
