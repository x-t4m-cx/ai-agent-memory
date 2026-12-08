from enum import Enum


class Problem(Enum):
    UNAUTHORIZED = (401, "unauthorized", "Unauthorized")
    INVALID_REQUEST = (422, "invalid-request", "Invalid request")
    UNSUPPORTED_MEDIA = (415, "unsupported-media", "Expected application/json")
    PAYLOAD_TOO_LARGE = (413, "payload-too-large", "Request body too large")
    RESERVED_MARKER = (422, "reserved-placeholder", "Message contains reserved placeholder syntax")
    ANONYMIZATION_FAILED = (500, "anonymization-failed", "Anonymization failed")
    LLM_UNAVAILABLE = (502, "llm-unavailable", "Language model request failed")
    LLM_TIMEOUT = (504, "llm-timeout", "Language model timed out")
    INVALID_LLM_RESPONSE = (502, "invalid-llm-response", "Language model returned an invalid response")
    INTERNAL_ERROR = (500, "internal-error", "Internal server error")
    NOT_READY = (503, "not-ready", "Service is not ready")


class ServiceError(Exception):
    def __init__(self, problem: Problem) -> None:
        super().__init__(problem.value[1])
        self.problem = problem
