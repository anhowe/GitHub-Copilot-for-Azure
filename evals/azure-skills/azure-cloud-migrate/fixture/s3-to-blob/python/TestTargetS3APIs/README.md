# TestTargetS3APIs

Validates S3 API operations (object and multipart) against a target S3-compatible endpoint.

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
cd python\TestTargetS3APIs
runtesttargets3apis.bat
```
