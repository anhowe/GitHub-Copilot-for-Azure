import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class GetObjectValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-get-{uuid.uuid4()}"
            content = b"get object content"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=content
            )

            # Get object
            response = self._s3_client.get_object(
                Bucket=self._bucket_name, Key=key
            )
            body = response["Body"].read()

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            content_match = body == content
            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and content_match,
                message="GetObject API validated successfully."
                if content_match
                else "GetObject API returned mismatched content.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"GetObject validation failed: {e}",
            )
