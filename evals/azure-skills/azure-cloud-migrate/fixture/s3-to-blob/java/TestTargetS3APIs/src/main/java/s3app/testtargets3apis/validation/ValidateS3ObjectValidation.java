package s3app.testtargets3apis.validation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.s3objectvalidation.*;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;

public class ValidateS3ObjectValidation {

    private final List<IApiValidator> validators;

    public ValidateS3ObjectValidation(S3Client s3Client, String bucketName) {
        validators = List.of(
                new CopyObjectValidator(s3Client, bucketName),
                new DeleteObjectValidator(s3Client, bucketName),
                new DeleteObjectTaggingValidator(s3Client, bucketName),
                new DeleteObjectsValidator(s3Client, bucketName),
                new GetObjectValidator(s3Client, bucketName),
                new GetObjectAttributesValidator(s3Client, bucketName),
                new GetObjectRetentionValidator(s3Client, bucketName),
                new GetObjectTaggingValidator(s3Client, bucketName),
                new GetObjectLegalHoldValidator(s3Client, bucketName),
                new HeadObjectValidator(s3Client, bucketName),
                new ListObjectsV2Validator(s3Client, bucketName),
                new ListObjectVersionsValidator(s3Client, bucketName),
                new PostObjectValidator(s3Client, bucketName),
                new PutObjectValidator(s3Client, bucketName),
                new PutObjectRetentionValidator(s3Client, bucketName),
                new RestoreObjectsValidator(s3Client, bucketName),
                new PutObjectTaggingValidator(s3Client, bucketName)
        );
    }

    public boolean runAll() {
        System.out.println("=== S3 Object API Validation ===");
        System.out.println();

        boolean allPassed = true;

        for (IApiValidator validator : validators) {
            String apiName = validator.getClass().getSimpleName().replace("Validator", "");
            ValidationResult result = validator.validate();

            if (result.isSuccess()) {
                System.out.println("  [" + apiName + "] SUCCESS");
            } else {
                System.out.println("  [" + apiName + "] FAIL - " + result.getMessage());
                allPassed = false;
            }
        }

        System.out.println();
        return allPassed;
    }
}
