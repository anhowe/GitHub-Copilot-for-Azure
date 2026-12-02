import uuid

from botocore.exceptions import ClientError

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class GetObjectLegalHoldValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-legalhold-{uuid.uuid4()}"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"legal hold test"
            )

            # Attempt to get legal hold
            response = self._s3_client.get_object_legal_hold(
                Bucket=self._bucket_name, Key=key
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="GetObjectLegalHold API validated successfully.",
            )
        except ClientError as e:
            error_code = e.response["Error"]["Code"]
            if error_code in ("NoSuchObjectLockConfiguration", "ObjectLockConfigurationNotFoundError"):
                return ValidationResult(
                    is_success=True,
                    message="GetObjectLegalHold API responded (object lock not enabled on bucket).",
                )
            return ValidationResult(
                is_success=False,
                message=f"GetObjectLegalHold validation failed: {e}",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"GetObjectLegalHold validation failed: {e}",
            )
