using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class GetObjectLegalHoldValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public GetObjectLegalHoldValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-legalhold-{Guid.NewGuid()}";

            // Create object
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "legal hold test"
            });

            // Attempt to get legal hold
            var response = await _s3Client.GetObjectLegalHoldAsync(new GetObjectLegalHoldRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK,
                Message = "GetObjectLegalHold API validated successfully."
            };
        }
        catch (AmazonS3Exception ex) when (ex.ErrorCode == "NoSuchObjectLockConfiguration" ||
                                            ex.ErrorCode == "ObjectLockConfigurationNotFoundError")
        {
            return new ValidationResult
            {
                IsSuccess = true,
                Message = "GetObjectLegalHold API responded (object lock not enabled on bucket)."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"GetObjectLegalHold validation failed: {ex.Message}"
            };
        }
    }
}
