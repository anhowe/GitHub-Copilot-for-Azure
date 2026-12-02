import sys

from s3sdk.s3_client import validate_s3_environment_variables, load_s3_settings, create_s3_client
from s3sdk.s3_bucket import list_buckets, delete_bucket


def main():
    validate_s3_environment_variables()

    service_url, base_bucket_name = load_s3_settings()

    # Override baseBucketName if a command-line argument is provided
    if len(sys.argv) > 1 and sys.argv[1].strip():
        base_bucket_name = sys.argv[1]

    s3_client = create_s3_client(service_url)

    print(f"Listing buckets with prefix '{base_bucket_name}'...")
    all_buckets = list_buckets(s3_client)
    matching_buckets = [b for b in all_buckets if b.lower().startswith(base_bucket_name.lower())]

    if not matching_buckets:
        print(f"No buckets found with prefix '{base_bucket_name}'.")
        return 0

    print(f"Found {len(matching_buckets)} bucket(s) matching prefix '{base_bucket_name}':")
    for bucket in matching_buckets:
        print(f"  {bucket}")

    for bucket in matching_buckets:
        delete_bucket(s3_client, bucket)

    print("Done.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
