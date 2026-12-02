package s3app.testtargets3apis.s3multipartvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.Arrays;
import java.util.UUID;

public class UploadPartValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public UploadPartValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-uploadpart-" + UUID.randomUUID();

            // Initiate multipart upload
            CreateMultipartUploadResponse initResponse = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName).key(key).build());

            // Upload a part
            byte[] partData = new byte[5 * 1024 * 1024]; // 5 MB
            Arrays.fill(partData, (byte) 'C');

            UploadPartResponse response = s3Client.uploadPart(
                    UploadPartRequest.builder()
                            .bucket(bucketName).key(key)
                            .uploadId(initResponse.uploadId())
                            .partNumber(1)
                            .build(),
                    RequestBody.fromBytes(partData));

            // Verify the uploaded part via ListParts
            ListPartsResponse listPartsResponse = s3Client.listParts(
                    ListPartsRequest.builder()
                            .bucket(bucketName).key(key)
                            .uploadId(initResponse.uploadId())
                            .build());

            boolean partFound = listPartsResponse.parts().size() == 1
                    && listPartsResponse.parts().get(0).partNumber() == 1
                    && listPartsResponse.parts().get(0).size() == partData.length
                    && listPartsResponse.parts().get(0).eTag().equals(response.eTag());

            // Cleanup
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucketName).key(key)
                    .uploadId(initResponse.uploadId())
                    .build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && partFound,
                    partFound ? "UploadPart API validated successfully."
                              : "UploadPart verification failed: expected 1 part with size " + partData.length
                                      + ", got " + listPartsResponse.parts().size() + " part(s).");
        } catch (Exception ex) {
            return new ValidationResult(false, "UploadPart validation failed: " + ex.getMessage());
        }
    }
}
