import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class DeleteObjectsValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key1 = f"test-deletes-1-{uuid.uuid4()}"
            key2 = f"test-deletes-2-{uuid.uuid4()}"

            # Create objects to delete
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key1, Body=b"delete batch 1"
            )
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key2, Body=b"delete batch 2"
            )

            # Delete objects
            response = self._s3_client.delete_objects(
                Bucket=self._bucket_name,
                Delete={"Objects": [{"Key": key1}, {"Key": key2}]},
            )

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="DeleteObjects API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"DeleteObjects validation failed: {e}",
            )
