# S3SyncDir

Uploads a local directory to a new S3 bucket with object lock enabled.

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
cd python\S3SyncDir
runsyncdir.bat
```
