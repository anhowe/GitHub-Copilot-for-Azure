using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.S3SDK;

namespace Microsoft.StorageIntelligence.AppTransformation;

internal class Program
{
    static string ValidateDirectoryArgument(string[] args)
    {
        if (args.Length < 1)
        {
            Console.Error.WriteLine("Usage: S3SyncDir <directory-path>");
            Environment.Exit(1);
        }

        string directoryPath = Path.GetFullPath(args[0]);
        if (!Directory.Exists(directoryPath))
        {
            Console.Error.WriteLine($"Error: Directory does not exist: {directoryPath}");
            Environment.Exit(1);
        }

        return directoryPath;
    }

    static async Task<(int successCount, int failCount)> UploadFilesAsync(
        AmazonS3Client s3Client, string directoryPath, string bucketName)
    {
        string[] files = Directory.GetFiles(directoryPath, "*", SearchOption.AllDirectories);
        Console.WriteLine($"Uploading {files.Length} file(s) from '{directoryPath}' to bucket '{bucketName}'...");

        int successCount = 0;
        int failCount = 0;

        foreach (string filePath in files)
        {
            string relativePath = Path.GetRelativePath(directoryPath, filePath);
            string key = relativePath.Replace('\\', '/'); // S3 uses forward slashes

            try
            {
                var putRequest = new PutObjectRequest
                {
                    BucketName = bucketName,
                    Key = key,
                    FilePath = filePath,
                };

                await s3Client.PutObjectAsync(putRequest);
                Console.WriteLine($"  Uploaded: {key}");
                successCount++;
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine($"  Failed:   {key} - {ex.Message}");
                failCount++;
            }
        }

        return (successCount, failCount);
    }

    static async Task<int> Main(string[] args)
    {
        // 1. Validate directory argument
        string directoryPath = ValidateDirectoryArgument(args);

        // 2. Validate environment variables
        S3Client.ValidateS3EnvironmentVariables();

        // 3. Load S3 settings from appsettings.json
        var (serviceUrl, baseBucketName) = S3Client.LoadS3Settings();

        // 4. Build S3 client
        using var s3Client = S3Client.CreateS3Client(serviceUrl);

        string bucketName = await S3SDK.S3Bucket.CreateTemporaryBucketWithObjectLock(s3Client, baseBucketName);

        // 5. Recursively upload files
        var (successCount, failCount) = await UploadFilesAsync(s3Client, directoryPath, bucketName);

        Console.WriteLine($"Done. {successCount} succeeded, {failCount} failed.");
        return failCount > 0 ? 1 : 0;
    }
}
