package s3app.deletebucketswithprefix;

import s3app.s3sdk.S3BucketHelper;
import s3app.s3sdk.S3ClientHelper;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;
import java.util.Locale;

public class App {

    public static void main(String[] args) {
        S3ClientHelper.validateS3EnvironmentVariables();

        S3ClientHelper.S3Settings settings = S3ClientHelper.loadS3Settings();
        String baseBucketName = settings.baseBucketName();

        // Override baseBucketName if a command-line argument is provided
        if (args.length > 0 && args[0] != null && !args[0].isBlank()) {
            baseBucketName = args[0];
        }

        try (S3Client s3Client = S3ClientHelper.createS3Client(settings.serviceUrl())) {
            System.out.println("Listing buckets with prefix '" + baseBucketName + "'...");
            List<String> allBuckets = S3BucketHelper.listBuckets(s3Client);

            String prefix = baseBucketName.toLowerCase(Locale.ROOT);
            List<String> matchingBuckets = allBuckets.stream()
                    .filter(b -> b.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .toList();

            if (matchingBuckets.isEmpty()) {
                System.out.println("No buckets found with prefix '" + baseBucketName + "'.");
                return;
            }

            System.out.println("Found " + matchingBuckets.size() + " bucket(s) matching prefix '" + baseBucketName + "':");
            for (String bucket : matchingBuckets) {
                System.out.println("  " + bucket);
            }

            for (String bucket : matchingBuckets) {
                S3BucketHelper.deleteBucket(s3Client, bucket);
            }

            System.out.println("Done.");
        }
    }
}
