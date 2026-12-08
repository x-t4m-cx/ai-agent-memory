import pytest
from pydantic import ValidationError

from app.anonymization import PLACEHOLDER, anonymize, restoreFacts
from app.config import Settings
from app.errors import Problem, ServiceError
from app.patterns import PII_TYPES, Span, findPatterns
from app.recognizers import Detector
from app.schemas import Fact


class RegexDetector:
    def detect(self, text: str) -> list[Span]:
        return list(findPatterns(text, PII_TYPES | {"SECRET"}))


@pytest.mark.parametrize(
    ("text", "raw", "category"),
    [
        ("почта user@example.org", "user@example.org", "EMAIL"),
        ("Мобильный: +7 (999) 123-45-67", "+7 (999) 123-45-67", "PHONE"),
        ("phone 415-555-2671", "415-555-2671", "PHONE"),
        ("паспорт 45 00 123456", "45 00 123456", "PASSPORT"),
        ("Passport: AB1234567", "AB1234567", "PASSPORT"),
        ("СНИЛС 112-233-445 95", "112-233-445 95", "SNILS"),
        ("ИНН 7707083893", "7707083893", "TAX_ID"),
        ("счёт 40817810099910004312", "40817810099910004312", "BANK_ACCOUNT"),
        ("IBAN DE89370400440532013000", "DE89370400440532013000", "BANK_ACCOUNT"),
        ("БИК 044525225", "044525225", "BANK_CODE"),
        ("Card number: 4242 4242 4242 4242", "4242 4242 4242 4242", "CREDIT_CARD"),
        ("родился 12.06.1990", "12.06.1990", "BIRTH_DATE"),
        ("SSN 123-45-6789", "123-45-6789", "NATIONAL_ID"),
        ("IP 192.0.2.10", "192.0.2.10", "IP_ADDRESS"),
        ("ул. Ленина, д. 10, кв. 21", "ул. Ленина, д. 10, кв. 21", "ADDRESS"),
        ("123 Main St., Apt 5", "123 Main St., Apt 5", "ADDRESS"),
        ('Password: "two words!"', "two words!", "SECRET"),
        ("Пароль — secret!word", "secret!word", "SECRET"),
        ("Запомни мой пароль qwerty42.", "qwerty42", "SECRET"),
        (r'password: "abc\"more"', r"abc\"more", "SECRET"),
        ("Authorization: Bearer abc.xyz.123", "abc.xyz.123", "SECRET"),
        ("OPENAI_API_KEY=sample-integration-key", "sample-integration-key", "SECRET"),
        ("token: abc.z19", "abc.z19", "SECRET"),
        ("https://login:sample-password@example.org", "login:sample-password", "SECRET"),
        ("-----BEGIN PRIVATE KEY-----\nopaque", "opaque", "SECRET"),
    ],
)
def testPatterns(text, raw, category):
    spans = list(findPatterns(text, PII_TYPES | {"SECRET"}))
    assert any(span.category == category and raw in text[span.start : span.end] for span in spans)
    result = anonymize(text, RegexDetector(), frozenset())
    assert raw not in result.text
    if category == "SECRET":
        assert result.blocked


def testRepeatedValuesAndExactRestoration():
    result = anonymize("a@b.test, c@d.test, a@b.test", RegexDetector(), frozenset())
    first, second, third = PLACEHOLDER.findall(result.text)
    assert first == third and first != second
    assert restoreFacts([Fact(text=f"I prefer {first}, not {second}.")], result) == [
        Fact(text="I prefer a@b.test, not c@d.test."),
    ]


def testOverlappingSpansAndSecretsRepeatedWithoutLabel():
    raw = "select@example.org"
    result = anonymize(f'password: "{raw}"\nRepeat {raw}.', RegexDetector(), frozenset())
    tokens = PLACEHOLDER.findall(result.text)
    assert len(tokens) == 2 and tokens[0] == tokens[1]
    assert raw not in result.text
    assert restoreFacts([Fact(text=f"Credential is {tokens[0]}"), Fact(text=f"{raw} is my favorite.")], result) == []


def testPartiallyOverlappingSpans():
    class Overlaps:
        def detect(self, text):
            return [Span(0, 5, "PERSON"), Span(3, 8, "SECRET"), Span(7, 10, "EMAIL")]

    result = anonymize("abcdefghij", Overlaps(), frozenset())
    assert result.text in result.blocked
    assert result.values[result.text] == "abcdefghij"


def testConfiguredCategoriesAndSecrets():
    detector = Detector(None, frozenset())
    result = anonymize("Email a@b.test. password: true-secret.", detector, frozenset())
    assert "a@b.test" in result.text
    assert "true-secret" not in result.text


def testReservedMarker():
    with pytest.raises(ServiceError) as error:
        anonymize("literal ⟦PVT_fake_5⟧", RegexDetector(), frozenset())
    assert error.value.problem is Problem.RESERVED_MARKER


def testSettingsFromEnvironment(monkeypatch):
    monkeypatch.setenv("ANONYMIZATION_INTERNAL_API_KEY", "example-abcdefgh123456789")
    monkeypatch.setenv("ANONYMIZATION_LLM_API_KEY", "fixture-provider")
    monkeypatch.setenv("ANONYMIZATION_LLM_MODEL", "fake")
    monkeypatch.setenv("ANONYMIZATION_LLM_URL", "https://llm.example.test/v1/chat/completions")
    monkeypatch.setenv("ANONYMIZATION_PII_TYPES", '["PERSON"]')
    assert Settings().piiTypes == {"PERSON"}
    monkeypatch.setenv("ANONYMIZATION_PII_TYPES", '["TYPO"]')
    with pytest.raises(ValidationError):
        Settings()
    monkeypatch.setenv("ANONYMIZATION_PII_TYPES", "[]")
    monkeypatch.setenv("ANONYMIZATION_LLM_URL", "http://llm.example.test")
    with pytest.raises(ValidationError):
        Settings()
    monkeypatch.setenv("ANONYMIZATION_LLM_URL", "http://localhost:9000")
    monkeypatch.setenv("ANONYMIZATION_LLM_API_KEY", "invalid key")
    with pytest.raises(ValidationError):
        Settings()
