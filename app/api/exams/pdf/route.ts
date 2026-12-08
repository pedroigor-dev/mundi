export const runtime = 'nodejs';
export const maxDuration = 120;

export async function POST(request: Request) {
  let body: unknown;
  try {
    const text = await request.text();
    if (text.length > 4096) {
      return Response.json({ detail: 'A lista excede o tamanho permitido.' }, { status: 413 });
    }
    body = JSON.parse(text);
  } catch {
    return Response.json({ detail: 'Lista inválida.' }, { status: 400 });
  }

  try {
    const backendUrl = process.env.MUNDI_API_URL ?? 'http://127.0.0.1:8080';
    const response = await fetch(`${backendUrl}/api/v1/exams/pdf`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
      cache: 'no-store',
      signal: AbortSignal.timeout(100_000),
    });
    if (!response.ok) {
      const error = await response.json().catch(() => ({}));
      return Response.json({ detail: error.detail ?? 'Não foi possível gerar o PDF.' }, { status: response.status });
    }
    if (!response.headers.get('content-type')?.includes('application/pdf')) {
      return Response.json({ detail: 'A exportação retornou um formato inesperado.' }, { status: 502 });
    }
    return new Response(await response.arrayBuffer(), {
      headers: {
        'Content-Type': 'application/pdf',
        'Content-Disposition': 'attachment; filename="mundi-caderno-de-questoes.pdf"',
        'Cache-Control': 'no-store',
      },
    });
  } catch {
    return Response.json({ detail: 'A exportação demorou demais ou o backend está indisponível. Tente novamente.' }, { status: 503 });
  }
}
