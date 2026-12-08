import re
from collections.abc import Iterator
from dataclasses import dataclass

import regex

PII_TYPES = frozenset(
    {
        "PERSON",
        "PHONE",
        "EMAIL",
        "ADDRESS",
        "PASSPORT",
        "SNILS",
        "TAX_ID",
        "BANK_ACCOUNT",
        "BANK_CODE",
        "CREDIT_CARD",
        "BIRTH_DATE",
        "NATIONAL_ID",
        "IP_ADDRESS",
    }
)

SECRET_VALUE = r"""(?P<value>"(?:\\[^\r\n]|[^"\\\r\n])+"|'(?:\\[^\r\n]|[^'\\\r\n])+'|`[^`\r\n]+`|[^\s,;"'`]+)"""
SECRET_CONTEXT = (
    r"(?<![\w-])(?:password|passwd|passphrase|passcode|pwd|парол[ьяюе]|паролем|код доступа|"
    r"(?:[\w-]+[_-])?(?:(?:api|access|private|secret)[ _-]?key|"
    r"(?:(?:access|refresh|auth|id)[ _-]?)?token|client[ _-]?secret)|"
    r"(?:ключ|секрет|токен)(?:[ \t]+(?:доступа|API))?|pin(?:[ -]?code)?|пин(?:[ -]?код)?|cvv|cvc|"
    r"otp|recovery[ _-]?code|код подтверждения)"
    r"""["'`]?\s*(?:[:=]|\bis\b|\s+—\s+|\s+-\s+)\s*""" + SECRET_VALUE
)

PATTERNS = {
    "SECRET": (
        SECRET_CONTEXT,
        r"(?m)(?:^[ \t]*(?:пароль|пин(?:-код)?)|\b(?:мой|ваш|его|её)[ \t]+пароль)"
        r"[ \t]+(?![—-][ \t])" + SECRET_VALUE,
        r"\b(?:Bearer|Basic)\s+(?P<value>[A-Za-z0-9._~+/=-]+)",
        r"\b(?:sk-(?:[A-Za-z0-9_-]+-)?[A-Za-z0-9_-]{12,}|"
        r"(?:sk|rk)_(?:live|test)_[A-Za-z0-9]{12,}|gh[pousr]_[A-Za-z0-9]{20,}|"
        r"github_pat_[A-Za-z0-9_]{20,}|xox[baprs]-[A-Za-z0-9-]{10,}|"
        r"(?:AKIA|ASIA)[A-Z0-9]{16}|AIza[A-Za-z0-9_-]{35}|"
        r"eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)",
        r"-----BEGIN [A-Z ]*PRIVATE KEY-----[\s\S]*?"
        r"(?:-----END [A-Z ]*PRIVATE KEY-----|\Z)",
        r"\b[a-z][a-z0-9+.-]*://(?P<value>[^\s:/@]+:[^\s/@]+)@",
    ),
    "EMAIL": (r"(?<![\w.+-])[\w.!#$%&'*+/=?^`{|}~-]+@[\w-]+(?:\.[\w-]+)+",),
    "PHONE": (
        r"(?<![\w+])\+[ \t]*\d{1,3}(?:[ \t().-]*\d){7,14}(?!\w)",
        r"(?<!\w)(?:[78][ \t.-]*)?(?:\(\d{3}\)|\d{3})[ \t.-]+\d{3}[ \t.-]*\d{2}[ \t.-]*\d{2}(?!\w)",
        r"(?<!\w)(?:\(\d{3}\)|\d{3})[ \t.-]*\d{3}[ \t.-]+\d{4}(?!\w)",
        r"\b(?:phone|mobile|telephone|тел(?:ефон)?\.?|мобильный)\s*[:=]?\s*"
        r"(?P<value>\d(?:[ \t().-]*\d){6,14})(?!\w)",
    ),
    "PASSPORT": (
        r"(?<!\d)\d{2}[ \t-]\d{2}[ \t-]\d{6}(?!\d)",
        r"(?<!\d)\d{4}[ \t-]\d{6}(?!\d)",
        r"\b(?:паспорт\w*|passport)\s*(?:серия\s*)?(?:номер\s*|number\s*|no\.?\s*)?[:№#=]?\s*"
        r"(?P<value>[A-Z]{0,2}\d{6,10})(?!\w)",
    ),
    "SNILS": (r"(?<!\d)\d{3}[ -]\d{3}[ -]\d{3}[ -]?\d{2}(?!\d)", r"(?<!\d)\d{11}(?!\d)"),
    "TAX_ID": (r"(?<!\d)(?:\d{12}|\d{10})(?!\d)", r"\b(?:EIN|TIN)\s*[:#]?\s*(?P<value>\d{2}-\d{7})\b"),
    "BANK_ACCOUNT": (
        r"(?<!\d)\d{20}(?!\d)",
        r"\b[A-Z]{2}\d{2}(?:[ ]?[A-Z0-9]){11,30}\b",
        r"\b(?:account(?:[ \t]+number)?|(?:расч[её]тный|корреспондентский)\s+сч[её]т|сч[её]т)\s*[:№#=]\s*"
        r"(?P<value>\d{6,24})(?!\d)",
    ),
    "BANK_CODE": (r"\b(?:БИК|BIC|SWIFT|routing(?: number)?)\s*[:№#=]?\s*(?P<value>\d{9}|[A-Z0-9]{8,11})\b",),
    "CREDIT_CARD": (
        r"(?<!\d)\d{4}(?:[ -]\d{4}){3}(?:[ -]\d{3})?(?!\d)",
        r"(?<!\d)\d{13,19}(?!\d)",
        r"\b(?:card(?: number)?|(?:номер )?карт[аы])\s*[:№#=]\s*(?P<value>\d(?:[ -]?\d){12,18})\b",
    ),
    "BIRTH_DATE": (
        r"\b(?:born(?: on)?|date of birth|DOB|дата рождения|родил(?:ся|ась))\s*[:=]?\s*"
        r"(?P<value>\d{1,4}[-./]\d{1,2}[-./]\d{2,4}|"
        r"\d{1,2} [а-яё]{3,10} \d{4}|[a-z]{3,9} \d{1,2},? \d{4})\b",
    ),
    "NATIONAL_ID": (r"(?<!\d)\d{3}-\d{2}-\d{4}(?!\d)",),
    "IP_ADDRESS": (r"(?<![\d.])(?:\d{1,3}\.){3}\d{1,3}(?![\d.]\d)",),
    "ADDRESS": (
        r"\b(?:ул(?:ица)?\.?|пр(?:оспект|[-–]т)\.?|пер(?:еулок)?\.?|ш(?:оссе)?\.|"
        r"наб(?:ережная)?\.?|бульвар|площадь)\s+[\p{L}0-9-]+(?:[ \t]+[\p{L}-]+){0,4}"
        r"\s*,?\s*(?:д(?:ом)?\.?\s*)?\d+[\p{L}]?(?:/\d+)?"
        r"(?:\s*,?\s*(?:к(?:орп)?\.?|стр\.?|кв\.?|квартира)\s*\d+[\p{L}]?){0,3}",
        r"\b\d{1,6}\s+(?:[\p{L}0-9.'’\-]+[ \t]+){1,6}"
        r"(?:Street|St\.?|Avenue|Ave\.?|Road|Rd\.?|Lane|Ln\.?|Drive|Dr\.?|"
        r"Boulevard|Blvd\.?|Way|Court|Ct\.?)(?!\w)"
        r"(?:[ ,]+(?:Apt\.?|Unit|Suite|#)[ \t]*[A-Z0-9-]+)?",
    ),
}

COMPILED = {
    name: tuple(regex.compile(pattern, regex.IGNORECASE | regex.VERSION1) for pattern in patterns)
    for name, patterns in PATTERNS.items()
}


@dataclass(frozen=True, slots=True)
class Span:
    start: int
    end: int
    category: str


def findPatterns(text: str, categories: frozenset[str]) -> Iterator[Span]:
    for category in COMPILED.keys() & categories:
        for pattern in COMPILED[category]:
            for match in pattern.finditer(text, timeout=0.15):
                start, end = match.span("value" if "value" in pattern.groupindex else 0)
                if category == "SECRET" and text[start] in "\"'`" and text[end - 1] == text[start]:
                    start, end = start + 1, end - 1
                if start < end:
                    yield Span(start, end, category)


def containsSecret(text: str) -> bool:
    return next(findPatterns(text, frozenset({"SECRET"})), None) is not None


CYRILLIC = re.compile(r"[а-яё]", re.IGNORECASE)
LATIN = re.compile(r"[a-z]", re.IGNORECASE)
