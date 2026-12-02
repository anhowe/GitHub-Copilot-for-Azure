using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3MultiPartValidation;

public class UploadPartValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public UploadPartValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 MultiPart";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-uploadpart-{Guid.NewGuid()}";

            // Initiate multipart upload
            var initResponse = await _s3Client.InitiateMultipartUploadAsync(new InitiateMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            // Upload a part
            byte[] partData = new byte[5 * 1024 * 1024]; // 5 MB
            Array.Fill(partData, (byte)'C');

            using var partStream = new MemoryStream(partData);
            var response = await _s3Client.UploadPartAsync(new UploadPartRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId,
                PartNumber = 1,
                InputStream = partStream
            });

            // Verify the uploaded part via ListParts
            var listPartsResponse = await _s3Client.ListPartsAsync(new ListPartsRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId
            });

            bool partFound = listPartsResponse.Parts.Count == 1
                && listPartsResponse.Parts[0].PartNumber == 1
                && listPartsResponse.Parts[0].Size == partData.Length
                && listPartsResponse.Parts[0].ETag == response.ETag;

            // Cleanup
            await _s3Client.AbortMultipartUploadAsync(new AbortMultipartUploadRequest
            {
                BucketName = _bucketName,
                Key = key,
                UploadId = initResponse.UploadId
            });

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK && partFound,
                Message = partFound
                    ? "UploadPart API validated successfully."
                    : $"UploadPart verification failed: expected 1 part with size {partData.Length}, " +
                      $"got {listPartsResponse.Parts.Count} part(s)."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"UploadPart validation failed: {ex.Message}"
            };
        }
    }
}
