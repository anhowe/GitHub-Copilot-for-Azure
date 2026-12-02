package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class DeleteObjectValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public DeleteObjectValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-delete-" + UUID.randomUUID();

            // Create object to delete
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("delete me"));

            // Delete object
            DeleteObjectResponse response = s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 204,
                    "DeleteObject API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "DeleteObject validation failed: " + ex.getMessage());
        }
    }
}
