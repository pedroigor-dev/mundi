import { proxyBackend } from '../../../lib/backend-proxy';

export async function GET(request: Request) {
  return proxyBackend(request, { path: '/actuator/health', timeoutMs: 5000 });
}
