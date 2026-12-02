# DeleteBucketsWithPrefix

Deletes all S3 buckets whose names start with a given prefix.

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
cd python\DeleteBucketsWithPrefix
runDeleteBucketsWithPrefix.bat
```
