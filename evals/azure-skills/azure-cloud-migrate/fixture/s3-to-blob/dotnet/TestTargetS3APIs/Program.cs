using Amazon.S3;
using Microsoft.StorageIntelligence.AppTransformation.S3SDK;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation;

internal class Program
{
    static async Task<int> Main(string[] args)
    {
        S3SDK.S3Client.ValidateS3EnvironmentVariables();

        var (serviceUrl, baseBucketName) = S3SDK.S3Client.LoadS3Settings();

        using var s3Client = S3SDK.S3Client.CreateS3Client(serviceUrl);

        string bucketName = await S3Bucket.CreateTemporaryBucketWithObjectLock(s3Client, baseBucketName);

        try
        {
            Console.WriteLine($"Validating S3 APIs against bucket '{bucketName}'...");
            Console.WriteLine();

            var objectValidation = new ValidateS3ObjectValidation(s3Client, bucketName);
            bool objectsPassed = await objectValidation.RunAllAsync();

            var multiPartValidation = new ValidateS3MultiPartValidation(s3Client, bucketName);
            bool multiPartPassed = await multiPartValidation.RunAllAsync();

            if (objectsPassed && multiPartPassed)
            {
                Console.WriteLine("All S3 API validations passed.");
                return 0;
            }
            else
            {
                Console.WriteLine("Some S3 API validations failed.");
                return 1;
            }
        }
        finally
        {
            await S3Bucket.DeleteBucket(s3Client, bucketName);
        }
    }
}
