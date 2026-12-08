import re
from urllib.parse import urlsplit

from pydantic import Field, SecretStr, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

from app.patterns import PII_TYPES


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        alias_generator=lambda name: "ANONYMIZATION_" + re.sub(r"(?<!^)(?=[A-Z])", "_", name).upper(),
        populate_by_name=True,
        env_ignore_empty=True,
        hide_input_in_errors=True,
        frozen=True,
    )

    internalApiKey: SecretStr = Field(min_length=24)
    llmApiKey: SecretStr = Field(min_length=1)
    llmUrl: str
    llmModel: str = Field(min_length=1, max_length=200)
    llmConnectTimeout: float = Field(default=3, gt=0, le=60)
    llmAttemptTimeout: float = Field(default=15, gt=0, le=120)
    llmRetries: int = Field(default=1, ge=0, le=4)
    llmTemperature: float = Field(default=0, ge=0, le=2)
    llmMaxTokens: int = Field(default=1200, ge=32, le=8192)
    nlpWorkers: int = Field(default=4, ge=1, le=32)
    piiTypes: frozenset[str] = PII_TYPES

    @field_validator("piiTypes")
    @classmethod
    def validateTypes(cls, value: frozenset[str]) -> frozenset[str]:
        if not value <= PII_TYPES:
            raise ValueError("Unsupported PII category")
        return value

    @field_validator("llmUrl")
    @classmethod
    def validateUrl(cls, value: str) -> str:
        url = urlsplit(value)
        loopback = url.hostname in ("localhost", "127.0.0.1", "::1")
        if (
            not url.hostname
            or url.username is not None
            or url.password is not None
            or url.query
            or url.fragment
            or not (url.scheme == "https" or (url.scheme == "http" and loopback))
        ):
            raise ValueError("HTTPS endpoint required (HTTP allowed on loopback)")
        return value

    @field_validator("internalApiKey", "llmApiKey")
    @classmethod
    def validateKey(cls, value: SecretStr) -> SecretStr:
        key = value.get_secret_value()
        if not key.isascii() or not all(33 <= ord(char) <= 126 for char in key):
            raise ValueError("Key must contain printable ASCII characters without spaces")
        return value
