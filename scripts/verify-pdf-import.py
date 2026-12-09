"""Opt-in live import and export of public exam PDFs. Requires pypdf."""
import io
import json
from pathlib import Path
from urllib.request import Request, urlopen
from pypdf import PdfReader

BASE = "http://127.0.0.1:3000"
CASES = [
    ("enem", "https://download.inep.gov.br/enem/provas_e_gabaritos/2024_PV_impresso_D2_CD7.pdf", 136),
    ("concurso", "https://conhecimento.fgv.br/sites/default/files/concursos/paulinia2021-e2ns02-analista-clinico-e2ns02-tipo-1.pdf", 1),
]


def post(route, body):
    req = Request(BASE + route, data=json.dumps(body).encode(), headers={"Content-Type": "application/json"})
    with urlopen(req, timeout=120) as res:
        return res.read()


def main():
    output = Path("output/pdf")
    output.mkdir(parents=True, exist_ok=True)
    Path("tmp/pdf-import").mkdir(parents=True, exist_ok=True)
    for name, url, first in CASES:
        result = json.loads(post("/api/pdfs/import", {"url": url, "firstQuestion": first}))
        items = result["items"]
        assert len(items) == 20, f"Expected 20 questions from {name}, got {len(items)}"
        assert all(x["extractorVersion"].startswith("pdf-crop-") and "data:image/png;base64," in x["contentHtml"] for x in items)
        Path(f"tmp/pdf-import/{name}-result.json").write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
        pdf = post("/api/exams/pdf", {"subject": "Prova em PDF", "topic": name, "exerciseIds": [x["id"] for x in items[:3]], "language": "pt-BR"})
        reader = PdfReader(io.BytesIO(pdf))
        image_count = sum(len(page.images) for page in reader.pages)
        assert image_count >= 3, "Question crops were lost in export"
        assert "Referências das questões" in "".join(page.extract_text() for page in reader.pages)
        (output / f"mundi-pdf-{name}.pdf").write_bytes(pdf)
        print(json.dumps({"case": name, "questions": len(items), "exported": 3, "images": image_count,
                          "pages": len(reader.pages), "warnings": result["warnings"]}, ensure_ascii=True), flush=True)


if __name__ == "__main__":
    main()
