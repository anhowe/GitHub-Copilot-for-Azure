import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class PutObjectValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-put-{uuid.uuid4()}"

            response = self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"put object content"
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="PutObject API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"PutObject validation failed: {e}",
            )
