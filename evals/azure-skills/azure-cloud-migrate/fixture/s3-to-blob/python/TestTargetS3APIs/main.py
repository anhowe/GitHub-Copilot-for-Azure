import sys

from s3sdk.s3_client import validate_s3_environment_variables, load_s3_settings, create_s3_client
from s3sdk.s3_bucket import create_temporary_bucket_with_object_lock, delete_bucket
from validation.validate_s3_object_validation import ValidateS3ObjectValidation
from validation.validate_s3_multipart_validation import ValidateS3MultiPartValidation


def main():
    validate_s3_environment_variables()

    service_url, base_bucket_name = load_s3_settings()

    s3_client = create_s3_client(service_url)

    bucket_name = create_temporary_bucket_with_object_lock(s3_client, base_bucket_name)

    try:
        print(f"Validating S3 APIs against bucket '{bucket_name}'...")
        print()

        object_validation = ValidateS3ObjectValidation(s3_client, bucket_name)
        objects_passed = object_validation.run_all()

        multi_part_validation = ValidateS3MultiPartValidation(s3_client, bucket_name)
        multi_part_passed = multi_part_validation.run_all()

        if objects_passed and multi_part_passed:
            print("All S3 API validations passed.")
            return 0
        else:
            print("Some S3 API validations failed.")
            return 1
    finally:
        delete_bucket(s3_client, bucket_name)


if __name__ == "__main__":
    sys.exit(main())
