using Amazon.S3;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

namespace Microsoft.StorageIntelligence.AppTransformation.Validation;

public class ValidateS3ObjectValidation
{
    private readonly List<IApiValidator> _validators;

    public ValidateS3ObjectValidation(IAmazonS3 s3Client, string bucketName)
    {
        _validators = new List<IApiValidator>
        {
            new CopyObjectValidator(s3Client, bucketName),
            new DeleteObjectValidator(s3Client, bucketName),
            new DeleteObjectTaggingValidator(s3Client, bucketName),
            new DeleteObjectsValidator(s3Client, bucketName),
            new GetObjectValidator(s3Client, bucketName),
            new GetObjectAttributesValidator(s3Client, bucketName),
            new GetObjectRetentionValidator(s3Client, bucketName),
            new GetObjectTaggingValidator(s3Client, bucketName),
            new GetObjectLegalHoldValidator(s3Client, bucketName),
            new HeadObjectValidator(s3Client, bucketName),
            new ListObjectsV2Validator(s3Client, bucketName),
            new ListObjectVersionsValidator(s3Client, bucketName),
            new PostObjectValidator(s3Client, bucketName),
            new PutObjectValidator(s3Client, bucketName),
            new PutObjectRetentionValidator(s3Client, bucketName),
            new RestoreObjectsValidator(s3Client, bucketName),
            new PutObjectTaggingValidator(s3Client, bucketName)
        };
    }

    public async Task<bool> RunAllAsync()
    {
        Console.WriteLine("=== S3 Object API Validation ===");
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
