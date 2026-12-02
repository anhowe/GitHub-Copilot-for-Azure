package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class InitiateMultipartUploadValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public InitiateMultipartUploadValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-initiate-multipart-" + UUID.randomUUID();

            // Initiate multipart upload
            CreateMultipartUploadResponse response = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key).build());

            boolean hasUploadId = response.uploadId() != null && !response.uploadId().isEmpty();

            // Abort the upload since we're just validating initiation
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucketName).key(key)
                    .uploadId(response.uploadId())
                    .build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && hasUploadId,
                    hasUploadId ? "InitiateMultipartUpload API validated successfully."
                               : "InitiateMultipartUpload API did not return an UploadId.");
        } catch (Exception ex) {
            return new ValidationResult(false, "InitiateMultipartUpload validation failed: " + ex.getMessage());
        }
    }
}
