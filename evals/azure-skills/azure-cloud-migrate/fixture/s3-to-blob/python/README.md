# Python S3 Applications

Python ports of the .NET S3 utility applications.

## Prerequisites

- Python 3.14
- pip

## Setting Up the Virtual Environment

```bash
cd python
python -m venv .venv
```

### Activate the virtual environment

**Windows:**
```batch
.venv\Scripts\activate
```

**Linux/macOS:**
```bash
source .venv/bin/activate
```

### Install dependencies

```bash
pip install -r requirements.txt
```

## Applications

- **DeleteBucketsWithPrefix** — Deletes all S3 buckets matching a given prefix.
- **ListS3ObjectsByAge** — Lists S3 objects modified within a specified number of days.
- **S3SyncDir** — Uploads a local directory to a new S3 bucket.
- **TestTargetS3APIs** — Validates S3 API operations (object and multipart).

Each application has its own `README.md` with usage instructions, an `appsettings.json` for configuration, and a `.bat` file for running on Windows.
