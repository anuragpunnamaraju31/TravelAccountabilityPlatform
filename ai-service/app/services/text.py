"""Small deterministic text helpers shared by the local embedder, RAG and recommender."""

from __future__ import annotations

import re

_WORD = re.compile(r"[a-z0-9]+")

STOPWORDS = frozenset(
    """a about above after again all also am an and any are as at be because been before being below
    between both but by can could did do does doing down during each few for from further had has have
    having he her here hers him his how i if in into is it its just me more most my no nor not of off on
    once only or other our out over own same she should so some such than that the their them then there
    these they this those through to too under until up us very was we were what when where which while
    who whom why will with would you your yours tell please need needs want wants get got know""".split()
)


def stem(word: str) -> str:
    """Very light suffix stripping; only needs to be consistent, not linguistically correct."""
    if len(word) > 4 and word.endswith("ies"):
        return word[:-3] + "y"
    for suffix in ("ings", "ing", "ed", "es"):
        if len(word) > len(suffix) + 3 and word.endswith(suffix):
            base = word[: -len(suffix)]
            if suffix in ("ing", "ings", "ed") and len(base) > 3 and base[-1] == base[-2] and base[-1] not in "aeiouls":
                base = base[:-1]  # planning -> plan
            elif suffix in ("ing", "ings", "ed") and base.endswith("ll") and len(base) > 5:
                base = base[:-1]  # travelling -> travel
            return base
    if len(word) > 3 and word.endswith("s") and not word.endswith(("ss", "us")):
        return word[:-1]
    return word


def tokenize(text: str) -> list[str]:
    """Lower-cased, stop-word-free, stemmed tokens."""
    return [stem(w) for w in _WORD.findall(text.lower()) if w not in STOPWORDS and len(w) > 1]


def term_set(text: str) -> frozenset[str]:
    return frozenset(tokenize(text))


_MARKDOWN = re.compile(r"[*_`#>]+")


def clean_markdown(text: str) -> str:
    return re.sub(r"\s+", " ", _MARKDOWN.sub("", text)).strip()


def split_units(text: str) -> list[str]:
    """Split text into bullet lines and sentences for extractive answering."""
    units: list[str] = []
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        line = clean_markdown(line.lstrip("-*0123456789. ").strip())
        for sentence in re.split(r"(?<=[.!?])\s+", line):
            sentence = sentence.strip()
            if len(sentence) > 15:
                units.append(sentence)
    return units
