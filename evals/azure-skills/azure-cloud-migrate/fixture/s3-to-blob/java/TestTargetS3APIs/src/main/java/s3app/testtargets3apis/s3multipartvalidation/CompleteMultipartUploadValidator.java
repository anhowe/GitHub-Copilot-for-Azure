package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class CompleteMultipartUploadValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public CompleteMultipartUploadValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-complete-multipart-" + UUID.randomUUID();

            // Initiate multipart upload
            CreateMultipartUploadResponse initResponse = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Upload 3 parts (minimum 5 MB for non-last parts)
            List<CompletedPart> completedParts = new ArrayList<>();
            for (int partNumber = 1; partNumber <= 3; partNumber++) {
                byte[] partData = new byte[5 * 1024 * 1024]; // 5 MB
                Arrays.fill(partData, (byte) ('A' + partNumber - 1));

                UploadPartResponse uploadResponse = s3Client.uploadPart(
                        UploadPartRequest.builder()
                                .bucket(bucketName).key(key)
                                .uploadId(initResponse.uploadId())
                                .partNumber(partNumber)
                                .build(),
                        RequestBody.fromBytes(partData));

                completedParts.add(CompletedPart.builder()
                        .partNumber(partNumber)
                        .eTag(uploadResponse.eTag())
                        .build());
            }

            // Complete multipart upload
            CompleteMultipartUploadResponse response = s3Client.completeMultipartUpload(
                    CompleteMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key)
                            .uploadId(initResponse.uploadId())
                            .multipartUpload(CompletedMultipartUpload.builder()
                                    .parts(completedParts)
                                    .build())
                            .build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200,
                    "CompleteMultipartUpload API validated successfully.");
        } catch (Exception ex) {
            return new ValidationResult(false, "CompleteMultipartUpload validation failed: " + ex.getMessage());
        }
    }
}
