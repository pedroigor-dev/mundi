export async function GET() {
  try {
    const backendUrl = process.env.MUNDI_API_URL ?? 'http://127.0.0.1:8080';
    const response = await fetch(`${backendUrl}/api/v1/subjects`, {
      cache: 'no-store',
      signal: AbortSignal.timeout(5000),
    });
    return Response.json(await response.json(), { status: response.status });
  } catch {
    return Response.json({ detail: 'Não foi possível carregar as matérias.' }, { status: 503 });
  }
}
