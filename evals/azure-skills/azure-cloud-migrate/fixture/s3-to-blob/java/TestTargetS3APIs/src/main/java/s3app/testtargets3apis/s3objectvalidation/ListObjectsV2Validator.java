package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class ListObjectsV2Validator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public ListObjectsV2Validator(S3Client s3Client, String bucketName) {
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
            String key = "test-listv2-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("list test"));

            // List objects
            ListObjectsV2Response response = s3Client.listObjectsV2(
                    ListObjectsV2Request.builder()
                            .bucket(bucketName).prefix(key).build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            boolean found = response.contents().stream().anyMatch(o -> o.key().equals(key));
            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && found,
                    found ? "ListObjectsV2 API validated successfully."
                          : "ListObjectsV2 API did not return expected object.");
        } catch (Exception ex) {
            return new ValidationResult(false, "ListObjectsV2 validation failed: " + ex.getMessage());
        }
    }
}
