package s3app.testtargets3apis.validation;

import s3app.testtargets3apis.interfaces.IApiValidator;
import s3app.testtargets3apis.s3multipartvalidation.*;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;

public class ValidateS3MultiPartValidation {

    private final List<IApiValidator> validators;

    public ValidateS3MultiPartValidation(S3Client s3Client, String bucketName) {
        validators = List.of(
                new AbortMultipartUploadValidator(s3Client, bucketName),
                new CompleteMultipartUploadValidator(s3Client, bucketName),
                new InitiateMultipartUploadValidator(s3Client, bucketName),
                new ListPartsValidator(s3Client, bucketName),
                new ListMultipartUploadsValidator(s3Client, bucketName),
                new UploadPartValidator(s3Client, bucketName),
                new UploadPartCopyValidator(s3Client, bucketName)
        );
    }

    public boolean runAll() {
        System.out.println("=== S3 MultiPart API Validation ===");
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
