package s3app.testtargets3apis;

import s3app.s3sdk.S3BucketHelper;
import s3app.s3sdk.S3ClientHelper;
import s3app.testtargets3apis.validation.ValidateS3MultiPartValidation;
import s3app.testtargets3apis.validation.ValidateS3ObjectValidation;
import software.amazon.awssdk.services.s3.S3Client;

public class App {

    public static void main(String[] args) {
        S3ClientHelper.validateS3EnvironmentVariables();

        S3ClientHelper.S3Settings settings = S3ClientHelper.loadS3Settings();

        try (S3Client s3Client = S3ClientHelper.createS3Client(settings.serviceUrl())) {
            String bucketName = S3BucketHelper.createTemporaryBucketWithObjectLock(s3Client, settings.baseBucketName());

            try {
                System.out.println("Validating S3 APIs against bucket '" + bucketName + "'...");
                System.out.println();

                var objectValidation = new ValidateS3ObjectValidation(s3Client, bucketName);
                boolean objectsPassed = objectValidation.runAll();

                var multiPartValidation = new ValidateS3MultiPartValidation(s3Client, bucketName);
                boolean multiPartPassed = multiPartValidation.runAll();

                if (objectsPassed && multiPartPassed) {
                    System.out.println("All S3 API validations passed.");
                } else {
                    System.out.println("Some S3 API validations failed.");
                    System.exit(1);
                }
            } finally {
                S3BucketHelper.deleteBucket(s3Client, bucketName);
            }
        }
    }
}
