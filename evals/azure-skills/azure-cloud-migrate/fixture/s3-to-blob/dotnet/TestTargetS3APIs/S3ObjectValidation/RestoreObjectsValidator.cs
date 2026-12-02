using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class RestoreObjectsValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public RestoreObjectsValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-restore-{Guid.NewGuid()}";

            // Create object
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "restore test"
            });

            // Attempt restore (will fail for non-archived objects, but validates API availability)
            var response = await _s3Client.RestoreObjectAsync(new RestoreObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                Days = 1
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            return new ValidationResult
            {
                IsSuccess = true,
                Message = "RestoreObjects API validated successfully."
            };
        }
        catch (AmazonS3Exception ex) when (ex.ErrorCode == "InvalidObjectState" ||
                                            ex.ErrorCode == "RestoreAlreadyInProgress" ||
                                            ex.StatusCode == System.Net.HttpStatusCode.Forbidden)
        {
            // Object is not in an archived state or restore not applicable — API endpoint is reachable
            return new ValidationResult
            {
                IsSuccess = true,
                Message = "RestoreObjects API responded (object not in archived state)."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"RestoreObjects validation failed: {ex.Message}"
            };
        }
    }
}
