import io
import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class UploadPartCopyValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            source_key = f"test-uploadpartcopy-source-{uuid.uuid4()}"
            dest_key = f"test-uploadpartcopy-dest-{uuid.uuid4()}"

            # Create a source object (must be at least 5 MB for copy part)
            source_data = bytes([ord("D")]) * (5 * 1024 * 1024)  # 5 MB
            self._s3_client.put_object(
                Bucket=self._bucket_name,
                Key=source_key,
                Body=io.BytesIO(source_data),
            )

            # Initiate multipart upload for destination
            init_response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=dest_key
            )
            upload_id = init_response["UploadId"]

            # Upload part copy
            copy_response = self._s3_client.upload_part_copy(
                Bucket=self._bucket_name,
                Key=dest_key,
                UploadId=upload_id,
                PartNumber=1,
                CopySource={"Bucket": self._bucket_name, "Key": source_key},
                CopySourceRange=f"bytes=0-{len(source_data) - 1}",
            )

            # Complete multipart upload with the copied part
            self._s3_client.complete_multipart_upload(
                Bucket=self._bucket_name,
                Key=dest_key,
                UploadId=upload_id,
                MultipartUpload={
                    "Parts": [{"PartNumber": 1, "ETag": copy_response["CopyPartResult"]["ETag"]}]
                },
            )

            # Verify the destination object matches the source
            get_response = self._s3_client.get_object(
                Bucket=self._bucket_name, Key=dest_key
            )
            dest_data = get_response["Body"].read()

            content_matches = len(dest_data) == len(source_data) and all(
                b == ord("D") for b in dest_data
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=source_key)
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=dest_key)

            return ValidationResult(
                is_success=copy_response["ResponseMetadata"]["HTTPStatusCode"] == 200 and content_matches,
                message="UploadPartCopy API validated successfully."
                if content_matches
                else f"UploadPartCopy content mismatch: expected {len(source_data)} bytes, got {len(dest_data)} bytes.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"UploadPartCopy validation failed: {e}",
            )
