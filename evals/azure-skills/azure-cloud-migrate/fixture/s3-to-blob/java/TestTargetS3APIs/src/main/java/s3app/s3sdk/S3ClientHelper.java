package s3app.s3sdk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.auth.credentials.EnvironmentVariableCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.File;
import java.io.IOException;
import java.net.URI;

public final class S3ClientHelper {

    public record S3Settings(String serviceUrl, String baseBucketName) {}

    private S3ClientHelper() {}

    public static void validateS3EnvironmentVariables() {
        String accessKeyId = System.getenv("AWS_ACCESS_KEY_ID");
        String secretAccessKey = System.getenv("AWS_SECRET_ACCESS_KEY");

        if (accessKeyId == null || accessKeyId.isBlank()) {
            System.err.println("Error: AWS_ACCESS_KEY_ID environment variable is not set.");
            System.exit(1);
        }
        if (secretAccessKey == null || secretAccessKey.isBlank()) {
            System.err.println("Error: AWS_SECRET_ACCESS_KEY environment variable is not set.");
            System.exit(1);
        }
    }

    public static S3Settings loadS3Settings() {
        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(new File("appsettings.json"));
            JsonNode s3Settings = root.get("S3Settings");

            String serviceUrl = s3Settings.has("ServiceURL") ? s3Settings.get("ServiceURL").asText(null) : null;
            String baseBucketName = s3Settings.has("BaseBucketName") ? s3Settings.get("BaseBucketName").asText(null) : null;

            if (baseBucketName == null || baseBucketName.isBlank()) {
                System.err.println("Error: S3Settings.BaseBucketName is not configured in appsettings.json.");
                System.exit(1);
            }

            return new S3Settings(serviceUrl, baseBucketName);
        } catch (IOException e) {
            System.err.println("Error reading appsettings.json: " + e.getMessage());
            System.exit(1);
            return null; // unreachable
        }
    }

    public static S3Client createS3Client(String serviceUrl) {
        var builder = S3Client.builder()
                .credentialsProvider(EnvironmentVariableCredentialsProvider.create())
                .region(Region.US_EAST_1);

        if (serviceUrl != null && !serviceUrl.isBlank()) {
            builder.endpointOverride(URI.create(serviceUrl))
                   .forcePathStyle(true);
        }

        return builder.build();
    }
}
