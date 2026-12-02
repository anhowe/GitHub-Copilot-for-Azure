package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class GetObjectAttributesValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public GetObjectAttributesValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-getattr-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("attributes test"));

            // Get object attributes
            GetObjectAttributesResponse response = s3Client.getObjectAttributes(
                    GetObjectAttributesRequest.builder()
                            .bucket(bucketName).key(key)
                            .objectAttributes(ObjectAttributes.OBJECT_SIZE)
                            .build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "GetObjectAttributes API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "GetObjectAttributes validation failed: " + ex.getMessage());
        }
    }
}
