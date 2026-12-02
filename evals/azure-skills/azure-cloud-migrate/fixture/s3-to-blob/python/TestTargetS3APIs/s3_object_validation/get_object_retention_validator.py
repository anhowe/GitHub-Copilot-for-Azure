import uuid

from botocore.exceptions import ClientError

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class GetObjectRetentionValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-retention-{uuid.uuid4()}"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"retention test"
            )

            # Attempt to get object retention
            response = self._s3_client.get_object_retention(
                Bucket=self._bucket_name, Key=key
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="GetObjectRetention API validated successfully.",
            )
        except ClientError as e:
            error_code = e.response["Error"]["Code"]
            if error_code in ("NoSuchObjectLockConfiguration", "ObjectLockConfigurationNotFoundError"):
                return ValidationResult(
                    is_success=True,
                    message="GetObjectRetention API responded (object lock not enabled on bucket).",
                )
            return ValidationResult(
                is_success=False,
                message=f"GetObjectRetention validation failed: {e}",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"GetObjectRetention validation failed: {e}",
            )
