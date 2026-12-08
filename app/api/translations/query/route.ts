import { proxyTranslation } from '../../../../lib/translation-proxy';
export const runtime = 'nodejs';
export const maxDuration = 200;
export async function POST(request: Request) { return proxyTranslation(request, '/query'); }
