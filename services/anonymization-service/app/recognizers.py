import re
from importlib.util import find_spec

from presidio_analyzer import AnalyzerEngine, RecognizerRegistry
from presidio_analyzer.nlp_engine import SpacyNlpEngine
from presidio_analyzer.nlp_engine.ner_model_configuration import NerModelConfiguration

from app.patterns import CYRILLIC, LATIN, Span, findPatterns

MODELS = {"en": "en_core_web_sm", "ru": "ru_core_news_sm"}
NLP_TYPES = frozenset({"PERSON", "ADDRESS"})
RUSSIAN_FULL_NAME = re.compile(
    r"(?<!\w)[А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?[ \t]+[А-ЯЁ][а-яё]+"
    r"[ \t]+[А-ЯЁ][а-яё]+(?:вич|вна|ьевич|ична)\b"
)


class Detector:
    def __init__(self, analyzer: AnalyzerEngine, piiTypes: frozenset[str]) -> None:
        self._analyzer = analyzer
        self._piiTypes = piiTypes

    @classmethod
    def load(cls, piiTypes: frozenset[str]) -> "Detector":
        if any(find_spec(model) is None for model in MODELS.values()):
            raise RuntimeError("Both pinned spaCy models must be installed before startup")
        languages = list(MODELS)
        engine = SpacyNlpEngine(
            models=[{"lang_code": lang, "model_name": model} for lang, model in MODELS.items()],
            ner_model_configuration=NerModelConfiguration(
                model_to_presidio_entity_mapping={
                    "PER": "PERSON",
                    "PERSON": "PERSON",
                    "LOC": "ADDRESS",
                    "GPE": "ADDRESS",
                    "FAC": "ADDRESS",
                },
                labels_to_ignore=["O", "ORG", "DATE", "MISC"],
                low_score_entity_names=set(),
            ),
        )
        engine.load()
        registry = RecognizerRegistry(supported_languages=languages)
        registry.add_nlp_recognizer(engine)
        return cls(AnalyzerEngine(registry=registry, nlp_engine=engine, supported_languages=languages), piiTypes)

    def detect(self, text: str) -> list[Span]:
        spans = list(findPatterns(text, self._piiTypes | {"SECRET"}))
        nlpTypes = sorted(self._piiTypes & NLP_TYPES)
        if not nlpTypes:
            return spans
        if CYRILLIC.search(text):
            spans.extend(self._detectNlp(text, "ru", nlpTypes))
            if "PERSON" in nlpTypes:
                spans.extend(Span(match.start(), match.end(), "PERSON") for match in RUSSIAN_FULL_NAME.finditer(text))
        if LATIN.search(text):
            spans.extend(self._detectNlp(text, "en", nlpTypes))
        return spans

    def _detectNlp(self, text: str, language: str, categories: list[str]) -> list[Span]:
        return [
            Span(result.start, result.end, result.entity_type)
            for result in self._analyzer.analyze(
                text=text,
                language=language,
                entities=categories,
                return_decision_process=False,
            )
        ]
