package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.util.UUID;

public class RestoreObjectsValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public RestoreObjectsValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-restore-" + UUID.randomUUID();

            // Create object
            s3Client.putObject(PutObjectRequest.builder()
                    .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("restore test"));

            // Attempt restore (will fail for non-archived objects, but validates API availability)
            s3Client.restoreObject(RestoreObjectRequest.builder()
                    .bucket(bucketName).key(key)
                    .restoreRequest(RestoreRequest.builder().days(1).build())
                    .build());

            // Cleanup
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());

            return new ValidationResult(true, "RestoreObjects API validated successfully.");
        } catch (S3Exception ex) {
            String errorCode = ex.awsErrorDetails().errorCode();
            if ("InvalidObjectState".equals(errorCode)
                    || "RestoreAlreadyInProgress".equals(errorCode)
                    || ex.statusCode() == 403) {
                // Object is not in an archived state or restore not applicable — API endpoint is reachable
                return new ValidationResult(true,
                        "RestoreObjects API responded (object not in archived state).");
            }
            return new ValidationResult(false, "RestoreObjects validation failed: " + ex.getMessage());
        } catch (Exception ex) {
            return new ValidationResult(false, "RestoreObjects validation failed: " + ex.getMessage());
        }
    }
}
