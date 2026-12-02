import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class DeleteObjectValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-delete-{uuid.uuid4()}"

            # Create object to delete
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"delete me"
            )

            # Delete object
            response = self._s3_client.delete_object(
                Bucket=self._bucket_name, Key=key
            )

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 204,
                message="DeleteObject API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"DeleteObject validation failed: {e}",
            )
