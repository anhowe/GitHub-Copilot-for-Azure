import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class GetObjectAttributesValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-getattr-{uuid.uuid4()}"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"attributes test"
            )

            # Get object attributes
            response = self._s3_client.get_object_attributes(
                Bucket=self._bucket_name,
                Key=key,
                ObjectAttributes=["ObjectSize"],
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="GetObjectAttributes API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"GetObjectAttributes validation failed: {e}",
            )
