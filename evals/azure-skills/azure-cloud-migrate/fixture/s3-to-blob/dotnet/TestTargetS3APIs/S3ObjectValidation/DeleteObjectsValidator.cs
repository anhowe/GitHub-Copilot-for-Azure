using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class DeleteObjectsValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public DeleteObjectsValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key1 = $"test-deletes-1-{Guid.NewGuid()}";
            string key2 = $"test-deletes-2-{Guid.NewGuid()}";

            // Create objects to delete
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key1,
                ContentBody = "delete batch 1"
            });
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key2,
                ContentBody = "delete batch 2"
            });

            // Delete objects
            var response = await _s3Client.DeleteObjectsAsync(new DeleteObjectsRequest
            {
                BucketName = _bucketName,
                Objects = new List<KeyVersion>
                {
                    new KeyVersion { Key = key1 },
                    new KeyVersion { Key = key2 }
                }
            });

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK,
                Message = "DeleteObjects API validated successfully."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"DeleteObjects validation failed: {ex.Message}"
            };
        }
    }
}
