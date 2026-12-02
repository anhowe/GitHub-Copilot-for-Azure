package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class GetObjectRetentionValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public GetObjectRetentionValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-retention-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("retention test"));

            // Attempt to get object retention
            GetObjectRetentionResponse response = s3Client.getObjectRetention(
                    GetObjectRetentionRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "GetObjectRetention API validated successfully.");
        } catch (S3Exception ex) {
            String errorCode = ex.awsErrorDetails().errorCode();
            if ("NoSuchObjectLockConfiguration".equals(errorCode)
                    || "ObjectLockConfigurationNotFoundError".equals(errorCode)) {
                return new ValidationResult(true,
                        "GetObjectRetention API responded (object lock not enabled on bucket).");
            }
            return new ValidationResult(false, "GetObjectRetention validation failed: " + ex.getMessage());
        } catch (Exception ex) {
            return new ValidationResult(false, "GetObjectRetention validation failed: " + ex.getMessage());
        }
    }
}
