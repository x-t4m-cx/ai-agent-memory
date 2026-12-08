from anyio import CapacityLimiter, to_thread

from app.anonymization import SpanDetector, anonymize, restoreFacts
from app.errors import Problem, ServiceError
from app.llm import LlmClient
from app.metrics import Metrics
from app.schemas import ExtractRequest, ExtractResponse


class FactService:
    def __init__(
        self,
        detector: SpanDetector,
        llm: LlmClient,
        metrics: Metrics,
        protected: frozenset[str],
        workers: int,
    ) -> None:
        self._detector = detector
        self._llm = llm
        self._metrics = metrics
        self._protected = protected
        self._limiter = CapacityLimiter(workers)

    async def extract(self, request: ExtractRequest) -> ExtractResponse:
        with self._metrics.stage("anonymization"):
            try:
                redacted = await to_thread.run_sync(
                    anonymize,
                    request.content,
                    self._detector,
                    self._protected,
                    limiter=self._limiter,
                )
            except ServiceError:
                raise
            except Exception:
                raise ServiceError(Problem.ANONYMIZATION_FAILED) from None
        for category in redacted.categories:
            self._metrics.entities.labels(category).inc()
        with self._metrics.stage("llm"):
            result = await self._llm.extract(redacted.text, request.role)
        with self._metrics.stage("restoration"):
            try:
                facts = await to_thread.run_sync(restoreFacts, result.facts, redacted, limiter=self._limiter)
            except (ValueError, TimeoutError):
                raise ServiceError(Problem.INVALID_LLM_RESPONSE) from None
        self._metrics.facts.inc(len(facts))
        return ExtractResponse(messageId=request.messageId, facts=facts)
