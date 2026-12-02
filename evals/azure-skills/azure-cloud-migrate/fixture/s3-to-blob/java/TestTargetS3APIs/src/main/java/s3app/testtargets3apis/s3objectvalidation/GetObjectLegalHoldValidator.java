package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class GetObjectLegalHoldValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public GetObjectLegalHoldValidator(S3Client s3Client, String bucketName) {
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    @Override
    public String getCategoryName() {
        return "S3 Object";
    }

    @Override
    public ValidationResult validate() {
        try {
            String key = "test-legalhold-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("legal hold test"));

            // Attempt to get legal hold
            GetObjectLegalHoldResponse response = s3Client.getObjectLegalHold(
                    GetObjectLegalHoldRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "GetObjectLegalHold API validated successfully.");
        } catch (S3Exception ex) {
            String errorCode = ex.awsErrorDetails().errorCode();
            if ("NoSuchObjectLockConfiguration".equals(errorCode)
                    || "ObjectLockConfigurationNotFoundError".equals(errorCode)) {
                return new ValidationResult(true,
                        "GetObjectLegalHold API responded (object lock not enabled on bucket).");
            }
            return new ValidationResult(false, "GetObjectLegalHold validation failed: " + ex.getMessage());
        } catch (Exception ex) {
            return new ValidationResult(false, "GetObjectLegalHold validation failed: " + ex.getMessage());
        }
    }
}
