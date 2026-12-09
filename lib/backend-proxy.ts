type ProxyOptions = {
  path: string;
  bodyLimit?: number;
  timeoutMs: number;
  pdf?: boolean;
};

function backendUrl() {
  const configured = process.env.MUNDI_API_URL;
  if (!configured && process.env.NODE_ENV === 'production') {
    throw new Error('MUNDI_API_URL must be set in production');
  }
  return configured ?? 'http://127.0.0.1:8080';
}

async function readJson(request: Request, limit: number) {
  const reader = request.body?.getReader();
  if (!reader) throw new SyntaxError('Missing body');
  const chunks: Uint8Array[] = [];
  let size = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      size += value.byteLength;
      if (size > limit) {
        await reader.cancel();
        throw new RangeError('Body too large');
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  const bytes = new Uint8Array(size);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(bytes));
}

export async function proxyBackend(request: Request, options: ProxyOptions) {
  let body: string | undefined;
  const headers = new Headers({ 'Cache-Control': 'no-store' });
  if (request.method === 'POST') {
    try {
      body = JSON.stringify(await readJson(request, options.bodyLimit ?? 4096));
    } catch (error) {
      return Response.json({ detail: error instanceof RangeError
        ? 'Os dados enviados excedem o tamanho permitido.' : 'Dados inválidos. Revise e tente novamente.' },
      { status: error instanceof RangeError ? 413 : 400, headers });
    }
  }

  try {
    const response = await fetch(`${backendUrl().replace(/\/$/, '')}${options.path}`, {
      method: request.method,
      headers: { 'Content-Type': 'application/json' },
      body,
      cache: 'no-store',
      signal: AbortSignal.any([request.signal, AbortSignal.timeout(options.timeoutMs)]),
    });
    const retryAfter = response.headers.get('retry-after');
    if (retryAfter) headers.set('Retry-After', retryAfter);
    if (response.status === 429 && !retryAfter) headers.set('Retry-After', '15');
    if (options.pdf && response.ok) {
      if (!response.headers.get('content-type')?.includes('application/pdf')) {
        return Response.json({ detail: 'A exportação retornou um formato inesperado.' }, { status: 502, headers });
      }
      headers.set('Content-Type', 'application/pdf');
      headers.set('Content-Disposition', 'attachment; filename="mundi-caderno-de-questoes.pdf"');
      return new Response(await response.arrayBuffer(), { headers });
    }
    return Response.json(await response.json(), { status: response.status, headers });
  } catch {
    return Response.json({ detail: 'O serviço está temporariamente indisponível ou demorou para responder. Tente novamente em instantes.' },
      { status: 503, headers });
  }
}
