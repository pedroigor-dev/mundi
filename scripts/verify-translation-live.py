"""Opt-in end-to-end translation checks; requires Next, Spring and local translator."""
import json
import urllib.error
import urllib.request
from pathlib import Path

BASE = "http://127.0.0.1:3000"


def post(path, data, expected=200):
    request = urllib.request.Request(BASE + path, json.dumps(data).encode(), {"Content-Type": "application/json"})
    try:
        response = urllib.request.urlopen(request, timeout=200)
    except urllib.error.HTTPError as error:
        response = error
    assert response.code == expected, (path, response.code, response.read().decode())
    body = response.read()
    return json.loads(body) if "json" in response.headers.get("Content-Type", "") else body


def main():
    query = post("/api/translations/query", {"subject": "Science", "topic": "solar system"})
    assert query["subject"] == "Ciências", query
    original = post("/api/search", query)
    assert original["items"], original
    ids = [item["id"] for item in original["items"]]
    translated = post("/api/translations", {"exerciseIds": ids, "labels": ["Ciências", "Sistema solar"]})
    assert len(translated["items"]) == len(ids)
    assert [item["originalId"] for item in translated["items"]] == ids
    assert all(item["language"] == "en-US" for item in translated["items"])
    assert "Solar" in translated["items"][0]["prompt"] or "solar" in translated["items"][0]["prompt"]
    pdf = post("/api/exams/pdf", {"subject": translated["labels"][0], "topic": translated["labels"][1],
               "language": "en-US", "exerciseIds": [item["id"] for item in translated["items"][:3]]})
    assert pdf.startswith(b"%PDF-")
    post("/api/exams/pdf", {"subject": "Science", "topic": "Solar system", "language": "en-US",
                           "exerciseIds": ids[:1]}, 400)
    post("/api/translations", {"exerciseIds": ["missing"], "labels": []}, 410)
    post("/api/translations", {"exerciseIds": None, "labels": []}, 400)
    post("/api/translations", {"exerciseIds": [], "labels": ["x" * 501]}, 400)
    post("/api/translations/query", {"subject": "Science", "topic": ""}, 400)
    Path("tmp").mkdir(exist_ok=True)
    Path("tmp/translation-smoke.pdf").write_bytes(pdf)
    print(f"Passed: English query, {len(ids)} translations, PDF, language mismatch, expiration and invalid input")


if __name__ == "__main__":
    main()
