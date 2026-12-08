const backendUrl = process.env.MUNDI_API_URL ?? 'http://127.0.0.1:8080';

export async function POST(request: Request) {
  let body: unknown;
  try {
    const text = await request.text();
    if (text.length > 4096) {
      return Response.json({ detail: 'Busca muito longa.' }, { status: 413 });
    }
    body = JSON.parse(text);
  } catch {
    return Response.json({ detail: 'Dados da busca inválidos.' }, { status: 400 });
  }

  try {
    const response = await fetch(`${backendUrl}/api/v1/pdfs/import`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
      cache: 'no-store',
      signal: AbortSignal.timeout(90_000),
    });
    return Response.json(await response.json(), { status: response.status });
  } catch {
    return Response.json({ detail: 'Não foi possível acessar a busca. Confira se o backend está em execução e tente novamente.' }, { status: 503 });
  }
}
