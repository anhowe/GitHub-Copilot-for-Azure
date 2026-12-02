class ValidationResult:
    def __init__(self, is_success: bool = False, message: str = ""):
        self.is_success = is_success
        self.message = message
