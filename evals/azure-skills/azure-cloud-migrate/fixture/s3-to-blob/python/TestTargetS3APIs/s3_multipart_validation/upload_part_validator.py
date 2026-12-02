import io
import uuid

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class UploadPartValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            key = f"test-uploadpart-{uuid.uuid4()}"

            # Initiate multipart upload
            init_response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=key
            )
            upload_id = init_response["UploadId"]

            # Upload a part
            part_data = bytes([ord("C")]) * (5 * 1024 * 1024)  # 5 MB
            response = self._s3_client.upload_part(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=upload_id,
                PartNumber=1,
                Body=io.BytesIO(part_data),
            )

            # Verify the uploaded part via ListParts
            list_parts_response = self._s3_client.list_parts(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=upload_id,
            )

            parts = list_parts_response.get("Parts", [])
            part_found = (
                len(parts) == 1
                and parts[0]["PartNumber"] == 1
                and parts[0]["Size"] == len(part_data)
                and parts[0]["ETag"] == response["ETag"]
            )

            # Cleanup
            self._s3_client.abort_multipart_upload(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=upload_id,
            )

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and part_found,
                message="UploadPart API validated successfully."
                if part_found
                else f"UploadPart verification failed: expected 1 part with size {len(part_data)}, "
                f"got {len(parts)} part(s).",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"UploadPart validation failed: {e}",
            )
