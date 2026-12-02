import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class ListMultipartUploadsValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            key = f"test-listuploads-{uuid.uuid4()}"

            # Initiate multipart upload
            init_response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=key
            )

            # List multipart uploads
            response = self._s3_client.list_multipart_uploads(
                Bucket=self._bucket_name, Prefix=key
            )

            # Cleanup
            self._s3_client.abort_multipart_upload(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=init_response["UploadId"],
            )

            found = any(u["Key"] == key for u in response.get("Uploads", []))
            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and found,
                message="ListMultipartUploads API validated successfully."
                if found
                else "ListMultipartUploads API did not return expected upload.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"ListMultipartUploads validation failed: {e}",
            )
