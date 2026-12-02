package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class UploadPartCopyValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public UploadPartCopyValidator(S3Client s3Client, String bucketName) {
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
            String sourceKey = "test-uploadpartcopy-source-" + UUID.randomUUID();
            String destKey = "test-uploadpartcopy-dest-" + UUID.randomUUID();

            // Create a source object (must be at least 5 MB for copy part)
            byte[] sourceData = new byte[5 * 1024 * 1024]; // 5 MB
            Arrays.fill(sourceData, (byte) 'D');

            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(sourceKey).build(),
                    RequestBody.fromBytes(sourceData));

            // Initiate multipart upload for destination
            CreateMultipartUploadResponse initResponse = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(destKey).build());

            // Upload part copy
            UploadPartCopyResponse copyResponse = s3Client.uploadPartCopy(
                    UploadPartCopyRequest.builder()
                            .sourceBucket(bucketName).sourceKey(sourceKey)
                            .destinationBucket(bucketName).destinationKey(destKey)
                            .uploadId(initResponse.uploadId())
                            .partNumber(1)
                            .copySourceRange("bytes=0-" + (sourceData.length - 1))
                            .build());

            // Complete multipart upload with the copied part
            s3Client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                    .bucket(bucketName).key(destKey)
                    .uploadId(initResponse.uploadId())
                    .multipartUpload(CompletedMultipartUpload.builder()
                            .parts(List.of(CompletedPart.builder()
                                    .partNumber(1)
                                    .eTag(copyResponse.copyPartResult().eTag())
                                    .build()))
                            .build())
                    .build());

            // Verify the destination object matches the source
            ResponseInputStream<GetObjectResponse> getResponse = s3Client.getObject(
                    GetObjectRequest.builder()
                            .bucket(bucketName).key(destKey).build());

            byte[] destData;
            try (var baos = new ByteArrayOutputStream()) {
                getResponse.transferTo(baos);
                destData = baos.toByteArray();
            }

            boolean contentMatches = destData.length == sourceData.length;
            if (contentMatches) {
                for (byte b : destData) {
                    if (b != (byte) 'D') {
                        contentMatches = false;
                        break;
                    }
                }
            }

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(sourceKey).build());
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(destKey).build());

            return new ValidationResult(
                    copyResponse.sdkHttpResponse().statusCode() == 200 && contentMatches,
                    contentMatches ? "UploadPartCopy API validated successfully."
                                  : "UploadPartCopy content mismatch: expected " + sourceData.length
                                          + " bytes, got " + destData.length + " bytes.");
        } catch (Exception ex) {
            return new ValidationResult(false, "UploadPartCopy validation failed: " + ex.getMessage());
        }
    }
}
