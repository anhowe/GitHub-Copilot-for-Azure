import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class DeleteObjectTaggingValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-delete-tagging-{uuid.uuid4()}"

            # Create object with tags
            self._s3_client.put_object(
                Bucket=self._bucket_name,
                Key=key,
                Body=b"tagging test",
                Tagging="env=test",
            )

            # Delete tagging
            response = self._s3_client.delete_object_tagging(
                Bucket=self._bucket_name, Key=key
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 204,
                message="DeleteObjectTagging API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"DeleteObjectTagging validation failed: {e}",
            )
