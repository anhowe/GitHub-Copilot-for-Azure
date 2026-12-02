import sys
import time
import uuid
from datetime import datetime, timedelta, timezone

from botocore.exceptions import ClientError


def create_temporary_bucket_with_object_lock(s3_client, base_bucket_name):
    bucket_name = f"{base_bucket_name}-{uuid.uuid4().hex}".lower()

    print(f"Creating bucket '{bucket_name}' with ObjectLockEnabledForBucket...")

    s3_client.create_bucket(
        Bucket=bucket_name,
        ObjectLockEnabledForBucket=True,
    )

    print(f"Bucket '{bucket_name}' created successfully.")
    return bucket_name


def delete_bucket(s3_client, bucket_name):
    print(f"Cleaning up bucket '{bucket_name}'...")

    try:
        key_marker = None
        version_id_marker = None
        is_truncated = True

        while is_truncated:
            kwargs = {"Bucket": bucket_name}
            if key_marker is not None:
                kwargs["KeyMarker"] = key_marker
                if version_id_marker is not None:
                    kwargs["VersionIdMarker"] = version_id_marker

            response = s3_client.list_object_versions(**kwargs)

            versions = response.get("Versions", [])
            delete_markers = response.get("DeleteMarkers", [])
            print(f"  Found {len(versions)} object version(s) and {len(delete_markers)} delete marker(s) to process.")

            for version in versions:
                key = version["Key"]
                vid = version["VersionId"]
                try:
                    s3_client.delete_object(Bucket=bucket_name, Key=key, VersionId=vid)
                except ClientError as e:
                    error_code = e.response["Error"]["Code"]
                    if error_code == "InvalidRequest":
                        print("    Object is WORM protected, retrying with BypassGovernanceRetention...")
                        try:
                            try:
                                s3_client.put_object_legal_hold(
                                    Bucket=bucket_name,
                                    Key=key,
                                    VersionId=vid,
                                    LegalHold={"Status": "OFF"},
                                )
                            except ClientError:
                                pass  # legal hold may not be set

                            s3_client.put_object_retention(
                                Bucket=bucket_name,
                                Key=key,
                                VersionId=vid,
                                Retention={
                                    "Mode": "GOVERNANCE",
                                    "RetainUntilDate": datetime.now(timezone.utc) + timedelta(seconds=1),
                                },
                                BypassGovernanceRetention=True,
                            )

                            time.sleep(2)

                            s3_client.delete_object(
                                Bucket=bucket_name,
                                Key=key,
                                VersionId=vid,
                                BypassGovernanceRetention=True,
                            )
                            print("    Deleted successfully after bypass.")
                        except ClientError as retry_ex:
                            error = retry_ex.response["Error"]
                            print(
                                f"    Retry failed for Key='{key}', VersionId='{vid}': "
                                f"ErrorCode={error['Code']}, Message={error['Message']}",
                                file=sys.stderr,
                            )
                    else:
                        error = e.response["Error"]
                        print(
                            f"    Failed to delete Key='{key}', VersionId='{vid}': "
                            f"ErrorCode={error['Code']}, Message={error['Message']}",
                            file=sys.stderr,
                        )

            for marker in delete_markers:
                key = marker["Key"]
                vid = marker["VersionId"]
                try:
                    s3_client.delete_object(Bucket=bucket_name, Key=key, VersionId=vid)
                except ClientError as e:
                    error = e.response["Error"]
                    print(
                        f"    Failed to delete marker Key='{key}', VersionId='{vid}': "
                        f"ErrorCode={error['Code']}, Message={error['Message']}",
                        file=sys.stderr,
                    )

            is_truncated = response.get("IsTruncated", False)
            key_marker = response.get("NextKeyMarker")
            version_id_marker = response.get("NextVersionIdMarker")

        print(f"  Deleting bucket '{bucket_name}'...")
        s3_client.delete_bucket(Bucket=bucket_name)
        print(f"Bucket '{bucket_name}' deleted.")
    except Exception as e:
        print(f"Warning: Failed to delete bucket '{bucket_name}': {e}", file=sys.stderr)
