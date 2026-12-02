using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class ListObjectVersionsValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public ListObjectVersionsValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-listversions-{Guid.NewGuid()}";

            // Create object
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "versions test"
            });

            // List object versions
            var response = await _s3Client.ListVersionsAsync(new ListVersionsRequest
            {
                BucketName = _bucketName,
                Prefix = key
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK,
                Message = "ListObjectVersions API validated successfully."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"ListObjectVersions validation failed: {ex.Message}"
            };
        }
    }
}
