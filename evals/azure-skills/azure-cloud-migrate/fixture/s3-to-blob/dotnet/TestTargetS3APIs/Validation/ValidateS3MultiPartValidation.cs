using Amazon.S3;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.S3MultiPartValidation;

namespace Microsoft.StorageIntelligence.AppTransformation.Validation;

public class ValidateS3MultiPartValidation
{
    private readonly List<IApiValidator> _validators;

    public ValidateS3MultiPartValidation(IAmazonS3 s3Client, string bucketName)
    {
        _validators = new List<IApiValidator>
        {
            new AbortMultipartUploadValidator(s3Client, bucketName),
            new CompleteMultipartUploadValidator(s3Client, bucketName),
            new InitiateMultipartUploadValidator(s3Client, bucketName),
            new ListPartsValidator(s3Client, bucketName),
            new ListMultipartUploadsValidator(s3Client, bucketName),
            new UploadPartValidator(s3Client, bucketName),
            new UploadPartCopyValidator(s3Client, bucketName)
        };
    }

    public async Task<bool> RunAllAsync()
    {
        Console.WriteLine("=== S3 MultiPart API Validation ===");
        Console.WriteLine();

        bool allPassed = true;

        foreach (var validator in _validators)
        {
            string apiName = validator.GetType().Name.Replace("Validator", "");
            var result = await validator.ValidateAsync();

            if (result.IsSuccess)
            {
                Console.WriteLine($"  [{apiName}] SUCCESS");
            }
            else
            {
                Console.WriteLine($"  [{apiName}] FAIL - {result.Message}");
                allPassed = false;
            }
        }

        Console.WriteLine();
        return allPassed;
    }
}
