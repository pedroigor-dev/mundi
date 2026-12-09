import { proxyBackend } from '../../../lib/backend-proxy';

export async function GET(request: Request) {
  return proxyBackend(request, { path: '/api/v1/subjects', timeoutMs: 5000 });
}
