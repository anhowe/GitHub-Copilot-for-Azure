package s3app.s3sdk;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class S3BucketHelper {

    private S3BucketHelper() {}

    public static String createTemporaryBucketWithObjectLock(S3Client s3Client, String baseBucketName) {
        String bucketName = (baseBucketName + "-" + UUID.randomUUID().toString().replace("-", "")).toLowerCase();

        System.out.println("Creating bucket '" + bucketName + "' with ObjectLockEnabledForBucket...");

        s3Client.createBucket(CreateBucketRequest.builder()
                .bucket(bucketName)
                .objectLockEnabledForBucket(true)
                .build());

        System.out.println("Bucket '" + bucketName + "' created successfully.");
        return bucketName;
    }

    public static void deleteBucket(S3Client s3Client, String bucketName) {
        System.out.println("Cleaning up bucket '" + bucketName + "'...");

        try {
            String keyMarker = null;
            String versionIdMarker = null;
            boolean isTruncated = true;

            while (isTruncated) {
                ListObjectVersionsRequest.Builder requestBuilder = ListObjectVersionsRequest.builder()
                        .bucket(bucketName);
                if (keyMarker != null) {
                    requestBuilder.keyMarker(keyMarker).versionIdMarker(versionIdMarker);
                }

                ListObjectVersionsResponse versionsResponse = s3Client.listObjectVersions(requestBuilder.build());

                List<ObjectVersion> versions = versionsResponse.versions();
                List<DeleteMarkerEntry> deleteMarkers = versionsResponse.deleteMarkers();
                System.out.println("  Found " + versions.size() + " object version(s) and "
                        + deleteMarkers.size() + " delete marker(s) to process.");

                for (ObjectVersion version : versions) {
                    try {
                        s3Client.deleteObject(DeleteObjectRequest.builder()
                                .bucket(bucketName)
                                .key(version.key())
                                .versionId(version.versionId())
                                .build());
                    } catch (S3Exception ex) {
                        if ("InvalidRequest".equals(ex.awsErrorDetails().errorCode())) {
                            System.out.println("    Object is WORM protected, retrying with BypassGovernanceRetention...");
                            try {
                                try {
                                    s3Client.putObjectLegalHold(PutObjectLegalHoldRequest.builder()
                                            .bucket(bucketName)
                                            .key(version.key())
                                            .versionId(version.versionId())
                                            .legalHold(ObjectLockLegalHold.builder()
                                                    .status(ObjectLockLegalHoldStatus.OFF)
                                                    .build())
                                            .build());
                                } catch (S3Exception ignored) { /* legal hold may not be set */ }

                                s3Client.putObjectRetention(PutObjectRetentionRequest.builder()
                                        .bucket(bucketName)
                                        .key(version.key())
                                        .versionId(version.versionId())
                                        .bypassGovernanceRetention(true)
                                        .retention(ObjectLockRetention.builder()
                                                .mode(ObjectLockRetentionMode.GOVERNANCE)
                                                .retainUntilDate(Instant.now().plusSeconds(1))
                                                .build())
                                        .build());

                                Thread.sleep(2000);

                                s3Client.deleteObject(DeleteObjectRequest.builder()
                                        .bucket(bucketName)
                                        .key(version.key())
                                        .versionId(version.versionId())
                                        .bypassGovernanceRetention(true)
                                        .build());
                                System.out.println("    Deleted successfully after bypass.");
                            } catch (S3Exception retryEx) {
                                System.err.println("    Retry failed for Key='" + version.key()
                                        + "', VersionId='" + version.versionId() + "': "
                                        + "ErrorCode=" + retryEx.awsErrorDetails().errorCode()
                                        + ", StatusCode=" + retryEx.statusCode()
                                        + ", Message=" + retryEx.getMessage());
                            } catch (InterruptedException ie) {
                                Thread.currentThread().interrupt();
                            }
                        } else {
                            System.err.println("    Failed to delete Key='" + version.key()
                                    + "', VersionId='" + version.versionId() + "': "
                                    + "ErrorCode=" + ex.awsErrorDetails().errorCode()
                                    + ", StatusCode=" + ex.statusCode()
                                    + ", Message=" + ex.getMessage());
                        }
                    }
                }

                for (DeleteMarkerEntry marker : deleteMarkers) {
                    try {
                        s3Client.deleteObject(DeleteObjectRequest.builder()
                                .bucket(bucketName)
                                .key(marker.key())
                                .versionId(marker.versionId())
                                .build());
                    } catch (S3Exception ex) {
                        System.err.println("    Failed to delete marker Key='" + marker.key()
                                + "', VersionId='" + marker.versionId() + "': "
                                + "ErrorCode=" + ex.awsErrorDetails().errorCode()
                                + ", StatusCode=" + ex.statusCode()
                                + ", Message=" + ex.getMessage());
                    }
                }

                isTruncated = Boolean.TRUE.equals(versionsResponse.isTruncated());
                keyMarker = versionsResponse.nextKeyMarker();
                versionIdMarker = versionsResponse.nextVersionIdMarker();
            }

            System.out.println("  Deleting bucket '" + bucketName + "'...");
            s3Client.deleteBucket(DeleteBucketRequest.builder().bucket(bucketName).build());
            System.out.println("Bucket '" + bucketName + "' deleted.");
        } catch (Exception ex) {
            System.err.println("Warning: Failed to delete bucket '" + bucketName + "': " + ex.getMessage());
        }
    }
}
