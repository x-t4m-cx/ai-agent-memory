from typing import Annotated, Literal
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, StringConstraints, field_validator

MAX_CONTENT_LENGTH = 12_000
MAX_REQUEST_BYTES = 80_000
MAX_LLM_RESPONSE_BYTES = 128_000


class Contract(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True, hide_input_in_errors=True)


class ExtractRequest(Contract):
    projectId: UUID
    sessionId: UUID
    messageId: UUID
    role: Literal["USER", "ASSISTANT", "AGENT"]
    content: Annotated[str, StringConstraints(min_length=1, max_length=MAX_CONTENT_LENGTH)]

    @field_validator("content")
    @classmethod
    def validateContent(cls, content: str) -> str:
        if not content.strip() or any(
            (ord(char) < 32 and char not in "\r\n\t") or 0xD800 <= ord(char) <= 0xDFFF for char in content
        ):
            raise ValueError("Content must be nonblank text")
        return content


class Fact(Contract):
    text: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=2400)]


class LlmFacts(Contract):
    facts: Annotated[list[Fact], Field(max_length=32)]


class ExtractResponse(Contract):
    messageId: UUID
    facts: list[Fact]
