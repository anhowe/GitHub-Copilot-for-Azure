package s3app.s3syncdir;

import s3app.s3sdk.S3BucketHelper;
import s3app.s3sdk.S3ClientHelper;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

public class App {

    private static String validateDirectoryArgument(String[] args) {
        if (args.length < 1) {
            System.err.println("Usage: S3SyncDir <directory-path>");
            System.exit(1);
        }

        Path directoryPath = Paths.get(args[0]).toAbsolutePath().normalize();
        if (!Files.isDirectory(directoryPath)) {
            System.err.println("Error: Directory does not exist: " + directoryPath);
            System.exit(1);
        }

        return directoryPath.toString();
    }

    private static int[] uploadFiles(S3Client s3Client, String directoryPath, String bucketName) throws IOException {
        Path basePath = Paths.get(directoryPath);
        List<Path> files;
        try (Stream<Path> paths = Files.walk(basePath)) {
            files = paths.filter(Files::isRegularFile).toList();
        }

        System.out.println("Uploading " + files.size() + " file(s) from '" + directoryPath + "' to bucket '" + bucketName + "'...");

        int successCount = 0;
        int failCount = 0;

        for (Path filePath : files) {
            String relativePath = basePath.relativize(filePath).toString();
            String key = relativePath.replace('\\', '/'); // S3 uses forward slashes

            try {
                s3Client.putObject(
                        PutObjectRequest.builder()
                                .bucket(bucketName)
                                .key(key)
                                .build(),
                        RequestBody.fromFile(filePath));
                System.out.println("  Uploaded: " + key);
                successCount++;
            } catch (Exception ex) {
                System.err.println("  Failed:   " + key + " - " + ex.getMessage());
                failCount++;
            }
        }

        return new int[]{successCount, failCount};
    }

    public static void main(String[] args) throws IOException {
        // 1. Validate directory argument
        String directoryPath = validateDirectoryArgument(args);

        // 2. Validate environment variables
        S3ClientHelper.validateS3EnvironmentVariables();

        // 3. Load S3 settings from appsettings.json
        S3ClientHelper.S3Settings settings = S3ClientHelper.loadS3Settings();

        // 4. Build S3 client
        try (S3Client s3Client = S3ClientHelper.createS3Client(settings.serviceUrl())) {
            String bucketName = S3BucketHelper.createTemporaryBucketWithObjectLock(s3Client, settings.baseBucketName());

            // 5. Recursively upload files
            int[] result = uploadFiles(s3Client, directoryPath, bucketName);
            int successCount = result[0];
            int failCount = result[1];

            System.out.println("Done. " + successCount + " succeeded, " + failCount + " failed.");
            if (failCount > 0) {
                System.exit(1);
            }
        }
    }
}
