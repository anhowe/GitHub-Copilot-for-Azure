from abc import ABC, abstractmethod

from validation.validation_result import ValidationResult


class IApiValidator(ABC):
    @property
    @abstractmethod
    def category_name(self) -> str: ...

    @abstractmethod
    def validate(self) -> ValidationResult: ...
