import sys
from datetime import datetime, timezone

from s3sdk.s3_client import validate_s3_environment_variables, load_s3_settings, create_s3_client


def parse_and_validate_days(args):
    if len(args) != 2:
        print("Usage: ListS3ObjectsByAge <numberOfDays>", file=sys.stderr)
        sys.exit(1)

    try:
        days = int(args[1])
    except ValueError:
        print("Error: Argument must be a non-negative integer not greater than 1000.", file=sys.stderr)
        sys.exit(1)

    if days < 0 or days > 1000:
        print("Error: Argument must be a non-negative integer not greater than 1000.", file=sys.stderr)
        sys.exit(1)

    return days


def list_objects_by_age(s3_client, bucket_name, days):
    cutoff = datetime.now(timezone.utc).timestamp() - (days * 86400)

    continuation_token = None
    while True:
        kwargs = {"Bucket": bucket_name}
        if continuation_token:
            kwargs["ContinuationToken"] = continuation_token

        response = s3_client.list_objects_v2(**kwargs)

        for obj in response.get("Contents", []):
            last_modified = obj["LastModified"]
            if last_modified.timestamp() >= cutoff:
                age = datetime.now(timezone.utc) - last_modified
                total_seconds = int(age.total_seconds())
                days_ago = total_seconds // 86400
                hours_ago = (total_seconds % 86400) // 3600
                minutes_ago = (total_seconds % 3600) // 60
                if days_ago >= 1:
                    age_string = f"{days_ago}d {hours_ago}h ago"
                else:
                    age_string = f"{hours_ago}h {minutes_ago}m ago"
                print(f"{obj['Key']}  {age_string}")

        if response.get("IsTruncated"):
            continuation_token = response.get("NextContinuationToken")
        else:
            break


def main():
    days = parse_and_validate_days(sys.argv)

    validate_s3_environment_variables()

    service_url, bucket_name = load_s3_settings()

    s3_client = create_s3_client(service_url)

    list_objects_by_age(s3_client, bucket_name, days)

    return 0


if __name__ == "__main__":
    sys.exit(main())
