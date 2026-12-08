import re
import secrets
from dataclasses import dataclass, field
from typing import Protocol

from app.errors import Problem, ServiceError
from app.patterns import Span, containsSecret
from app.schemas import Fact

PLACEHOLDER = re.compile(r"⟦PVT_[a-f0-9]{24}_[1-9][0-9]*⟧")
MARKER = re.compile(r"[⟦⟧]|P\W*V\W*T\s*_", re.IGNORECASE)


class SpanDetector(Protocol):
    def detect(self, text: str) -> list[Span]: ...


@dataclass(frozen=True, slots=True, repr=False)
class Anonymized:
    text: str
    nonce: str
    values: dict[str, str] = field(repr=False)
    blocked: frozenset[str] = field(repr=False)
    secrets: frozenset[str] = field(repr=False)
    categories: tuple[str, ...]


def findLiteral(text: str, value: str, category: str) -> list[Span]:
    spans: list[Span] = []
    start = text.find(value)
    while start != -1:
        spans.append(Span(start, start + len(value), category))
        start = text.find(value, start + 1)
    return spans


def mergeOverlaps(spans: list[Span]) -> list[Span]:
    merged: list[Span] = []
    for span in sorted(set(spans), key=lambda item: (item.start, -item.end, item.category)):
        if not merged or span.start >= merged[-1].end:
            merged.append(span)
            continue
        last = merged[-1]
        category = "SECRET" if "SECRET" in (last.category, span.category) else last.category
        merged[-1] = Span(last.start, max(last.end, span.end), category)
    return merged


def anonymize(text: str, detector: SpanDetector, protected: frozenset[str]) -> Anonymized:
    if MARKER.search(text):
        raise ServiceError(Problem.RESERVED_MARKER)
    spans = detector.detect(text)
    if any(not 0 <= span.start < span.end <= len(text) for span in spans):
        raise ValueError("Invalid detection offsets")
    secretsFound = protected | frozenset(text[span.start : span.end] for span in spans if span.category == "SECRET")
    secretsFound |= frozenset(value.rstrip(".!?") for value in secretsFound if len(value.rstrip(".!?")) >= 3)
    detected = {text[span.start : span.end]: span.category for span in spans}
    detected.update(dict.fromkeys(secretsFound, "SECRET"))
    for value, category in detected.items():
        spans.extend(findLiteral(text, value, category))
    return replaceSpans(text, mergeOverlaps(spans), secretsFound)


def replaceSpans(text: str, spans: list[Span], secretsFound: frozenset[str]) -> Anonymized:
    nonce = secrets.token_hex(12)
    tokens: dict[str, str] = {}
    blocked: set[str] = set()
    parts: list[str] = []
    offset = 0
    for span in spans:
        value = text[span.start : span.end]
        token = tokens.setdefault(value, f"⟦PVT_{nonce}_{len(tokens) + 1}⟧")
        if span.category == "SECRET":
            blocked.add(token)
        parts.extend((text[offset : span.start], token))
        offset = span.end
    parts.append(text[offset:])
    return Anonymized(
        "".join(parts),
        nonce,
        {token: value for value, token in tokens.items()},
        frozenset(blocked),
        secretsFound,
        tuple(span.category for span in spans),
    )


def restoreFacts(facts: list[Fact], redacted: Anonymized) -> list[Fact]:
    restored: dict[str, Fact] = {}
    for fact in facts:
        tokens = set(PLACEHOLDER.findall(fact.text))
        remainder = PLACEHOLDER.sub("", fact.text)
        if (
            tokens - redacted.values.keys()
            or MARKER.search(remainder)
            or redacted.nonce in remainder.lower()
            or any(ord(char) < 32 for char in fact.text)
        ):
            raise ServiceError(Problem.INVALID_LLM_RESPONSE)
        if tokens & redacted.blocked or hasSecret(remainder, redacted.secrets):
            continue
        value = PLACEHOLDER.sub(lambda match: redacted.values[match[0]], fact.text)
        if hasSecret(value, redacted.secrets):
            continue
        restored.setdefault(value, Fact(text=value))
    return list(restored.values())


def hasSecret(text: str, known: frozenset[str]) -> bool:
    return any(value in text for value in known) or containsSecret(text)
