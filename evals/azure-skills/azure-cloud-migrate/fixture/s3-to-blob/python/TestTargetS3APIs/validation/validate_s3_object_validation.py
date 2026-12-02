from s3_object_validation.copy_object_validator import CopyObjectValidator
from s3_object_validation.delete_object_validator import DeleteObjectValidator
from s3_object_validation.delete_object_tagging_validator import DeleteObjectTaggingValidator
from s3_object_validation.delete_objects_validator import DeleteObjectsValidator
from s3_object_validation.get_object_validator import GetObjectValidator
from s3_object_validation.get_object_attributes_validator import GetObjectAttributesValidator
from s3_object_validation.get_object_retention_validator import GetObjectRetentionValidator
from s3_object_validation.get_object_tagging_validator import GetObjectTaggingValidator
from s3_object_validation.get_object_legal_hold_validator import GetObjectLegalHoldValidator
from s3_object_validation.head_object_validator import HeadObjectValidator
from s3_object_validation.list_objects_v2_validator import ListObjectsV2Validator
from s3_object_validation.list_object_versions_validator import ListObjectVersionsValidator
from s3_object_validation.post_object_validator import PostObjectValidator
from s3_object_validation.put_object_validator import PutObjectValidator
from s3_object_validation.put_object_retention_validator import PutObjectRetentionValidator
from s3_object_validation.restore_objects_validator import RestoreObjectsValidator
from s3_object_validation.put_object_tagging_validator import PutObjectTaggingValidator


class ValidateS3ObjectValidation:
    def __init__(self, s3_client, bucket_name):
        self._validators = [
            CopyObjectValidator(s3_client, bucket_name),
            DeleteObjectValidator(s3_client, bucket_name),
            DeleteObjectTaggingValidator(s3_client, bucket_name),
            DeleteObjectsValidator(s3_client, bucket_name),
            GetObjectValidator(s3_client, bucket_name),
            GetObjectAttributesValidator(s3_client, bucket_name),
            GetObjectRetentionValidator(s3_client, bucket_name),
            GetObjectTaggingValidator(s3_client, bucket_name),
            GetObjectLegalHoldValidator(s3_client, bucket_name),
            HeadObjectValidator(s3_client, bucket_name),
            ListObjectsV2Validator(s3_client, bucket_name),
            ListObjectVersionsValidator(s3_client, bucket_name),
            PostObjectValidator(s3_client, bucket_name),
            PutObjectValidator(s3_client, bucket_name),
            PutObjectRetentionValidator(s3_client, bucket_name),
            RestoreObjectsValidator(s3_client, bucket_name),
            PutObjectTaggingValidator(s3_client, bucket_name),
        ]

    def run_all(self):
        print("=== S3 Object API Validation ===")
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
