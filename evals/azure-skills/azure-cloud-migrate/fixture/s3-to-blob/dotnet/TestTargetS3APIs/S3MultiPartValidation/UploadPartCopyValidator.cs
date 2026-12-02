using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3MultiPartValidation;

public class UploadPartCopyValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public UploadPartCopyValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 MultiPart";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string sourceKey = $"test-uploadpartcopy-source-{Guid.NewGuid()}";
            string destKey = $"test-uploadpartcopy-dest-{Guid.NewGuid()}";

            // Create a source object (must be at least 5 MB for copy part)
            byte[] sourceData = new byte[5 * 1024 * 1024]; // 5 MB
            Array.Fill(sourceData, (byte)'D');

            using var sourceStream = new MemoryStream(sourceData);
            await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = sourceKey,
                InputStream = sourceStream
            });

            // Initiate multipart upload for destination
            var initResponse = await _s3Client.InitiateMultipartUploadAsync(new InitiateMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = destKey
            });

            // Upload part copy
            var copyResponse = await _s3Client.CopyPartAsync(new CopyPartRequest
            {
                SourceBucket = _bucketName,
                SourceKey = sourceKey,
                DestinationBucket = _bucketName,
                DestinationKey = destKey,
                UploadId = initResponse.UploadId,
                PartNumber = 1,
                FirstByte = 0,
                LastByte = sourceData.Length - 1
            });

            // Complete multipart upload with the copied part
            await _s3Client.CompleteMultipartUploadAsync(new CompleteMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = destKey,
                UploadId = initResponse.UploadId,
                PartETags = new List<PartETag>
                {
                    new PartETag(1, copyResponse.ETag)
                }
            });

            // Verify the destination object matches the source
            var getResponse = await _s3Client.GetObjectAsync(_bucketName, destKey);
            using var responseStream = new MemoryStream();
            await getResponse.ResponseStream.CopyToAsync(responseStream);
            byte[] destData = responseStream.ToArray();

            bool contentMatches = destData.Length == sourceData.Length
                && destData.All(b => b == (byte)'D');

            // Cleanup
            await _s3Client.DeleteObjectAsync(_bucketName, sourceKey);
            await _s3Client.DeleteObjectAsync(_bucketName, destKey);

            return new ValidationResult
            {
                IsSuccess = copyResponse.HttpStatusCode == System.Net.HttpStatusCode.OK && contentMatches,
                Message = contentMatches
                    ? "UploadPartCopy API validated successfully."
                    : $"UploadPartCopy content mismatch: expected {sourceData.Length} bytes, got {destData.Length} bytes."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"UploadPartCopy validation failed: {ex.Message}"
            };
        }
    }
}
