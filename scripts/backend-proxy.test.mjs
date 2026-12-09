import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { after, before, test } from 'node:test';
import { proxyBackend } from '../lib/backend-proxy.ts';
import { searchReportUrl } from '../lib/search-report.ts';

const previousUrl = process.env.MUNDI_API_URL;
const previousEnv = process.env.NODE_ENV;
let hits = 0;
let lastKey;
const server = createServer((request, response) => {
  hits++;
  lastKey = request.headers['x-mundi-service-key'];
  if (request.url === '/health') {
    response.writeHead(200, { 'Content-Type': 'application/vnd.spring-boot.actuator.v3+json' });
    response.end('{"status":"UP"}');
  } else if (request.url === '/busy') {
    response.writeHead(429, { 'Content-Type': 'application/json', 'Retry-After': '12' });
    response.end('{"detail":"Busy"}');
  } else if (request.url === '/pdf') {
    response.writeHead(200, { 'Content-Type': 'application/pdf' });
    response.end('%PDF-1.7\nfixture');
  } else if (request.url === '/html') {
    response.writeHead(502, { 'Content-Type': 'text/html' });
    response.end('<html>upstream unavailable</html>');
  } else if (request.url === '/not-pdf') {
    response.writeHead(200, { 'Content-Type': 'application/json' });
    response.end('{}');
  } else if (request.url === '/slow') {
    // Deliberately wait for the caller to abort; no response is scheduled.
  } else {
    response.writeHead(410, { 'Content-Type': 'application/json' });
    response.end('{"detail":"Lista expirada"}');
  }
});

before(async () => {
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  process.env.MUNDI_API_URL = `http://127.0.0.1:${server.address().port}`;
});
after(async () => {
  if (previousUrl === undefined) delete process.env.MUNDI_API_URL;
  else process.env.MUNDI_API_URL = previousUrl;
  if (previousEnv === undefined) delete process.env.NODE_ENV;
  else process.env.NODE_ENV = previousEnv;
  server.closeAllConnections();
  await new Promise(resolve => server.close(resolve));
});

const post = (body = '{}') => new Request('http://localhost/api/search', { method: 'POST', body });
const options = (path, extra = {}) => ({ path, timeoutMs: 2000, ...extra });

test('accepts the Spring health media type when waking dependencies', async () => {
  process.env.MUNDI_HEALTH_URLS = `${process.env.MUNDI_API_URL}/health`;
  const start = hits;
  assert.equal((await proxyBackend(post(), options('/expired'))).status, 410);
  assert.equal(hits, start + 2);
  delete process.env.MUNDI_HEALTH_URLS;
});

test('uses only the server key and refuses missing required configuration', async () => {
  process.env.MUNDI_REQUIRE_SERVICE_KEY = 'true';
  delete process.env.MUNDI_SERVICE_KEY;
  const start = hits;
  assert.equal((await proxyBackend(post(), options('/expired'))).status, 503);
  assert.equal(hits, start);
  process.env.MUNDI_SERVICE_KEY = 'test-only-server-key-01234567890123';
  const request = post();
  request.headers.set('X-Mundi-Service-Key', 'untrusted-client-value');
  assert.equal((await proxyBackend(request, options('/expired'))).status, 410);
  assert.equal(lastKey, process.env.MUNDI_SERVICE_KEY);
  delete process.env.MUNDI_REQUIRE_SERVICE_KEY;
  delete process.env.MUNDI_SERVICE_KEY;
});

test('bounds public usage and leaves liveness outside the write budget', async () => {
  process.env.MUNDI_PUBLIC_LIMITS = 'true';
  for (let i = 0; i < 10; i++) await proxyBackend(post(), options('/expired'));
  const limited = await proxyBackend(post(), options('/expired'));
  assert.equal(limited.status, 429);
  assert.equal(limited.headers.get('Retry-After'), '6');
  const read = await proxyBackend(new Request('http://localhost/api/subjects'), options('/expired'));
  assert.equal(read.status, 410);
  delete process.env.MUNDI_PUBLIC_LIMITS;
});

test('rejects a chunked oversized body before contacting the backend', async () => {
  const start = hits;
  const stream = new ReadableStream({ start(controller) {
    controller.enqueue(new TextEncoder().encode('"áááááá"'));
    controller.close();
  } });
  const request = new Request('http://localhost/api/search', { method: 'POST', body: stream, duplex: 'half' });
  assert.equal((await proxyBackend(request, options('/unused', { bodyLimit: 10 }))).status, 413);
  assert.equal(hits, start);
});

test('malformed JSON is rejected without an upstream call', async () => {
  const start = hits;
  assert.equal((await proxyBackend(post('{broken'), options('/unused'))).status, 400);
  assert.equal(hits, start);
});

test('preserves busy status and retry instructions', async () => {
  const response = await proxyBackend(post(), options('/busy'));
  assert.equal(response.status, 429);
  assert.equal(response.headers.get('retry-after'), '12');
  assert.equal(response.headers.get('cache-control'), 'no-store');
});

test('preserves expired booklet errors rather than returning a successful PDF', async () => {
  const response = await proxyBackend(post(), options('/expired', { pdf: true }));
  assert.equal(response.status, 410);
  assert.equal((await response.json()).detail, 'Lista expirada');
});

test('returns PDF bytes and blocks a successful non-PDF response', async () => {
  const response = await proxyBackend(post(), options('/pdf', { pdf: true }));
  assert.equal(response.status, 200);
  assert.match(await response.text(), /^%PDF-/);
  assert.match(response.headers.get('content-disposition'), /attachment/);
  assert.equal((await proxyBackend(post(), options('/not-pdf', { pdf: true }))).status, 502);
});

test('handles non-JSON upstream failures and timeouts as unavailable', async () => {
  assert.equal((await proxyBackend(post(), options('/html'))).status, 503);
  assert.equal((await proxyBackend(post(), options('/slow', { timeoutMs: 30 }))).status, 503);
});

test('does not silently use localhost when production has no backend configured', async () => {
  const url = process.env.MUNDI_API_URL;
  const env = process.env.NODE_ENV;
  try {
    delete process.env.MUNDI_API_URL;
    process.env.NODE_ENV = 'production';
    const start = hits;
    assert.equal((await proxyBackend(post(), options('/unused'))).status, 503);
    assert.equal(hits, start);
  } finally {
    process.env.MUNDI_API_URL = url;
    if (env === undefined) delete process.env.NODE_ENV;
    else process.env.NODE_ENV = env;
  }
});

test('public report does not copy source URL secrets or fragments', () => {
  const report = new URL(searchReportUrl({ subject: 'Matemática', term: 'Frações', items: [],
    fetchedAt: '2026-12-08', warnings: [], pagesVisited: 1,
    webPages: [{ url: 'https://example.org/prova.pdf?token=secret#page=2' }] }));
  assert.match(report.searchParams.get('body'), /https:\/\/example.org\/prova.pdf/);
  assert.doesNotMatch(report.searchParams.get('body'), /secret|token|#page/);
});
