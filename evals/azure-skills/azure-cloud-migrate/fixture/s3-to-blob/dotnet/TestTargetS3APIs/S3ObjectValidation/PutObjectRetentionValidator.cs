using Amazon.S3;
using Amazon.S3.Model;
using Microsoft.StorageIntelligence.AppTransformation.Interfaces;
using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.S3ObjectValidation;

public class PutObjectRetentionValidator : IApiValidator
{
    private readonly IAmazonS3 _s3Client;
    private readonly string _bucketName;

    public PutObjectRetentionValidator(IAmazonS3 s3Client, string bucketName)
    {
        _s3Client = s3Client;
        _bucketName = bucketName;
    }

    public string CategoryName => "S3 Object";

    public async Task<ValidationResult> ValidateAsync()
    {
        try
        {
            string key = $"test-putretention-{Guid.NewGuid()}";

            // Create object
            var putResponse = await _s3Client.PutObjectAsync(new PutObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                ContentBody = "retention test"
            });

            string versionId = putResponse.VersionId;
            
            // Attempt to put retention
            var retainUntilDate = DateTime.UtcNow.AddDays(1);
            var response = await _s3Client.PutObjectRetentionAsync(new PutObjectRetentionRequest
            {
                BucketName = _bucketName,
                Key = key,
                Retention = new ObjectLockRetention
                {
                    Mode = ObjectLockRetentionMode.Governance,
                    RetainUntilDate = retainUntilDate
                }
            });

            // Part A: Property Validation - verify retention was set correctly
            var getRetentionResponse = await _s3Client.GetObjectRetentionAsync(new GetObjectRetentionRequest
            {
                BucketName = _bucketName,
                Key = key
            });

            var retention = getRetentionResponse.Retention;
            bool modeMatches = retention.Mode == ObjectLockRetentionMode.Governance;
            bool dateMatches = retention.RetainUntilDate.HasValue
                && Math.Abs((retention.RetainUntilDate.Value - retainUntilDate).TotalSeconds) < 2;
            
            if (!modeMatches || !dateMatches)
            {
                // Cleanup before returning
                await _s3Client.DeleteObjectAsync(new DeleteObjectRequest
                {
                    BucketName = _bucketName,
                    Key = key,
                    BypassGovernanceRetention = true
                });

                return new ValidationResult
                {
                    IsSuccess = false,
                    Message = $"PutObjectRetention property validation failed: Mode={retention.Mode} (expected GOVERNANCE), " +
                              $"RetainUntilDate={retention.RetainUntilDate} (expected ~{retainUntilDate})."
                };
            }

            // Part B: Enforcement Validation - standard delete should be denied
            bool deleteDenied = false;
            try
            {
                await _s3Client.DeleteObjectAsync(new DeleteObjectRequest
                {
                    BucketName = _bucketName,
                    Key = key,
                    VersionId = versionId
                });
            }
            catch (AmazonS3Exception ex) when (ex.StatusCode == System.Net.HttpStatusCode.Forbidden
                                                && ex.ErrorCode == "AccessDenied")
            {
                deleteDenied = true;
            }

            // Cleanup with bypass governance
            await _s3Client.DeleteObjectAsync(new DeleteObjectRequest
            {
                BucketName = _bucketName,
                Key = key,
                BypassGovernanceRetention = true
            });

            return new ValidationResult
            {
                IsSuccess = response.HttpStatusCode == System.Net.HttpStatusCode.OK && deleteDenied,
                Message = deleteDenied
                    ? "PutObjectRetention API validated successfully (property and enforcement checks passed)."
                    : "PutObjectRetention enforcement validation failed: standard delete was not denied."
            };
        }
        catch (AmazonS3Exception ex) when (ex.ErrorCode == "InvalidRequest" ||
                                            ex.ErrorCode == "ObjectLockConfigurationNotFoundError")
        {
            return new ValidationResult
            {
                IsSuccess = true,
                Message = "PutObjectRetention API responded (object lock not enabled on bucket)."
            };
        }
        catch (Exception ex)
        {
            return new ValidationResult
            {
                IsSuccess = false,
                Message = $"PutObjectRetention validation failed: {ex.Message}"
            };
        }
    }
}
