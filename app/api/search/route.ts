import { proxyBackend } from '../../../lib/backend-proxy';

export const runtime = 'nodejs';
export const maxDuration = 100;

export async function POST(request: Request) {
  return proxyBackend(request, { path: '/api/v1/search', timeoutMs: 90000, bodyLimit: 2048 });
}
