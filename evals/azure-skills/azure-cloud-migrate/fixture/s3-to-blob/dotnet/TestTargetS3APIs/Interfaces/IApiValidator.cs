using Microsoft.StorageIntelligence.AppTransformation.Validation;

namespace Microsoft.StorageIntelligence.AppTransformation.Interfaces;

public interface IApiValidator
{
    string CategoryName { get; }
    Task<ValidationResult> ValidateAsync();
}
