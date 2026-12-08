export async function proxyTranslation(request: Request, suffix = '') {
  let body: unknown;
  try {
    const text = await request.text();
    if (text.length > 24_000) return Response.json({ detail: 'Lista muito longa.' }, { status: 413 });
    body = JSON.parse(text);
  } catch {
    return Response.json({ detail: 'Dados inválidos.' }, { status: 400 });
  }
  try {
    const backendUrl = process.env.MUNDI_API_URL ?? 'http://127.0.0.1:8080';
    const response = await fetch(`${backendUrl}/api/v1/translations${suffix}`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
      cache: 'no-store', signal: AbortSignal.any([request.signal, AbortSignal.timeout(190_000)]),
    });
    return Response.json(await response.json(), { status: response.status, headers: { 'Cache-Control': 'no-store' } });
  } catch {
    return Response.json({ detail: 'Tradução indisponível. Verifique o backend e o tradutor local. O original foi mantido.' }, { status: 503 });
  }
}
