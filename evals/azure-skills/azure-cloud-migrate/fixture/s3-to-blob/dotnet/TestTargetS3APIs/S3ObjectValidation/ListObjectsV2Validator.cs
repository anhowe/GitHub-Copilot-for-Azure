using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class ListObjectsV2Validator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public ListObjectsV2Validator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-listv2-{Guid.NewGuid()}";

            // Create object
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "list test"
            });

            // List objects
            var response = await _s3Client.ListObjectsV2Async(new ListObjectsV2Request
            {
                BucketName = _bucketName,
                Prefix = key
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            bool found = response.S3Objects.Any(o => o.Key == key);
            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK && found,
                Message = found
                    ? "ListObjectsV2 API validated successfully."
                    : "ListObjectsV2 API did not return expected object."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"ListObjectsV2 validation failed: {ex.Message}"
            };
        }
    }
}
