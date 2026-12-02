package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class ListMultipartUploadsValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public ListMultipartUploadsValidator(S3Client s3Client, String bucketName) {
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    @Override
    public String getCategoryName() {
        return "S3 MultiPart";
    }

    @Override
    public ValidationResult validate() {
        try {
            String key = "test-listuploads-" + UUID.randomUUID();

            // Initiate multipart upload
            CreateMultipartUploadResponse initResponse = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key).build());

            // List multipart uploads
            ListMultipartUploadsResponse response = s3Client.listMultipartUploads(
                    ListMultipartUploadsRequest.builder()
                            .bucket(bucketName).prefix(key).build());

            // Cleanup
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucketName).key(key)
                    .uploadId(initResponse.uploadId())
                    .build());

            boolean found = response.uploads().stream().anyMatch(u -> u.key().equals(key));
            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && found,
                    found ? "ListMultipartUploads API validated successfully."
                          : "ListMultipartUploads API did not return expected upload.");
        } catch (Exception ex) {
            return new ValidationResult(false, "ListMultipartUploads validation failed: " + ex.getMessage());
        }
    }
}
