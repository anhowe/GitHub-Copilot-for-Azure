using Amazon.S3;
using Amazon.S3.Model;

namespace Microsoft.StorageIntelligence.AppTransformation.S3SDK;

public static class S3Bucket
{
    public static async Task<string> CreateTemporaryBucketWithObjectLock(IAmazonS3 s3Client, string baseBucketName)
    {
        string bucketName = $"{baseBucketName}-{Guid.NewGuid():N}".ToLowerInvariant();

        Console.WriteLine($"Creating bucket '{bucketName}' with ObjectLockEnabledForBucket...");

        await s3Client.PutBucketAsync(new PutBucketRequest
        {
            BucketName = bucketName,
            ObjectLockEnabledForBucket = true
        });

        Console.WriteLine($"Bucket '{bucketName}' created successfully.");
        return bucketName;
    }

    public static async Task DeleteBucket(IAmazonS3 s3Client, string bucketName)
    {
        Console.WriteLine($"Cleaning up bucket '{bucketName}'...");

        try
        {
            // Delete all objects (including versions and delete markers) before deleting the bucket
            string? keyMarker = null;
            string? versionIdMarker = null;
            bool isTruncated = true;

            while (isTruncated)
            {
                var listRequest = new ListVersionsRequest { BucketName = bucketName };
                if (keyMarker != null)
                {
                    listRequest.KeyMarker = keyMarker;
                    listRequest.VersionIdMarker = versionIdMarker;
                }

                var versionsResponse = await s3Client.ListVersionsAsync(listRequest);

                var allVersions = versionsResponse.Versions ?? new List<S3ObjectVersion>();
                var versions = allVersions.Where(v => v.IsDeleteMarker != true).ToList();
                var deleteMarkers = allVersions.Where(v => v.IsDeleteMarker == true).ToList();
                Console.WriteLine($"  Found {versions.Count} object version(s) and {deleteMarkers.Count} delete marker(s) to process.");

                foreach (var version in versions)
                {
                    // Console.WriteLine($"  Deleting object Key='{version.Key}', VersionId='{version.VersionId}'...");
                    try
                    {
                        await s3Client.DeleteObjectAsync(new DeleteObjectRequest
                        {
                            BucketName = bucketName,
                            Key = version.Key,
                            VersionId = version.VersionId
                        });
                        // Console.WriteLine($"    Deleted successfully.");
                    }
                    catch (AmazonS3Exception ex) when (ex.ErrorCode == "InvalidRequest")
                    {
                        Console.WriteLine($"    Object is WORM protected, retrying with BypassGovernanceRetention...");
                        try
                        {
                            // Remove legal hold if present
                            try
                            {
                                await s3Client.PutObjectLegalHoldAsync(new PutObjectLegalHoldRequest
                                {
                                    BucketName = bucketName,
                                    Key = version.Key,
                                    VersionId = version.VersionId,
                                    LegalHold = new ObjectLockLegalHold { Status = ObjectLockLegalHoldStatus.Off }
                                });
                            }
                            catch (AmazonS3Exception) { /* legal hold may not be set */ }

                            // Shorten retention to the nearest future date, then delete with bypass
                            await s3Client.PutObjectRetentionAsync(new PutObjectRetentionRequest
                            {
                                BucketName = bucketName,
                                Key = version.Key,
                                VersionId = version.VersionId,
                                Retention = new ObjectLockRetention
                                {
                                    Mode = ObjectLockRetentionMode.Governance,
                                    RetainUntilDate = DateTime.UtcNow.AddSeconds(1)
                                },
                                BypassGovernanceRetention = true
                            });

                            // Wait for retention to expire
                            await Task.Delay(2000);

                            // Delete with bypass
                            await s3Client.DeleteObjectAsync(new DeleteObjectRequest
                            {
                                BucketName = bucketName,
                                Key = version.Key,
                                VersionId = version.VersionId,
                                BypassGovernanceRetention = true
                            });
                            Console.WriteLine($"    Deleted successfully after bypass.");
                        }
                        catch (AmazonS3Exception retryEx)
                        {
                            Console.Error.WriteLine($"    Retry failed for Key='{version.Key}', VersionId='{version.VersionId}': " +
                                $"ErrorCode={retryEx.ErrorCode}, StatusCode={retryEx.StatusCode}, Message={retryEx.Message}");
                        }
                    }
                    catch (AmazonS3Exception ex)
                    {
                        Console.Error.WriteLine($"    Failed to delete Key='{version.Key}', VersionId='{version.VersionId}': " +
                            $"ErrorCode={ex.ErrorCode}, StatusCode={ex.StatusCode}, Message={ex.Message}");
                    }
                }

                foreach (var marker in deleteMarkers)
                {
                    try
                    {
                        await s3Client.DeleteObjectAsync(new DeleteObjectRequest
                        {
                            BucketName = bucketName,
                            Key = marker.Key,
                            VersionId = marker.VersionId
                        });
                    }
                    catch (AmazonS3Exception ex)
                    {
                        Console.Error.WriteLine($"    Failed to delete marker Key='{marker.Key}', VersionId='{marker.VersionId}': " +
                            $"ErrorCode={ex.ErrorCode}, StatusCode={ex.StatusCode}, Message={ex.Message}");
                    }
                }

                isTruncated = versionsResponse.IsTruncated == true;
                keyMarker = versionsResponse.NextKeyMarker;
                versionIdMarker = versionsResponse.NextVersionIdMarker;
            }

            Console.WriteLine($"  Deleting bucket '{bucketName}'...");
            await s3Client.DeleteBucketAsync(bucketName);
            Console.WriteLine($"Bucket '{bucketName}' deleted.");
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine($"Warning: Failed to delete bucket '{bucketName}': {ex.Message}");
        }
    }
}
