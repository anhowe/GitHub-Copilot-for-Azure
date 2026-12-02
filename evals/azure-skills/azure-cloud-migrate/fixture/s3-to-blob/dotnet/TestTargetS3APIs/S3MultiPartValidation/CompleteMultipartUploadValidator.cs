using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3MultiPartValidation;

public class CompleteMultipartUploadValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public CompleteMultipartUploadValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 MultiPart";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-complete-multipart-{Guid.NewGuid()}";

            // Initiate multipart upload
            var initResponse = await _s3Client.InitiateMultipartUploadAsync(new InitiateMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // Upload 3 parts in parallel (minimum 5 MB for non-last parts)
            var uploadTasks = Enumerable.Range(1, 3).Select(async partNumber =>
            {
                byte[] partData = new byte[5 * 1024 * 1024]; // 5 MB
                Array.Fill(partData, (byte)('A' + partNumber - 1));
                using var partStream = new MemoryStream(partData);
                var uploadPartResponse = await _s3Client.UploadPartAsync(new UploadPartRequest
                {
                    BucketName = _bucketName,
                    Key = key,
                    UploadId = initResponse.UploadId,
                    PartNumber = partNumber,
                    InputStream = partStream
                });
                return new PartETag(partNumber, uploadPartResponse.ETag);
            }).ToList();

            var partETags = (await Task.WhenAll(uploadTasks)).ToList();

            // Complete multipart upload
            var response = await _s3Client.CompleteMultipartUploadAsync(new CompleteMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId,
                PartETags = partETags
            });

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, key);

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK,
                Message = "CompleteMultipartUpload API validated successfully."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"CompleteMultipartUpload validation failed: {ex.Message}"
            };
        }
    }
}
