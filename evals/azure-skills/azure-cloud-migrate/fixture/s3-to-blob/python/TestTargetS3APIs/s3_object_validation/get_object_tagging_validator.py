import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class GetObjectTaggingValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-gettagging-{uuid.uuid4()}"

            # Create object with tags
            self._s3_client.put_object(
                Bucket=self._bucket_name,
                Key=key,
                Body=b"tagging test",
                Tagging="env=test",
            )

            # Get tagging
            response = self._s3_client.get_object_tagging(
                Bucket=self._bucket_name, Key=key
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            has_tag = len(response.get("TagSet", [])) > 0
            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and has_tag,
                message="GetObjectTagging API validated successfully."
                if has_tag
                else "GetObjectTagging API returned no tags.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"GetObjectTagging validation failed: {e}",
            )
