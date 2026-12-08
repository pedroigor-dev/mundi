"""Opt-in live smoke test: real sources -> Next proxy -> extraction -> PDF.

Run with the frontend and backend started. Uses pypdf for content checks.
It consumes web-search quota and is intentionally not part of offline CI.
"""

import argparse
import io
import json
from pathlib import Path
import re
import time
import unicodedata
from urllib.request import Request, urlopen

from pypdf import PdfReader


CASES = [
    ("python", "Programação", "Python", "exercicios.dunossauro.com"),
    ("python-listas", "Python", "listas", "exercicios.dunossauro.com"),
    ("direito-constitucional", "Direito", "direito constitucional", "nominato.app"),
]


def compact(value):
    return re.sub(r"\s+", "", unicodedata.normalize("NFKC", value))


def post(base, route, data):
    request = Request(
        base.rstrip("/") + route,
        data=json.dumps(data).encode("utf-8"),
        headers={"Content-Type": "application/json"},
    )
    with urlopen(request, timeout=120) as response:
        return response.read(), response.headers.get_content_type()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:3000")
    parser.add_argument("--output", default="output/pdf")
    args = parser.parse_args()
    output = Path(args.output)
    output.mkdir(parents=True, exist_ok=True)
    report = []

    for name, subject, topic, expected_host in CASES:
        started = time.monotonic()
        raw, mime = post(args.base_url, "/api/search", {"subject": subject, "topic": topic})
        assert mime == "application/json", f"{name}: unexpected search response"
        result = json.loads(raw)
        items = result["items"]
        assert items, f"{name}: no extracted questions; notices: {result['warnings']}"
        assert any(expected_host in item["sourceUrl"] for item in items), f"{name}: expected source missing"
        assert all(not item["mediaIssues"] for item in items), f"{name}: missing media"
        assert all(item["language"] == "pt-BR" for item in items)
        assert all("tabbed-set" not in item["contentHtml"] for item in items)
        if name == "python-listas":
            assert all("/04_listas/" in item["sourceUrl"] for item in items), "Unrelated Python chapter"
        if name == "direito-constitucional":
            assert all(re.search(r"A\).*B\).*C\).*D\)", item["prompt"], re.S) for item in items), "Incomplete options"
            assert all("Resposta:" not in item["prompt"] for item in items), "Answer leaked into question"

        pdf, mime = post(args.base_url, "/api/exams/pdf", {
            "subject": subject, "topic": topic,
            "exerciseIds": [item["id"] for item in items], "language": "pt-BR",
        })
        assert mime == "application/pdf" and pdf.startswith(b"%PDF"), f"{name}: invalid PDF"
        reader = PdfReader(io.BytesIO(pdf))
        # Inline code uses a different font; layout mode restores visual reading order.
        text = "\n".join(page.extract_text(extraction_mode="layout") for page in reader.pages)
        assert len(re.findall(r"QUESTÃO\s+\d{2}", text)) == len(items), f"{name}: missing numbered question"
        assert "Referências das questões" in text, f"{name}: missing attribution"
        for item in items:
            assert compact(item["prompt"][:70]) in compact(text), f"{name}: PDF is missing a statement"
        destination = output / f"mundi-{name}.pdf"
        destination.write_bytes(pdf)
        entry = {"case": name, "questions": len(items), "pdfPages": len(reader.pages),
                 "pdfBytes": len(pdf), "seconds": round(time.monotonic() - started, 1),
                 "sources": sorted({item["sourceName"] for item in items}), "warnings": result["warnings"]}
        report.append(entry)
        print(json.dumps(entry, ensure_ascii=True), flush=True)

    (output / "python-law-verification.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )


if __name__ == "__main__":
    main()
