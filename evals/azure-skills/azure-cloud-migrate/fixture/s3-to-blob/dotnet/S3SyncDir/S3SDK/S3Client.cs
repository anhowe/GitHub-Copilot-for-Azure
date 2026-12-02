using Amazon.S3;
using Microsoft.Extensions.Configuration;

namespace Microsoft.StorageIntelligence.AppTransformation.S3SDK;

public static class S3Client
{
    public static void ValidateS3EnvironmentVariables()
    {
        string? accessKeyId = Environment.GetEnvironmentVariable("AWS_ACCESS_KEY_ID");
        string? secretAccessKey = Environment.GetEnvironmentVariable("AWS_SECRET_ACCESS_KEY");

        if (string.IsNullOrWhiteSpace(accessKeyId))
        {
            Console.Error.WriteLine("Error: AWS_ACCESS_KEY_ID environment variable is not set.");
            Environment.Exit(1);
        }
        if (string.IsNullOrWhiteSpace(secretAccessKey))
        {
            Console.Error.WriteLine("Error: AWS_SECRET_ACCESS_KEY environment variable is not set.");
            Environment.Exit(1);
        }
    }

    public static (string? serviceUrl, string baseBucketName) LoadS3Settings()
    {
        IConfiguration config = new ConfigurationBuilder()
            .SetBasePath(AppContext.BaseDirectory)
            .AddJsonFile("appsettings.json", optional: false)
            .Build();

        string? serviceUrl = config["S3Settings:ServiceURL"];
        string? baseBucketName = config["S3Settings:BaseBucketName"];

        if (string.IsNullOrWhiteSpace(baseBucketName))
        {
            Console.Error.WriteLine("Error: S3Settings:BaseBucketName is not configured in appsettings.json.");
            Environment.Exit(1);
        }

        return (serviceUrl, baseBucketName!);
    }

    public static AmazonS3Client CreateS3Client(string? serviceUrl)
    {
        var s3Config = new AmazonS3Config();

        if (!string.IsNullOrWhiteSpace(serviceUrl))
        {
            s3Config.ServiceURL = serviceUrl;
            s3Config.ForcePathStyle = true; // Required for MinIO
        }

        return new AmazonS3Client(s3Config);
    }
}
