"""Cleans reference texts: links, internal remarks and words that do not belong into a public documentation."""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
RULES = os.path.join(HERE, 'private', 'source-rules.json')
if not os.path.exists(RULES):
    sys.exit(f'{RULES} is missing. It belongs to the reference and is not published, see README.md.')
with open(RULES, encoding='utf-8') as f:
    _rules = json.load(f)

# Words that must not appear in a generated file. The generator stops when one is left.
FORBIDDEN = re.compile(_rules['forbidden'], re.I)
# Sentences that are only internal remarks
DROP_SENTENCE = re.compile(_rules['drop'], re.I)
# Remarks in parentheses: they go, the sentence around them stays
PARENTHESIS = re.compile(_rules['parenthesis'], re.I)
REPLACE = [tuple(r) for r in _rules['replace']]


def sentences(text):
    """Splits at sentence ends, but not inside parentheses, code or after common abbreviations."""
    parts, start, depth, code = [], 0, 0, False
    for i, c in enumerate(text):
        if c == '`':
            code = not code
        elif c == '(' and not code:
            depth += 1
        elif c == ')' and not code and depth:
            depth -= 1
        elif c in '.!?' and not code and not depth and i + 2 < len(text) and text[i + 1] == ' ' \
                and (text[i + 2].isupper() or text[i + 2] in '`<*') \
                and not re.search(r'(?:e\.g|i\.e|cf|vs|approx|incl|etc|No)\.$', text[start:i + 1]):
            parts.append(text[start:i + 1].strip())
            start = i + 2
    parts.append(text[start:].strip())
    return [p for p in parts if p]


def clean(text, extra=()):
    for pattern, replacement in list(extra) + REPLACE:
        text = re.sub(pattern, replacement, text)
    text = PARENTHESIS.sub("", text)
    kept = [s for s in sentences(text) if not DROP_SENTENCE.search(s)]
    result = []
    for s in kept:
        if FORBIDDEN.search(s):
            # drop only the clause behind a semicolon or dash that carries the internal remark
            clauses = [c for c in re.split(r"(?<=;)\s|\s—\s|\s–\s", s) if not FORBIDDEN.search(c)]
            s = ' '.join(clauses).rstrip(';, ')
            if len(s) < 12:
                continue
            if s[-1] not in '.!?':
                s += '.'
        result.append(s)
    text = ' '.join(result)
    text = re.sub(r"\(\s*[,;]?\s*\)", "", text)
    text = re.sub(r"\s+([,.;:)])", r"\1", text)
    text = re.sub(r"\s{2,}", " ", text).strip()
    return text[:1].upper() + text[1:] if text else text
