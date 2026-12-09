import { proxyBackend } from './backend-proxy';

export async function proxyTranslation(request: Request, suffix = '') {
  return proxyBackend(request, {
    path: `/api/v1/translations${suffix}`,
    bodyLimit: 24_000,
    timeoutMs: 190_000,
  });
}
