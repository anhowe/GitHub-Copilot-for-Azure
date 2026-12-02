using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class GetObjectRetentionValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public GetObjectRetentionValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-retention-{Guid.NewGuid()}";

            // Create object
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "retention test"
            });

            // Attempt to get object retention
            var response = await _s3Client.GetObjectRetentionAsync(new GetObjectRetentionRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK,
                Message = "GetObjectRetention API validated successfully."
            };
        }
        catch (AmazonS3Exception ex) when (ex.ErrorCode == "NoSuchObjectLockConfiguration" ||
                                            ex.ErrorCode == "ObjectLockConfigurationNotFoundError")
        {
            return new ValidationResult
            {
                IsSuccess = true,
                Message = "GetObjectRetention API responded (object lock not enabled on bucket)."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"GetObjectRetention validation failed: {ex.Message}"
            };
        }
    }
}
