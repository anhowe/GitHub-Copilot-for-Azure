import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class CopyObjectValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            source_key = f"test-copy-source-{uuid.uuid4()}"
            dest_key = f"test-copy-dest-{uuid.uuid4()}"

            # Create source object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=source_key, Body=b"copy source content"
            )

            # Copy object
            response = self._s3_client.copy_object(
                Bucket=self._bucket_name,
                Key=dest_key,
                CopySource={"Bucket": self._bucket_name, "Key": source_key},
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=source_key)
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=dest_key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="CopyObject API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"CopyObject validation failed: {e}",
            )
