import json
import os
import sys

import boto3
from botocore.config import Config


def validate_s3_environment_variables():
    access_key_id = os.environ.get("AWS_ACCESS_KEY_ID", "").strip()
    secret_access_key = os.environ.get("AWS_SECRET_ACCESS_KEY", "").strip()

    if not access_key_id:
        print("Error: AWS_ACCESS_KEY_ID environment variable is not set.", file=sys.stderr)
        sys.exit(1)
    if not secret_access_key:
        print("Error: AWS_SECRET_ACCESS_KEY environment variable is not set.", file=sys.stderr)
        sys.exit(1)


def load_s3_settings():
    settings_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "appsettings.json")
    with open(settings_path, encoding="utf-8") as f:
        config = json.load(f)

    s3_settings = config.get("S3Settings", {})
    service_url = s3_settings.get("ServiceURL")
    base_bucket_name = (s3_settings.get("BaseBucketName") or "").strip()

    if not base_bucket_name:
        print("Error: S3Settings:BaseBucketName is not configured in appsettings.json.", file=sys.stderr)
        sys.exit(1)

    return service_url, base_bucket_name


def create_s3_client(service_url):
    kwargs = {}
    if service_url and service_url.strip():
        kwargs["endpoint_url"] = service_url
        kwargs["config"] = Config(s3={"addressing_style": "path"})  # Required for MinIO
    return boto3.client("s3", **kwargs)
