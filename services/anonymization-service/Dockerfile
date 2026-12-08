FROM python:3.12.10-slim-bookworm AS base

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PIP_DISABLE_PIP_VERSION_CHECK=1
WORKDIR /app

COPY requirements.txt requirements-models.txt ./
RUN pip install --no-cache-dir -r requirements.txt -r requirements-models.txt && pip check

COPY app ./app

FROM base AS test
COPY requirements-test.txt pyproject.toml ./
RUN pip install --no-cache-dir -r requirements-test.txt
COPY tests ./tests
RUN ruff check && ruff format --check && \
    python -m pytest --cov=app --cov-report=term-missing --cov-fail-under=90

FROM base AS runtime
RUN useradd --uid 10001 --no-create-home anonymization
USER 10001

EXPOSE 8000
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=3 \
    CMD ["python", "-c", "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/ready', timeout=2).close()"]
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--no-access-log"]
