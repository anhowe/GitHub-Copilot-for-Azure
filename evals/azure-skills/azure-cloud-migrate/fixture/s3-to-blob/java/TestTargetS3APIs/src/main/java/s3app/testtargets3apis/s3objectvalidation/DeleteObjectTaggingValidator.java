package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class DeleteObjectTaggingValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public DeleteObjectTaggingValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-delete-tagging-" + UUID.randomUUID();

            // Create object with tags
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key)
                    .tagging("env=test")
                    .build(),
                    RequestBody.fromString("tagging test"));

            // Delete tagging
            DeleteObjectTaggingResponse response = s3Client.deleteObjectTagging(
                    DeleteObjectTaggingRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 204,
                    "DeleteObjectTagging API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "DeleteObjectTagging validation failed: " + ex.getMessage());
        }
    }
}
