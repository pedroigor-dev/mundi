import type { SearchResponse } from './search-api';

export function searchReportUrl(result: SearchResponse & { subject: string; term: string }) {
  const sources = [...new Set([
    ...result.items.map(item => item.sourceUrl),
    ...(result.webPages ?? []).map(page => page.url),
  ])].slice(0, 3).flatMap(source => {
    try {
      const url = new URL(source);
      return [`${url.origin}${url.pathname}`.slice(0, 180)];
    } catch { return []; }
  });
  const body = [
    `Matéria / Subject: ${result.subject.slice(0, 100)}`,
    `Assunto / Topic: ${result.term.slice(0, 120)}`,
    `Questões / Questions: ${result.items.length}`,
    `Busca / Search: ${result.fetchedAt}`,
    '', 'Fontes / Sources:', ...sources,
    '', 'O que aconteceu? / What went wrong?',
    '', 'Revise antes de enviar. Não inclua dados pessoais. / Review before submitting. No personal data.',
  ].join('\n');
  const params = new URLSearchParams({ title: '[Busca] Problema na extração de questões', body });
  return `https://github.com/pedroigor-dev/mundi/issues/new?${params}`;
}
