import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class InitiateMultipartUploadValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            key = f"test-initiate-multipart-{uuid.uuid4()}"

            # Initiate multipart upload
            response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=key
            )

            has_upload_id = bool(response.get("UploadId"))

            # Abort the upload since we're just validating initiation
            self._s3_client.abort_multipart_upload(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=response["UploadId"],
            )

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and has_upload_id,
                message="InitiateMultipartUpload API validated successfully."
                if has_upload_id
                else "InitiateMultipartUpload API did not return an UploadId.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"InitiateMultipartUpload validation failed: {e}",
            )
