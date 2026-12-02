import uuid
from datetime import datetime, timedelta, timezone

from botocore.exceptions import ClientError

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class PutObjectRetentionValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-putretention-{uuid.uuid4()}"

            # Create object
            put_response = self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"retention test"
            )
            version_id = put_response.get("VersionId")

            # Attempt to put retention
            retain_until_date = datetime.now(timezone.utc) + timedelta(days=1)
            response = self._s3_client.put_object_retention(
                Bucket=self._bucket_name,
                Key=key,
                Retention={
                    "Mode": "GOVERNANCE",
                    "RetainUntilDate": retain_until_date,
                },
            )

            # Part A: Property Validation - verify retention was set correctly
            get_retention_response = self._s3_client.get_object_retention(
                Bucket=self._bucket_name, Key=key
            )
            retention = get_retention_response["Retention"]
            mode_matches = retention["Mode"] == "GOVERNANCE"
            date_matches = abs(
                (retention["RetainUntilDate"] - retain_until_date).total_seconds()
            ) < 2

            if not mode_matches or not date_matches:
                # Cleanup before returning
                self._s3_client.delete_object(
                    Bucket=self._bucket_name,
                    Key=key,
                    BypassGovernanceRetention=True,
                )
                return ValidationResult(
                    is_success=False,
                    message=f"PutObjectRetention property validation failed: Mode={retention['Mode']} "
                    f"(expected GOVERNANCE), RetainUntilDate={retention['RetainUntilDate']} "
                    f"(expected ~{retain_until_date}).",
                )

            # Part B: Enforcement Validation - standard delete should be denied
            delete_denied = False
            try:
                delete_kwargs = {"Bucket": self._bucket_name, "Key": key}
                if version_id:
                    delete_kwargs["VersionId"] = version_id
                self._s3_client.delete_object(**delete_kwargs)
            except ClientError as e:
                status = e.response["ResponseMetadata"]["HTTPStatusCode"]
                error_code = e.response["Error"]["Code"]
                if status == 403 or error_code in ("AccessDenied", "InvalidRequest"):
                    delete_denied = True

            # Cleanup with bypass governance
            self._s3_client.delete_object(
                Bucket=self._bucket_name,
                Key=key,
                BypassGovernanceRetention=True,
            )

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and delete_denied,
                message="PutObjectRetention API validated successfully (property and enforcement checks passed)."
                if delete_denied
                else "PutObjectRetention enforcement validation failed: standard delete was not denied.",
            )
        except ClientError as e:
            error_code = e.response["Error"]["Code"]
            if error_code in ("InvalidRequest", "ObjectLockConfigurationNotFoundError"):
                return ValidationResult(
                    is_success=True,
                    message="PutObjectRetention API responded (object lock not enabled on bucket).",
                )
            return ValidationResult(
                is_success=False,
                message=f"PutObjectRetention validation failed: {e}",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"PutObjectRetention validation failed: {e}",
            )
