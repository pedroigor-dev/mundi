"""Opt-in end-to-end searches across unrelated disciplines; requires pypdf.

No topic-specific starting URLs are used by these cases. Empty results are recorded,
not replaced by mock questions. Run with all Mundi services, including SearXNG, active.
"""
import io
import argparse
import os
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

PDF_WINDOW_CASES = [
    ("calculo", "Matemática", "Calculo de Várias Variavéis"),
    ("contabilidade", "Contabilidade", "balanço patrimonial"),
    ("enfermagem", "Enfermagem", "sistema cardiovascular"),
    ("estatistica", "Estatística", "distribuição binomial"),
    ("economia", "Economia", "oferta e demanda"),
]

ESSAY_CASES = [
    ("meio-ambiente", "Redação", "Meio ambiente e sustentabilidade"),
    ("inclusao-digital", "Redação", "Inclusão digital"),
]

BETA_CASES = [
    ("calculo", "Matemática", "Calculo de Várias Variavéis"),
    ("python", "Python", "listas"),
    ("direito", "Direito", "direitos fundamentais"),
    ("meio-ambiente", "Redação", "Meio ambiente e sustentabilidade"),
]


def post(route, data):
    base_url = os.environ.get("MUNDI_TEST_URL", "http://127.0.0.1:3000").rstrip("/")
    request = Request(base_url + route,
                      data=json.dumps(data).encode(), headers={"Content-Type": "application/json"})
    # Free hosting may first need to wake the backend and its dependencies.
    with urlopen(request, timeout=float(os.environ.get("MUNDI_TEST_TIMEOUT", "330"))) as response:
        return response.read()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--suite", choices=["provider", "pdf-window", "essay", "beta"], default="provider")
    parser.add_argument("--case", help="Run only one named case from the selected suite")
    args = parser.parse_args()
    cases = {"pdf-window": PDF_WINDOW_CASES, "essay": ESSAY_CASES, "beta": BETA_CASES}.get(args.suite, CASES)
    if args.case:
        cases = [case for case in cases if case[0] == args.case]
        if not cases:
            parser.error("Unknown case for the selected suite")
    artifacts = Path(f"output/pdf/{args.suite}-verification")
    artifacts.mkdir(parents=True, exist_ok=True)
    records = []
    for name, subject, topic in cases:
        started = time.monotonic()
        record = {"case": name, "subject": subject, "topic": topic}
        (artifacts / f"{name}.pdf").unlink(missing_ok=True)
        try:
            result = json.loads(post("/api/search", {"subject": subject, "topic": topic}))
            (artifacts / f"{name}.json").write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
            assert result["searchProvider"] == "SearXNG", "Primary search was unavailable; this is not a SearXNG validation"
            assert not any(re.search(r"(?im)^\s*(?:(solu[çc][aã]o|resolu[çc][aã]o|gabarito)\s*:?(?:\s*)$|resp\.\s*:)", item["prompt"])
                           for item in result["items"]), "An answer section leaked into a question"
            record.update(questions=len(result["items"]), provider=result["searchProvider"],
                          sources=sorted({item["sourceName"] for item in result["items"]}),
                          warnings=result["warnings"])
            if args.suite == "pdf-window" and name == "calculo":
                assert result["items"], "Multivariable calculus regression: no extracted questions"
                assert any(item["extractorVersion"] == "pdf-crop-v2" for item in result["items"])
            if args.suite == "essay":
                assert result["items"], "No writing assignments extracted"
                assert all(item["extractorVersion"] == "essay-v1" for item in result["items"])
            if result["items"]:
                selected = result["items"][:3]
                pdf = post("/api/exams/pdf", {"subject": subject, "topic": topic,
                           "exerciseIds": [item["id"] for item in selected], "language": "pt-BR"})
                reader = PdfReader(io.BytesIO(pdf))
                text = "\n".join(page.extract_text() for page in reader.pages)
                assert "Referências das questões" in text
                assert all(item["contentHtml"] and item["sourceUrl"].startswith("https://") for item in selected)
                if any("<img" in item["contentHtml"] for item in selected):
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
        raise SystemExit(f"One or more checks failed; inspect {artifacts / 'report.json'}")


if __name__ == "__main__":
    main()
