package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class HeadObjectValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public HeadObjectValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-head-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("head object test"));

            // Head object
            HeadObjectResponse response = s3Client.headObject(
                    HeadObjectRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "HeadObject API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "HeadObject validation failed: " + ex.getMessage());
        }
    }
}
