import hmac
from typing import Annotated

from fastapi import APIRouter, Depends, Header, Request, Response
from prometheus_client import CONTENT_TYPE_LATEST, generate_latest
from pydantic import ValidationError

from app.errors import Problem, ServiceError
from app.schemas import MAX_REQUEST_BYTES, ExtractRequest, ExtractResponse

EXTRACT_PATH = "/internal/v1/facts/extract"
router = APIRouter()


async def requireKey(
    request: Request,
    supplied: Annotated[str | None, Header(alias="X-Internal-Api-Key")] = None,
) -> None:
    expected = request.app.state.internalKey
    if expected is None or not supplied or not hmac.compare_digest(supplied.encode("utf-8"), expected):
        raise ServiceError(Problem.UNAUTHORIZED)


async def readRequest(request: Request) -> ExtractRequest:
    if request.headers.get("content-type", "").split(";", 1)[0].strip().lower() != "application/json":
        raise ServiceError(Problem.UNSUPPORTED_MEDIA)
    body = bytearray()
    async for chunk in request.stream():
        if len(body) + len(chunk) > MAX_REQUEST_BYTES:
            raise ServiceError(Problem.PAYLOAD_TOO_LARGE)
        body.extend(chunk)
    try:
        return ExtractRequest.model_validate_json(body)
    except ValidationError:
        raise ServiceError(Problem.INVALID_REQUEST) from None


@router.post(EXTRACT_PATH, response_model=ExtractResponse, dependencies=[Depends(requireKey)])
async def extractFacts(request: Request) -> ExtractResponse:
    payload = await readRequest(request)
    service = request.app.state.service
    if service is None:
        raise ServiceError(Problem.NOT_READY)
    response: ExtractResponse = await service.extract(payload)
    return response


@router.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok"}


@router.get("/ready")
async def ready(request: Request) -> dict[str, str]:
    if request.app.state.service is None:
        raise ServiceError(Problem.NOT_READY)
    return {"status": "ready"}


@router.get("/metrics", dependencies=[Depends(requireKey)])
async def metrics(request: Request) -> Response:
    return Response(generate_latest(request.app.state.metrics.registry), media_type=CONTENT_TYPE_LATEST)
