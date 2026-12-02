package s3app.testtargets3apis.validation;

public class ValidationResult {
    private boolean isSuccess;
    private String message;

    public ValidationResult() {
        this.message = "";
    }

    public ValidationResult(boolean isSuccess, String message) {
        this.isSuccess = isSuccess;
        this.message = message;
    }

    public boolean isSuccess() {
        return isSuccess;
    }

    public void setSuccess(boolean success) {
        isSuccess = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
