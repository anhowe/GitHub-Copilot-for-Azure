from s3_multipart_validation.abort_multipart_upload_validator import AbortMultipartUploadValidator
from s3_multipart_validation.complete_multipart_upload_validator import CompleteMultipartUploadValidator
from s3_multipart_validation.initiate_multipart_upload_validator import InitiateMultipartUploadValidator
from s3_multipart_validation.list_parts_validator import ListPartsValidator
from s3_multipart_validation.list_multipart_uploads_validator import ListMultipartUploadsValidator
from s3_multipart_validation.upload_part_validator import UploadPartValidator
from s3_multipart_validation.upload_part_copy_validator import UploadPartCopyValidator


class ValidateS3MultiPartValidation:
    def __init__(self, s3_client, bucket_name):
        self._validators = [
            AbortMultipartUploadValidator(s3_client, bucket_name),
            CompleteMultipartUploadValidator(s3_client, bucket_name),
            InitiateMultipartUploadValidator(s3_client, bucket_name),
            ListPartsValidator(s3_client, bucket_name),
            ListMultipartUploadsValidator(s3_client, bucket_name),
            UploadPartValidator(s3_client, bucket_name),
            UploadPartCopyValidator(s3_client, bucket_name),
        ]

    def run_all(self):
        print("=== S3 MultiPart API Validation ===")
        print()

        all_passed = True

        for validator in self._validators:
            api_name = type(validator).__name__.replace("Validator", "")
            result = validator.validate()

            if result.is_success:
                print(f"  [{api_name}] SUCCESS")
            else:
                print(f"  [{api_name}] FAIL - {result.message}")
                all_passed = False

        print()
        return all_passed
