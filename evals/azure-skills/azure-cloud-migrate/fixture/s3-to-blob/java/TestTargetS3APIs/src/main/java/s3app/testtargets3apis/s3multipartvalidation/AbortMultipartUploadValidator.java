package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class AbortMultipartUploadValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public AbortMultipartUploadValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-abort-multipart-" + UUID.randomUUID();

            // Initiate multipart upload
            CreateMultipartUploadResponse initResponse = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Abort multipart upload
            AbortMultipartUploadResponse response = s3Client.abortMultipartUpload(
                    AbortMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key)
                            .uploadId(initResponse.uploadId())
                            .build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 204,
                    "AbortMultipartUpload API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "AbortMultipartUpload validation failed: " + ex.getMessage());
        }
    }
}
