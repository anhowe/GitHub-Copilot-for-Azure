package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.List;
import java.util.UUID;

public class PutObjectTaggingValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public PutObjectTaggingValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-puttagging-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("put tagging test"));

            // Put tagging
            PutObjectTaggingResponse response = s3Client.putObjectTagging(
                    PutObjectTaggingRequest.builder()
                            .bucket(bucketName).key(key)
                            .tagging(Tagging.builder()
                                    .tagSet(List.of(
                                            Tag.builder().key("env").value("test").build(),
                                            Tag.builder().key("purpose").value("validation").build()))
                                    .build())
                            .build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "PutObjectTagging API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "PutObjectTagging validation failed: " + ex.getMessage());
        }
    }
}
