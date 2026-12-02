using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.S3SDK;

namespace ListS3ObjectsByAge;

internal class Program
{
    static int ParseAndValidateDays(string[] args)
    {
        if (args.Length != 1)
        {
            Console.Error.WriteLine("Usage: ListS3ObjectsByAge <numberOfDays>");
            Environment.Exit(1);
        }

        if (!int.TryParse(args[0], out int days) || days < 0 || days > 1000)
        {
            Console.Error.WriteLine("Error: Argument must be a non-negative integer not greater than 1000.");
            Environment.Exit(1);
        }

        return days;
    }

    static async Task ListObjectsByAge(AmazonS3Client s3Client, string bucketName, int days)
    {
        DateTime cutoff = DateTime.UtcNow.AddDays(-days);

        string? continuationToken = null;
        do
        {
            var request = new ListObjectsV2Request
            {
                BucketName = bucketName,
                ContinuationToken = continuationToken
            };

            ListObjectsV2Response response = await s3Client.ListObjectsV2Async(request);

            foreach (S3Object obj in response.S3Objects)
            {
                DateTime? lastModified = obj.LastModified?.ToUniversalTime();
                if (lastModified != null && lastModified.Value >= cutoff)
                {
                    TimeSpan age = DateTime.UtcNow - lastModified.Value;
                    string ageString = age.TotalDays >= 1
                        ? $"{age.Days}d {age.Hours}h ago"
                        : $"{age.Hours}h {age.Minutes}m ago";
                    Console.WriteLine($"{obj.Key}  {ageString}");
                }
            }

            continuationToken = (response.IsTruncated == true) ? response.NextContinuationToken : null;
        } while (continuationToken != null);
    }

    static async Task<int> Main(string[] args)
    {
        int days = ParseAndValidateDays(args);

        S3Client.ValidateS3EnvironmentVariables();

        var (serviceUrl, bucketName) = S3Client.LoadS3Settings();

        using var s3Client = S3Client.CreateS3Client(serviceUrl);

        await ListObjectsByAge(s3Client, bucketName, days);

        return 0;
    }
}
