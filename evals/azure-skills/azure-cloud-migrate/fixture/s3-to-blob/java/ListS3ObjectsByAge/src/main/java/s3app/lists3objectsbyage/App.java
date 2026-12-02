package s3app.lists3objectsbyage;

import s3app.s3sdk.S3ClientHelper;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Object;

import java.time.Duration;
import java.time.Instant;

public class App {

    private static int parseAndValidateDays(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: ListS3ObjectsByAge <numberOfDays>");
            System.exit(1);
        }

        int days;
        try {
            days = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            System.err.println("Error: Argument must be a non-negative integer not greater than 1000.");
            System.exit(1);
            return 0; // unreachable
        }

        if (days < 0 || days > 1000) {
            System.err.println("Error: Argument must be a non-negative integer not greater than 1000.");
            System.exit(1);
        }

        return days;
    }

    private static void listObjectsByAge(S3Client s3Client, String bucketName, int days) {
        Instant cutoff = Instant.now().minus(Duration.ofDays(days));

        String continuationToken = null;
        do {
            ListObjectsV2Request.Builder requestBuilder = ListObjectsV2Request.builder()
                    .bucket(bucketName);
            if (continuationToken != null) {
                requestBuilder.continuationToken(continuationToken);
            }

            ListObjectsV2Response response = s3Client.listObjectsV2(requestBuilder.build());

            for (S3Object obj : response.contents()) {
                Instant lastModified = obj.lastModified();
                if (lastModified != null && !lastModified.isBefore(cutoff)) {
                    Duration age = Duration.between(lastModified, Instant.now());
                    String ageString;
                    if (age.toDays() >= 1) {
                        ageString = age.toDays() + "d " + (age.toHours() % 24) + "h ago";
                    } else {
                        ageString = age.toHours() + "h " + (age.toMinutes() % 60) + "m ago";
                    }
                    System.out.println(obj.key() + "  " + ageString);
                }
            }

            continuationToken = Boolean.TRUE.equals(response.isTruncated()) ? response.nextContinuationToken() : null;
        } while (continuationToken != null);
    }

    public static void main(String[] args) {
        int days = parseAndValidateDays(args);

        S3ClientHelper.validateS3EnvironmentVariables();

        S3ClientHelper.S3Settings settings = S3ClientHelper.loadS3Settings();

        try (S3Client s3Client = S3ClientHelper.createS3Client(settings.serviceUrl())) {
            listObjectsByAge(s3Client, settings.baseBucketName(), days);
        }
    }
}
