import io
import uuid
from concurrent.futures import ThreadPoolExecutor

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class ListPartsValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            key = f"test-listparts-{uuid.uuid4()}"

            # Initiate multipart upload
            init_response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=key
            )
            upload_id = init_response["UploadId"]

            # Upload 3 parts in parallel (minimum 5 MB for non-last parts)
            def upload_part(part_number):
                part_data = bytes([ord("A") + part_number - 1]) * (5 * 1024 * 1024)
                self._s3_client.upload_part(
                    Bucket=self._bucket_name,
                    Key=key,
                    UploadId=upload_id,
                    PartNumber=part_number,
                    Body=io.BytesIO(part_data),
                )

            with ThreadPoolExecutor(max_workers=3) as executor:
                list(executor.map(upload_part, range(1, 4)))

            # List parts
            response = self._s3_client.list_parts(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=upload_id,
            )

            # Cleanup
            self._s3_client.abort_multipart_upload(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=upload_id,
            )

            has_expected_parts = len(response.get("Parts", [])) == 3
            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200 and has_expected_parts,
                message="ListParts API validated successfully with 3 parts."
                if has_expected_parts
                else f"ListParts API returned {len(response.get('Parts', []))} parts instead of 3.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"ListParts validation failed: {e}",
            )
