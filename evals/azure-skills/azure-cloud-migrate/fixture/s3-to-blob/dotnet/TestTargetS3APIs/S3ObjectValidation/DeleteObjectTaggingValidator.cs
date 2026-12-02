using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class DeleteObjectTaggingValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public DeleteObjectTaggingValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-delete-tagging-{Guid.NewGuid()}";

            // Create object with tags
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "tagging test",
                TagSet = new List<Tag> { new Tag { Key = "env", Value = "test" } }
            });

            // Delete tagging
            var response = await _s3Client.DeleteObjectTaggingAsync(new DeleteObjectTaggingRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.NoContent,
                Message = "DeleteObjectTagging API validated successfully."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"DeleteObjectTagging validation failed: {ex.Message}"
            };
        }
    }
}
