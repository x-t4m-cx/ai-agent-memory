from collections.abc import Iterator
from contextlib import contextmanager

from prometheus_client import CollectorRegistry, Counter, Histogram


class Metrics:
    def __init__(self) -> None:
        self.registry = CollectorRegistry()
        self.requests = Counter(
            "anonymization_requests_total",
            "Запросы на извлечение фактов",
            registry=self.registry,
        )
        self.successes = Counter(
            "anonymization_successes_total",
            "Успешные запросы",
            registry=self.registry,
        )
        self.errors = Counter(
            "anonymization_errors_total",
            "Ошибки запросов",
            ("status",),
            registry=self.registry,
        )
        self.entities = Counter(
            "anonymization_entities_total",
            "Заменённые фрагменты",
            ("category",),
            registry=self.registry,
        )
        self.facts = Counter(
            "anonymization_facts_total",
            "Возвращённые факты",
            registry=self.registry,
        )
        self.duration = Histogram(
            "anonymization_stage_seconds",
            "Длительность этапов",
            ("stage",),
            registry=self.registry,
        )

    @contextmanager
    def stage(self, stage: str) -> Iterator[None]:
        with self.duration.labels(stage).time():
            yield
