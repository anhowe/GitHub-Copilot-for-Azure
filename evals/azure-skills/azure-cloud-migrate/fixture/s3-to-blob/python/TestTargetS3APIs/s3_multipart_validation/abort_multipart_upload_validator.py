import uuid

from botocore.exceptions import ClientError

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class AbortMultipartUploadValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            key = f"test-abort-multipart-{uuid.uuid4()}"

            # Initiate multipart upload
            init_response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=key
            )

            # Abort multipart upload
            self._s3_client.abort_multipart_upload(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=init_response["UploadId"],
            )

            return ValidationResult(
                is_success=True,
                message="AbortMultipartUpload API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"AbortMultipartUpload validation failed: {e}",
            )
