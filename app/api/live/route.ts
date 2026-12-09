// Hosting liveness must not wake up downstream free services periodically.
export async function GET() {
  return Response.json({ status: 'up' }, { headers: { 'Cache-Control': 'no-store' } });
}
