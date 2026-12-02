import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class ListObjectsV2Validator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-listv2-{uuid.uuid4()}"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"list test"
            )

            # List objects
            response = self._s3_client.list_objects_v2(
                Bucket=self._bucket_name, Prefix=key
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            found = any(o["Key"] == key for o in response.get("Contents", []))
            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and found,
                message="ListObjectsV2 API validated successfully."
                if found
                else "ListObjectsV2 API did not return expected object.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"ListObjectsV2 validation failed: {e}",
            )
