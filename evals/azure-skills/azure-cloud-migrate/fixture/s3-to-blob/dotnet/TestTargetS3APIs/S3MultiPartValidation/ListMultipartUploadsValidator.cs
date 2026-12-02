using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3MultiPartValidation;

public class ListMultipartUploadsValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public ListMultipartUploadsValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 MultiPart";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-listuploads-{Guid.NewGuid()}";

            // Initiate multipart upload
            var initResponse = await _s3Client.InitiateMultipartUploadAsync(new InitiateMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // List multipart uploads
            var response = await _s3Client.ListMultipartUploadsAsync(new ListMultipartUploadsRequest
            {
                BucketName = _bucketName,
                Prefix = key
            });

            // Cleanup
            await _s3Client.AbortMultipartUploadAsync(new AbortMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId
            });

            bool found = response.MultipartUploads.Any(u => u.Key == key);
            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK && found,
                Message = found
                    ? "ListMultipartUploads API validated successfully."
                    : "ListMultipartUploads API did not return expected upload."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"ListMultipartUploads validation failed: {ex.Message}"
            };
        }
    }
}
