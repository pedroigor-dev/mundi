"""Private translation worker. No external requests during inference."""

import json
import hmac
import os
import re
import threading
from functools import lru_cache
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import ctranslate2
import sentencepiece

ROOT = Path(__file__).resolve().parent / "models"
CAPACITY = threading.Lock()
SERVICE_KEY = os.environ.get("MUNDI_SERVICE_KEY", "")


@lru_cache(maxsize=2)
def model(direction):
    folder = ROOT / ("translate-pb_en-1_9" if direction == "pt-en" else "translate-en_pb-1_9")
    tokenizer = sentencepiece.SentencePieceProcessor(model_file=str(folder / "sentencepiece.model"))
    translator = ctranslate2.Translator(str(folder / "model"), device="cpu", compute_type="int8",
                                       inter_threads=1, intra_threads=2)
    return tokenizer, translator


def chunks(text, tokenizer):
    """Bound input tokens without silently truncating a long question."""
    sentences = re.split(r"(?<=[.!?;])\s+|\n+", text)
    for sentence in sentences:
        words = sentence.split()
        current = []
        for word in words:
            if current and len(tokenizer.encode(" ".join(current + [word]))) > 180:
                yield " ".join(current)
                current = []
            current.append(word)
        if current:
            yield " ".join(current)


@lru_cache(maxsize=2048)
def translate(text, direction):
    if not text.strip():
        return text
    tokenizer, translator = model(direction)
    # Exam blanks are structural placeholders. Feeding long runs of underscores to
    # a language model can produce repetition until its output limit is reached.
    segments = re.split(r"(_{2,}|\.{4,})", text)
    parts = [list(chunks(segment, tokenizer)) if i % 2 == 0 else []
             for i, segment in enumerate(segments)]
    encoded = [tokenizer.encode(part, out_type=str) for group in parts for part in group]
    if any(len(part) > 1024 for part in encoded):
        raise ValueError("Text segment is too long")
    results = translator.translate_batch(encoded, beam_size=4, max_batch_size=16,
                                        max_input_length=1024, max_decoding_length=1024)
    output = []
    for result in results:
        tokens = result.hypotheses[0]
        if len(tokens) >= 1024:
            raise ValueError("Translation exceeded output limit")
        output.append(tokenizer.decode_pieces(tokens).replace("\u2581", " ").strip())
    cursor = 0
    rebuilt = []
    for i, segment in enumerate(segments):
        if i % 2:
            rebuilt.append(segment)
            continue
        count = len(parts[i])
        value = " ".join(output[cursor:cursor + count])
        cursor += count
        if segment[:1].isspace():
            value = " " + value
        if segment[-1:].isspace():
            value += " "
        rebuilt.append(value)
    translated = "".join(rebuilt).strip()
    if not translated:
        raise ValueError("Empty translation")
    # Never silently change quantities in educational material.
    if re.findall(r"\d+", text) != re.findall(r"\d+", translated):
        raise ValueError("Translation changed numerical data; original preserved")
    return translated


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, data):
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        self.reply(200 if self.path == "/health" else 404, {"status": "up"})

    def do_POST(self):
        if SERVICE_KEY and not hmac.compare_digest(
                SERVICE_KEY.encode(), self.headers.get("X-Mundi-Service-Key", "").encode()):
            self.close_connection = True
            self.reply(401, {"error": "Unauthorized"})
            return
        if self.path != "/translate":
            self.reply(404, {"error": "Not found"})
            return
        if not CAPACITY.acquire(blocking=False):
            self.reply(429, {"error": "Translation busy"})
            return
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if size < 1 or size > 400_000:
                self.reply(413, {"error": "Invalid body size"})
                return
            data = json.loads(self.rfile.read(size))
            texts, direction = data.get("texts"), data.get("direction")
            if (direction not in ("pt-en", "en-pt") or not isinstance(texts, list)
                    or len(texts) > 1500 or any(not isinstance(t, str) or len(t) > 5000 for t in texts)
                    or sum(map(len, texts)) > 100_000):
                self.reply(400, {"error": "Invalid translation input"})
                return
            self.reply(200, {"texts": [translate(text, direction) for text in texts]})
        except (ValueError, TypeError, AttributeError):
            self.reply(422, {"error": "Translation could not preserve the content"})
        except Exception:
            self.reply(503, {"error": "Translation models unavailable; run setup.py"})
        finally:
            CAPACITY.release()


if __name__ == "__main__":
    if os.environ.get("MUNDI_REQUIRE_SERVICE_KEY") == "true" and len(SERVICE_KEY) < 32:
        raise RuntimeError("A service key of at least 32 characters is required")
    host = os.environ.get("TRANSLATOR_HOST", "127.0.0.1")
    port = int(os.environ.get("PORT", "8090"))
    # Fail startup if either model is absent or cannot load; health must reflect readiness.
    model("pt-en")
    model("en-pt")
    print(f"Mundi translator listening on port {port}", flush=True)
    ThreadingHTTPServer((host, port), Handler).serve_forever()
