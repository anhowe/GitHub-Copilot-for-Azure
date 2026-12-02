using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.S3SDK;

namespace Microsoft.StorageIntelligence.AppTransformation;

internal class Program
{
    static async Task<int> Main(string[] args)
    {
        S3SDK.S3Client.ValidateS3EnvironmentVariables();

        var (serviceUrl, baseBucketName) = S3SDK.S3Client.LoadS3Settings();

        // Override baseBucketName if a command-line argument is provided
        if (args.Length > 0 && !string.IsNullOrWhiteSpace(args[0]))
        {
            baseBucketName = args[0];
        }

        using var s3Client = S3SDK.S3Client.CreateS3Client(serviceUrl);

        Console.WriteLine($"Listing buckets with prefix '{baseBucketName}'...");
        var allBuckets = await S3SDK.S3Bucket.ListBuckets(s3Client);
        var matchingBuckets = allBuckets.Where(b => b.StartsWith(baseBucketName, StringComparison.OrdinalIgnoreCase)).ToList();

        if (matchingBuckets.Count == 0)
        {
            Console.WriteLine($"No buckets found with prefix '{baseBucketName}'.");
            return 0;
        }

        Console.WriteLine($"Found {matchingBuckets.Count} bucket(s) matching prefix '{baseBucketName}':");
        foreach (var bucket in matchingBuckets)
        {
            Console.WriteLine($"  {bucket}");
        }

        foreach (var bucket in matchingBuckets)
        {
            await S3SDK.S3Bucket.DeleteBucket(s3Client, bucket);
        }

        Console.WriteLine("Done.");
        return 0;
    }
}
