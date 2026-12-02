using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3MultiPartValidation;

public class ListPartsValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public ListPartsValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 MultiPart";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-listparts-{Guid.NewGuid()}";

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
                await _s3Client.UploadPartAsync(new UploadPartRequest
                {
                    BucketName = _bucketName,
                    Key = key,
                    UploadId = initResponse.UploadId,
                    PartNumber = partNumber,
                    InputStream = partStream
                });
            }).ToList();

            await Task.WhenAll(uploadTasks);

            // List parts
            var response = await _s3Client.ListPartsAsync(new ListPartsRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId
            });

            // Cleanup
            await _s3Client.AbortMultipartUploadAsync(new AbortMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId
            });

            bool hasExpectedParts = response.Parts.Count == 3;
            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK && hasExpectedParts,
                Message = hasExpectedParts
                    ? "ListParts API validated successfully with 3 parts."
                    : $"ListParts API returned {response.Parts.Count} parts instead of 3."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"ListParts validation failed: {ex.Message}"
            };
        }
    }
}
