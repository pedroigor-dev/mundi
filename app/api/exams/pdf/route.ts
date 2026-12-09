import { proxyBackend } from '../../../../lib/backend-proxy';

export const runtime = 'nodejs';
export const maxDuration = 120;

export async function POST(request: Request) {
  return proxyBackend(request, { path: '/api/v1/exams/pdf', timeoutMs: 100000, pdf: true });
}
