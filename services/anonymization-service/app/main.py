import logging
from collections.abc import AsyncIterator, Awaitable, Callable
from contextlib import asynccontextmanager

import httpx
from anyio import to_thread
from fastapi import FastAPI, Request, Response
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.requests import ClientDisconnect

from app.anonymization import SpanDetector
from app.api import EXTRACT_PATH, router
from app.config import Settings
from app.errors import Problem, ServiceError
from app.llm import ChatCompletionsClient
from app.metrics import Metrics
from app.recognizers import Detector
from app.service import FactService

LOGGER = logging.getLogger(__name__)


def problemResponse(problem: Problem) -> JSONResponse:
    status, code, title = problem.value
    return JSONResponse(
        {"type": "about:blank", "title": title, "status": status, "code": code},
        status_code=status,
        media_type="application/problem+json",
    )


def createApp(
    settings: Settings | None = None,
    detector: SpanDetector | None = None,
    transport: httpx.AsyncBaseTransport | None = None,
) -> FastAPI:
    metrics = Metrics()

    @asynccontextmanager
    async def lifespan(app: FastAPI) -> AsyncIterator[None]:
        config = settings if settings is not None else Settings()
        localDetector = detector if detector is not None else await to_thread.run_sync(Detector.load, config.piiTypes)
        key = config.internalApiKey.get_secret_value()
        app.state.internalKey = key.encode()
        timeout = httpx.Timeout(config.llmAttemptTimeout, connect=config.llmConnectTimeout)
        async with httpx.AsyncClient(timeout=timeout, trust_env=False, transport=transport) as client:
            app.state.service = FactService(
                localDetector,
                ChatCompletionsClient(client, config),
                metrics,
                frozenset({key, config.llmApiKey.get_secret_value()}),
                config.nlpWorkers,
            )
            try:
                yield
            finally:
                app.state.service = None

    app = FastAPI(title="Anonymization Service", lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)
    app.state.service = None
    app.state.internalKey = None
    app.state.metrics = metrics
    app.include_router(router)

    @app.exception_handler(ServiceError)
    async def handleServiceError(request: Request, error: ServiceError) -> Response:
        return problemResponse(error.problem)

    @app.exception_handler(RequestValidationError)
    @app.exception_handler(ClientDisconnect)
    async def handleInvalidRequest(request: Request, error: Exception) -> Response:
        return problemResponse(Problem.INVALID_REQUEST)

    @app.middleware("http")
    async def observeRequest(request: Request, callNext: Callable[[Request], Awaitable[Response]]) -> Response:
        isExtraction = request.method == "POST" and request.url.path == EXTRACT_PATH
        if isExtraction:
            metrics.requests.inc()
        try:
            if isExtraction:
                with metrics.stage("request"):
                    response = await callNext(request)
            else:
                response = await callNext(request)
        except Exception:
            LOGGER.error("Ошибка обработки запроса")
            response = problemResponse(Problem.INTERNAL_ERROR)
        if isExtraction:
            if response.status_code < 400:
                metrics.successes.inc()
            else:
                metrics.errors.labels(str(response.status_code)).inc()
        return response

    return app


app = createApp()
