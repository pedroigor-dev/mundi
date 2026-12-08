"""Opt-in smoke tests against the running local app. Uses real source HTTP traffic.

Run: python scripts/verify-live.py
Sequential requests; no load test or third-party concurrency. Report: tmp/live-audit.json.
"""
import json
import time
import sys
import urllib.error
import urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding='utf-8')

BASE = "http://127.0.0.1:3000"
RESULTS = []


def request(path, payload=None, raw=None, method="POST"):
    body = raw if raw is not None else json.dumps(payload, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(BASE + path, data=body, method=method,
                                 headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=110) as response:
            return response.status, response.headers, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.headers, error.read()


def check(label, path, payload=None, raw=None, expected=200, minimum=None, warning=None, method="POST"):
    start = time.monotonic()
    try:
        status, headers, body = request(path, payload, raw, method)
        data = json.loads(body) if "json" in headers.get("Content-Type", "") else {}
        failures = []
        if status != expected:
            failures.append(f"expected HTTP {expected}, got {status}")
        items = data.get("items", [])
        if minimum is not None and len(items) < minimum:
            failures.append(f"expected at least {minimum} questions, got {len(items)}")
        if warning and not any(warning in text for text in data.get("warnings", [])):
            failures.append("expected explanation was missing")
        if "items" in data:
            if len(items) > 20 or len({item['id'] for item in items}) != len(items):
                failures.append("result limit or deduplication failed")
            if any(not item.get('sourceUrl', '').startswith('https://') for item in items):
                failures.append("missing source")
        if path.endswith('/pdf') and status == 200:
            if not body.startswith(b'%PDF-') or 'application/pdf' not in headers.get('Content-Type', ''):
                failures.append('invalid PDF response')
            else:
                Path('tmp/audit-sample.pdf').write_bytes(body)
        row = dict(case=label, status=status, questions=len(items), pages=data.get('pagesVisited'),
                   warnings=data.get('warnings', []), errors=failures, seconds=round(time.monotonic()-start, 2))
    except Exception as error:
        row = dict(case=label, errors=[str(error)])
        data = {}
    RESULTS.append(row)
    Path('tmp/live-audit.json').write_text(json.dumps(RESULTS, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps(row, ensure_ascii=False), flush=True)
    return data


def main():
    Path('tmp').mkdir(exist_ok=True)
    searches = [
        ('Matemática', 'frações'), ('Matemática', 'equação do segundo grau'),
        ('Matemática', 'porcentagem'), ('Matemática', 'geometria'),
        ('Português', 'crase'), ('Português', 'concordância verbal'), ('Português', 'verbos'),
        ('Ciências', 'células'), ('Ciências', 'cadeia alimentar'),
        ('Ciências', 'sistema solar'), ('Química', 'ligações químicas'), ('Física', 'leis de Newton'),
        ('História', 'Revolução Francesa'), ('História', 'Segunda Guerra Mundial'),
        ('História', 'Primeira Guerra Mundial'), ('Geografia', 'clima'), ('Geografia', 'globalização'),
        ('matematica', 'fracoes'), ('  História  ', '  segunda   guerra mundial  '),
        ('Matemática', 'equação do 2º grau'), ('MATEMÁTICA', 'PORCENTAGEM'),
    ]
    for subject, topic in searches:
        check(f'{subject} / {topic}', '/api/search', dict(subject=subject, topic=topic), minimum=1)
    for subject, topic, warning in [
            ('Português', 'craze', 'Busca aproximada'), ('Matemática', 'fracoss', 'Busca aproximada'),
            ('Histora', 'Segunda Guerra Mundial', 'Matéria interpretada'),
            ('Matemtica', 'porcentagem', 'Matéria interpretada')]:
        check(f'typo: {subject} / {topic}', '/api/search', dict(subject=subject, topic=topic), minimum=1, warning=warning)
    for topic in ['', ' ', '12345', '!!!', '😀', 'de sobre para', 'x', 'a'*121]:
        check(f'invalid topic: {topic[:25]!r}', '/api/search', dict(subject='Matemática', topic=topic), expected=400)
    for subject in ['', ' ', '123', 'a'*81]:
        check(f'invalid subject: {subject[:25]!r}', '/api/search', dict(subject=subject, topic='frações'), expected=400)
    for raw in [b'null', b'[]', b'true', b'{broken', b'{}', b'{"subject":[],"topic":{}}']:
        check(f'bad JSON: {raw!r}', '/api/search', raw=raw, expected=400)
    check('oversized proxy body', '/api/search', raw=b' '*2049, expected=413)
    check('unsupported HTTP verb', '/api/search', method='PUT', expected=405)
    for subject, topic in [('História', 'zzzzzzzzzzzzzz'), ('História', "' OR 1=1; DROP TABLE users; --"),
                            ('História', '<script>alert(1)</script>')]:
        check(f'coverage/hostile text: {subject} / {topic}', '/api/search', dict(subject=subject, topic=topic))
    for label, selection, expected in [('expired', ['missing'], 410), ('empty', [], 400),
                                        ('duplicate', ['same', 'same'], 400), ('null ID', [None], 400),
                                        ('too many', [str(i) for i in range(21)], 400)]:
        check(f'PDF {label}', '/api/exams/pdf', dict(subject='Math', topic='Test', exerciseIds=selection), expected=expected)
    check('PDF oversized proxy body', '/api/exams/pdf', raw=b' '*4097, expected=413)
    data = check('search for PDF export', '/api/search', dict(subject='Matemática', topic='frações'), minimum=1)
    if data.get('items'):
        check('PDF containing image', '/api/exams/pdf', dict(subject='Matemática', topic='frações',
              exerciseIds=[data['items'][0]['id']]))
    Path('tmp/live-audit.json').write_text(json.dumps(RESULTS, ensure_ascii=False, indent=2), encoding='utf-8')
    failed = sum(bool(row['errors']) for row in RESULTS)
    print(f'{len(RESULTS)} cases; {failed} failed')
    raise SystemExit(1 if failed else 0)


if __name__ == '__main__':
    main()
