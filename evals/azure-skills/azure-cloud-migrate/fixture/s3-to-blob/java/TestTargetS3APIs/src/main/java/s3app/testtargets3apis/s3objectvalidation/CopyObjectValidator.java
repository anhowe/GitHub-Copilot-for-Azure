package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class CopyObjectValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public CopyObjectValidator(S3Client s3Client, String bucketName) {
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
            String sourceKey = "test-copy-source-" + UUID.randomUUID();
            String destKey = "test-copy-dest-" + UUID.randomUUID();

            // Create source object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(sourceKey).build(),
                    RequestBody.fromString("copy source content"));

            // Copy object
            CopyObjectResponse response = s3Client.copyObject(CopyObjectRequest.builder()
                    .sourceBucket(bucketName).sourceKey(sourceKey)
                    .destinationBucket(bucketName).destinationKey(destKey)
                    .build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(sourceKey).build());
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(destKey).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "CopyObject API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "CopyObject validation failed: " + ex.getMessage());
        }
    }
}
