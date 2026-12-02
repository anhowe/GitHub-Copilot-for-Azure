package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.List;
import java.util.UUID;

public class DeleteObjectsValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public DeleteObjectsValidator(S3Client s3Client, String bucketName) {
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
            String key1 = "test-deletes-1-" + UUID.randomUUID();
            String key2 = "test-deletes-2-" + UUID.randomUUID();

            // Create objects to delete
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key1).build(),
                    RequestBody.fromString("delete batch 1"));
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key2).build(),
                    RequestBody.fromString("delete batch 2"));

            // Delete objects
            DeleteObjectsResponse response = s3Client.deleteObjects(DeleteObjectsRequest.builder()
                    .bucket(bucketName)
                    .delete(Delete.builder()
                            .objects(List.of(
                                    ObjectIdentifier.builder().key(key1).build(),
                                    ObjectIdentifier.builder().key(key2).build()))
                            .build())
                    .build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "DeleteObjects API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "DeleteObjects validation failed: " + ex.getMessage());
        }
    }
}
