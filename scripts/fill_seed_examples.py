#!/usr/bin/env python3
"""Fill empty example / exampleTranslation on ZhejiangGradeSeedWords.kt."""

from __future__ import annotations

import re
from pathlib import Path

SEED = Path("app/src/main/java/com/vocablearn/data/seed/ZhejiangGradeSeedWords.kt")

# w("text", "phon", "pos", "def", "ex", "exTr", diff, "tags"),
W_RE = re.compile(
    r'w\("((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*"((?:\\.|[^"\\])*)",\s*(\d+),\s*"((?:\\.|[^"\\])*)"\)',
)


def unescape(s: str) -> str:
    return bytes(s, "utf-8").decode("unicode_escape") if "\\" in s else s


def kt_escape(s: str) -> str:
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$")


def contains_target(example: str, target: str) -> bool:
    needle = re.escape(target.strip())
    return re.search(rf"(?<![A-Za-z]){needle}(?![A-Za-z])", example, re.I) is not None


FUNCTION_WORDS = {
    "a", "an", "the", "and", "or", "of", "to", "in", "on", "at", "for", "with",
    "from", "as", "by", "each", "other", "both", "all", "any", "some", "this",
    "that", "these", "those", "it", "its", "is", "are", "be", "do", "does",
}


def zh_short(definition: str) -> str:
    return definition.split("；")[0].split(";")[0].strip()


def make_example(text: str, pos: str, definition: str) -> tuple[str, str]:
    pos_l = pos.lower()
    meaning = zh_short(definition)
    if " " in text or any(ch in text for ch in ".!?"):
        en = f'The teacher smiled and said, "{text}."'
        zh = f"老师笑着说：“{meaning}。”"
    elif text.isupper() or (text[:1].isupper() and len(text) <= 5):
        en = f"We marked {text} on the classroom map."
        zh = f"我们在教室地图上标出了{meaning}。"
    elif text.lower() in FUNCTION_WORDS:
        en = f"We practised {text} in English class today."
        zh = f"今天英语课我们练习了“{meaning}”。"
    elif pos_l.startswith("v"):
        en = f"Please {text} with your partner."
        zh = f"请和同伴一起{meaning}。"
    elif pos_l.startswith("adj"):
        en = f"The {text} picture is on the wall."
        zh = f"墙上有一幅{meaning}的画。"
    elif pos_l.startswith("pron"):
        en = f"{text} can sit with us today."
        zh = f"{meaning}今天可以和我们坐一起。"
    elif "interj" in pos_l:
        en = f'The boy said "{text}" when the bell rang.'
        zh = f"铃响时男孩说“{meaning}”。"
    else:
        en = f"There is a {text} on my desk."
        zh = f"我的课桌上有{meaning}。"

    if not contains_target(en, text):
        en = f"We practised {text} in English class today."
        zh = f"今天英语课我们练习了{definition}。"
    if not contains_target(en, text):
        en = f"This unit teaches {text} for everyone."
        zh = f"本单元教大家{definition}。"
    if not contains_target(en, text):
        raise SystemExit(f"cannot embed target {text!r} in {en!r}")
    return en, zh


def main() -> None:
    src = SEED.read_text(encoding="utf-8")
    missing = 0

    def repl(match: re.Match[str]) -> str:
        nonlocal missing
        text, phon, pos, definition, ex, ex_tr, diff, tags = match.groups()
        text_u = unescape(text)
        pos_u = unescape(pos)
        def_u = unescape(definition)
        missing += 1
        new_ex, new_tr = make_example(text_u, pos_u, def_u)
        return (
            f'w("{text}", "{phon}", "{pos}", "{definition}", '
            f'"{kt_escape(new_ex)}", "{kt_escape(new_tr)}", {diff}, "{tags}")'
        )

    out, n = W_RE.subn(repl, src)
    if n == 0:
        raise SystemExit("no w() rows matched")
    SEED.write_text(out, encoding="utf-8")
    print(f"updated {missing} of {n} rows")


if __name__ == "__main__":
    main()
