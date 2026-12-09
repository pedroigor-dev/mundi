"""Opt-in end-to-end searches across unrelated disciplines; requires pypdf.

No topic-specific starting URLs are used by these cases. Empty results are recorded,
not replaced by mock questions. Run with all Mundi services, including SearXNG, active.
"""
import io
import json
import re
import time
from pathlib import Path
from urllib.request import Request, urlopen
from pypdf import PdfReader

CASES = [
    ("contabilidade", "Contabilidade", "balanço patrimonial"),
    ("enfermagem", "Enfermagem", "sistema cardiovascular"),
    ("estatistica", "Estatística", "distribuição binomial"),
    ("logistica", "Logística", "gestão de estoques"),
    ("eletrica", "Engenharia Elétrica", "circuitos elétricos"),
    ("economia", "Economia", "oferta e demanda"),
]


def post(route, data):
    request = Request("http://127.0.0.1:3000" + route,
                      data=json.dumps(data).encode(), headers={"Content-Type": "application/json"})
    with urlopen(request, timeout=110) as response:
        return response.read()


def main():
    artifacts = Path("output/pdf/provider-verification")
    artifacts.mkdir(parents=True, exist_ok=True)
    records = []
    for name, subject, topic in CASES:
        started = time.monotonic()
        record = {"case": name, "subject": subject, "topic": topic}
        (artifacts / f"{name}.pdf").unlink(missing_ok=True)
        try:
            result = json.loads(post("/api/search", {"subject": subject, "topic": topic}))
            (artifacts / f"{name}.json").write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
            assert result["searchProvider"] == "SearXNG", "Primary search was unavailable; this is not a SearXNG validation"
            assert not any(re.search(r"(?im)^\s*(solu[çc][aã]o|resolu[çc][aã]o|gabarito)\s*:?(?:\s*)$", item["prompt"])
                           for item in result["items"]), "An answer section leaked into a question"
            record.update(questions=len(result["items"]), provider=result["searchProvider"],
                          sources=sorted({item["sourceName"] for item in result["items"]}),
                          warnings=result["warnings"])
            if result["items"]:
                selected = result["items"][:3]
                pdf = post("/api/exams/pdf", {"subject": subject, "topic": topic,
                           "exerciseIds": [item["id"] for item in selected], "language": "pt-BR"})
                reader = PdfReader(io.BytesIO(pdf))
                text = "\n".join(page.extract_text() for page in reader.pages)
                assert "Referências das questões" in text
                assert all(item["contentHtml"] and item["sourceUrl"].startswith("https://") for item in selected)
                if any("pdf-crop" in item["contentHtml"] for item in selected):
                    assert sum(len(page.images) for page in reader.pages) > 0
                (artifacts / f"{name}.pdf").write_bytes(pdf)
                record.update(pdf_pages=len(reader.pages), exported_questions=len(selected))
        except Exception as error:
            record["error"] = str(error)
        record["seconds"] = round(time.monotonic() - started, 1)
        records.append(record)
        print(json.dumps(record, ensure_ascii=True), flush=True)
        (artifacts / "report.json").write_text(json.dumps(records, ensure_ascii=False, indent=2), encoding="utf-8")
        time.sleep(2)
    if any("error" in record for record in records):
        raise SystemExit("One or more checks failed; inspect output/pdf/provider-verification/report.json")


if __name__ == "__main__":
    main()
