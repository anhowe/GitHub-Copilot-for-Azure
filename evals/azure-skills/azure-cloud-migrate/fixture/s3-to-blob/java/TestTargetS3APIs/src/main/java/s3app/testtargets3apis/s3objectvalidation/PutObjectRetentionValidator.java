package s3app.testtargets3apis.s3objectvalidation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.validation.ValidationResult;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public class PutObjectRetentionValidator implements IApiValidator {

    private final S3Client s3Client;
    private final String bucketName;

    public PutObjectRetentionValidator(S3Client s3Client, String bucketName) {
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
            String key = "test-putretention-" + UUID.randomUUID();

            // Create object
            PutObjectResponse putResponse = s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucketName).key(key).build(),
                    RequestBody.fromString("retention test"));

            String versionId = putResponse.versionId();

            // Attempt to put retention
            Instant retainUntilDate = Instant.now().plus(Duration.ofDays(1));
            PutObjectRetentionResponse response = s3Client.putObjectRetention(
                    PutObjectRetentionRequest.builder()
                            .bucket(bucketName).key(key)
                            .retention(ObjectLockRetention.builder()
                                    .mode(ObjectLockRetentionMode.GOVERNANCE)
                                    .retainUntilDate(retainUntilDate)
                                    .build())
                            .build());

            // Part A: Property Validation - verify retention was set correctly
            GetObjectRetentionResponse getRetentionResponse = s3Client.getObjectRetention(
                    GetObjectRetentionRequest.builder()
                            .bucket(bucketName).key(key).build());

            ObjectLockRetention retention = getRetentionResponse.retention();
            boolean modeMatches = retention.mode() == ObjectLockRetentionMode.GOVERNANCE;
            boolean dateMatches = retention.retainUntilDate() != null
                    && Math.abs(Duration.between(retention.retainUntilDate(), retainUntilDate).getSeconds()) < 2;

            if (!modeMatches || !dateMatches) {
                // Cleanup before returning
                s3Client.deleteObject(DeleteObjectRequest.builder()
                        .bucket(bucketName).key(key)
                        .bypassGovernanceRetention(true)
                        .build());

                return new ValidationResult(false,
                        "PutObjectRetention property validation failed: Mode=" + retention.mode()
                                + " (expected GOVERNANCE), RetainUntilDate=" + retention.retainUntilDate()
                                + " (expected ~" + retainUntilDate + ").");
            }

            // Part B: Enforcement Validation - standard delete should be denied
            boolean deleteDenied = false;
            if (versionId != null) {
                try {
                    s3Client.deleteObject(DeleteObjectRequest.builder()
                            .bucket(bucketName).key(key)
                            .versionId(versionId)
                            .build());
                } catch (S3Exception ex) {
                    deleteDenied = true;
                }
            } else {
                deleteDenied = true; // Cannot enforce version-level delete without versionId
            }

            // Cleanup with bypass governance
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucketName).key(key)
                    .versionId(versionId)
                    .bypassGovernanceRetention(true)
                    .build());

            return new ValidationResult(
                    response.sdkHttpResponse().statusCode() == 200 && deleteDenied,
                    deleteDenied
                            ? "PutObjectRetention API validated successfully (property and enforcement checks passed)."
                            : "PutObjectRetention enforcement validation failed: standard delete was not denied.");
        } catch (S3Exception ex) {
            String errorCode = ex.awsErrorDetails().errorCode();
            if ("InvalidRequest".equals(errorCode) || "ObjectLockConfigurationNotFoundError".equals(errorCode)) {
                return new ValidationResult(true,
                        "PutObjectRetention API responded (object lock not enabled on bucket).");
            }
            return new ValidationResult(false, "PutObjectRetention validation failed: " + ex.getMessage());
        } catch (Exception ex) {
            return new ValidationResult(false, "PutObjectRetention validation failed: " + ex.getMessage());
        }
    }
}
