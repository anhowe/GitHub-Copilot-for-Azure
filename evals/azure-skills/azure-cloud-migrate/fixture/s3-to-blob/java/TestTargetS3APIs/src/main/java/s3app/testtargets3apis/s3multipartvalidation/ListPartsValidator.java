package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.Arrays;
import java.util.UUID;

public class ListPartsValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public ListPartsValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-listparts-" + UUID.randomUUID();

            // Initiate multipart upload
            CreateMultipartUploadResponse initResponse = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Upload 3 parts (minimum 5 MB for non-last parts)
            for (int partNumber = 1; partNumber <= 3; partNumber++) {
                byte[] partData = new byte[5 * 1024 * 1024]; // 5 MB
                Arrays.fill(partData, (byte) ('A' + partNumber - 1));

                s3Client.uploadPart(
                        UploadPartRequest.builder()
                                .bucket(bucketName).key(key)
                                .uploadId(initResponse.uploadId())
                                .partNumber(partNumber)
                                .build(),
                        RequestBody.fromBytes(partData));
            }

            // List parts
            ListPartsResponse response = s3Client.listParts(
                    ListPartsRequest.builder()
                            .bucket(bucketName).key(key)
                            .uploadId(initResponse.uploadId())
                            .build());

            // Cleanup
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucketName).key(key)
                    .uploadId(initResponse.uploadId())
                    .build());

            boolean hasExpectedParts = response.parts().size() == 3;
            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && hasExpectedParts,
                    hasExpectedParts ? "ListParts API validated successfully with 3 parts."
                                    : "ListParts API returned " + response.parts().size() + " parts instead of 3.");
        } catch (Exception ex) {
            return new ValidationResult(false, "ListParts validation failed: " + ex.getMessage());
        }
    }
}
