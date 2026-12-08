"""Opt-in live regression for the three reported searches. Requires pypdf."""
import io
import json
import time
from pathlib import Path
from urllib.request import Request, urlopen
from pypdf import PdfReader

CASES = [
    ("calculo", "Matemática", "Calculo de duas variaveis"),
    ("matrizes-vetores", "Matemática", "Matriz e vetores"),
    ("abnt", "Redação", "normas da ABNT"),
]


def post(route, body):
    req = Request("http://127.0.0.1:3000" + route, data=json.dumps(body).encode(),
                  headers={"Content-Type": "application/json"})
    with urlopen(req, timeout=120) as response:
        return response.read()


def main():
    Path("tmp/broad-search").mkdir(parents=True, exist_ok=True)
    output = Path("output/pdf")
    output.mkdir(parents=True, exist_ok=True)
    for name, subject, topic in CASES:
        result = json.loads(post("/api/search", {"subject": subject, "topic": topic}))
        Path(f"tmp/broad-search/{name}-result.json").write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
        items = result["items"]
        print(json.dumps({"case": name, "questions": len(items), "warnings": result["warnings"]}), flush=True)
        assert items, f"No exercises for {subject} / {topic}"
        pdf = post("/api/exams/pdf", {"subject": subject, "topic": topic,
                   "exerciseIds": [item["id"] for item in items[:3]], "language": "pt-BR"})
        reader = PdfReader(io.BytesIO(pdf))
        assert len(reader.pages) >= 2
        assert "Referências das questões" in "".join(page.extract_text() for page in reader.pages)
        if name != "abnt":
            assert sum(len(page.images) for page in reader.pages) >= min(3, len(items))
        (output / f"mundi-{name}.pdf").write_bytes(pdf)
        print(json.dumps({"case": name, "pdf_pages": len(reader.pages), "sources": sorted({item['sourceName'] for item in items})}), flush=True)
        time.sleep(2)


if __name__ == "__main__":
    main()
