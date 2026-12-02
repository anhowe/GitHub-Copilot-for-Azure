package s3app.testtargets3apis.interfaces;

import s3app.testtargets3apis.validation.ValidationResult;

public interface IApiValidator {
    String getCategoryName();
    ValidationResult validate();
}
