using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class GetObjectTaggingValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public GetObjectTaggingValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-gettagging-{Guid.NewGuid()}";

            // Create object with tags
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "tagging test",
                TagSet = new List<Tag> { new Tag { Key = "env", Value = "test" } }
            });

            // Get tagging
            var response = await _s3Client.GetObjectTaggingAsync(new GetObjectTaggingRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            bool hasTag = response.Tagging.Count > 0;
            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK && hasTag,
                Message = hasTag
                    ? "GetObjectTagging API validated successfully."
                    : "GetObjectTagging API returned no tags."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"GetObjectTagging validation failed: {ex.Message}"
            };
        }
    }
}
