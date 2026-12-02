package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class GetObjectTaggingValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public GetObjectTaggingValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-gettagging-" + UUID.randomUUID();

            // Create object with tags
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key)
                    .tagging("env=test")
                    .build(),
                    RequestBody.fromString("tagging test"));

            // Get tagging
            GetObjectTaggingResponse response = s3Client.getObjectTagging(
                    GetObjectTaggingRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            boolean hasTag = !response.tagSet().isEmpty();
            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && hasTag,
                    hasTag ? "GetObjectTagging API validated successfully."
                           : "GetObjectTagging API returned no tags.");
        } catch (Exception ex) {
            return new ValidationResult(false, "GetObjectTagging validation failed: " + ex.getMessage());
        }
    }
}
