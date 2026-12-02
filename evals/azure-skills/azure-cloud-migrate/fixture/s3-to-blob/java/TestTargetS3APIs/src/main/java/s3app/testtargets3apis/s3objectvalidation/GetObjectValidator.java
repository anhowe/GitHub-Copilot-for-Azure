package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.stream.Collectors;

public class GetObjectValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public GetObjectValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-get-" + UUID.randomUUID();
            String content = "get object content";

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString(content));

            // Get object
            ResponseInputStream<GetObjectResponse> response = s3Client.getObject(
                    GetObjectRequest.builder()
                            .bucket(bucketName).key(key).build());

            String body;
            try (var reader = new BufferedReader(new InputStreamReader(response, StandardCharsets.UTF_8))) {
                body = reader.lines().collect(Collectors.joining("\n"));
            }

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            boolean contentMatch = content.equals(body);
            return new ValidationResult(
                    response.response().sdkHttpResponse().statusCode() == 200 && contentMatch,
                    contentMatch ? "GetObject API validated successfully."
                                : "GetObject API returned mismatched content.");
        } catch (Exception ex) {
            return new ValidationResult(false, "GetObject validation failed: " + ex.getMessage());
        }
    }
}
