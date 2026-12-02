import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class ListObjectVersionsValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-listversions-{uuid.uuid4()}"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"versions test"
            )

            # List object versions
            response = self._s3_client.list_object_versions(
                Bucket=self._bucket_name, Prefix=key
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="ListObjectVersions API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"ListObjectVersions validation failed: {e}",
            )
