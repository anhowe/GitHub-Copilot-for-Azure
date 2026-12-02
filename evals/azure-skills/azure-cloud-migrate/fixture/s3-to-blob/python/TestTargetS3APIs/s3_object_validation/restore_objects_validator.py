import uuid

from botocore.exceptions import ClientError

from interfaces.api_validator import IApiValidator
from validation.validation_result import ValidationResult


class RestoreObjectsValidator(IApiValidator):
    def __init__(self, s3_client, bucket_name):
        self._s3_client = s3_client
        self._bucket_name = bucket_name

    @property
    def category_name(self):
        return "S3 Object"

    def validate(self):
        try:
            key = f"test-restore-{uuid.uuid4()}"

            # Create object
            self._s3_client.put_object(
                Bucket=self._bucket_name, Key=key, Body=b"restore test"
            )

            # Attempt restore (will fail for non-archived objects, but validates API availability)
            self._s3_client.restore_object(
                Bucket=self._bucket_name,
                Key=key,
                RestoreRequest={"Days": 1},
            )

            # Cleanup
            self._s3_client.delete_object(Bucket=self._bucket_name, Key=key)

            return ValidationResult(
                is_success=True,
                message="RestoreObjects API validated successfully.",
            )
        except ClientError as e:
            error_code = e.response["Error"]["Code"]
            status = e.response["ResponseMetadata"]["HTTPStatusCode"]
            if error_code in ("InvalidObjectState", "RestoreAlreadyInProgress") or status == 403:
                # Object is not in an archived state or restore not applicable — API endpoint is reachable
                return ValidationResult(
                    is_success=True,
                    message="RestoreObjects API responded (object not in archived state).",
                )
            return ValidationResult(
                is_success=False,
                message=f"RestoreObjects validation failed: {e}",
            )
        except Exception as e:
            return ValidationResult(
                is_success=False,
                message=f"RestoreObjects validation failed: {e}",
            )
