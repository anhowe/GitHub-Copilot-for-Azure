import io
import uuid
from concurrent.futures import ThreadPoolExecutor

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class CompleteMultipartUploadValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 MultiPart"

    def validate(self):
        try:
            key = f"test-complete-multipart-{uuid.uuid4()}"

            # Initiate multipart upload
            init_response = self._s3_client.create_multipart_upload(
                Bucket=self._bucket_name, Key=key
            )
            upload_id = init_response["UploadId"]

            # Upload 3 parts in parallel (minimum 5 MB for non-last parts)
            def upload_part(part_number):
                part_data = bytes([ord("A") + part_number - 1]) * (5 * 1024 * 1024)
                response = self._s3_client.upload_part(
                    Bucket=self._bucket_name,
                    Key=key,
                    UploadId=upload_id,
                    PartNumber=part_number,
                    Body=io.BytesIO(part_data),
                )
                return {"PartNumber": part_number, "ETag": response["ETag"]}

            with ThreadPoolExecutor(max_workers=3) as executor:
                part_etags = list(executor.map(upload_part, range(1, 4)))

            # Complete multipart upload
            response = self._s3_client.complete_multipart_upload(
                Bucket=self._bucket_name,
                Key=key,
                UploadId=upload_id,
                MultipartUpload={"Parts": sorted(part_etags, key=lambda p: p["PartNumber"])},
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=response["ResponseMetadata"]["HTTPStatusCode"] == 200,
                message="CompleteMultipartUpload API validated successfully.",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"CompleteMultipartUpload validation failed: {e}",
            )
