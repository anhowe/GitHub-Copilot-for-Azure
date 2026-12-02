import os
import sys

from s3sdk.s3_client import validate_s3_environment_variables, load_s3_settings, create_s3_client
from s3sdk.s3_bucket import create_temporary_bucket_with_object_lock


def validate_directory_argument(args):
    if len(args) < 2:
        print("Usage: S3SyncDir <directory-path>", file=sys.stderr)
        sys.exit(1)

    directory_path = os.path.abspath(args[1])
    if not os.path.isdir(directory_path):
        print(f"Error: Directory does not exist: {directory_path}", file=sys.stderr)
        sys.exit(1)

    return directory_path


def upload_files(s3_client, directory_path, bucket_name):
    files = []
    for root, _, filenames in os.walk(directory_path):
        for filename in filenames:
            files.append(os.path.join(root, filename))

    print(f"Uploading {len(files)} file(s) from '{directory_path}' to bucket '{bucket_name}'...")

    success_count = 0
    fail_count = 0

    for file_path in files:
        relative_path = os.path.relpath(file_path, directory_path)
        key = relative_path.replace("\\", "/")  # S3 uses forward slashes

        try:
            s3_client.upload_file(file_path, bucket_name, key)
            print(f"  Uploaded: {key}")
            success_count += 1
        except Exception as e:
            print(f"  Failed:   {key} - {e}", file=sys.stderr)
            fail_count += 1

    return success_count, fail_count


def main():
    # 1. Validate directory argument
    directory_path = validate_directory_argument(sys.argv)

    # 2. Validate environment variables
    validate_s3_environment_variables()

    # 3. Load S3 settings from appsettings.json
    service_url, base_bucket_name = load_s3_settings()

    # 4. Build S3 client
    s3_client = create_s3_client(service_url)

    bucket_name = create_temporary_bucket_with_object_lock(s3_client, base_bucket_name)

    # 5. Recursively upload files
    success_count, fail_count = upload_files(s3_client, directory_path, bucket_name)

    print(f"Done. {success_count} succeeded, {fail_count} failed.")
    return 1 if fail_count > 0 else 0


if __name__ == "__main__":
    sys.exit(main())
