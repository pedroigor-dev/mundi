export type Exercise = {
  id: string;
  prompt: string;
  sourceUrl: string;
  sourceName: string;
  sourceTitle: string;
  extractorVersion: string;
  requiresImage: boolean;
  contentHtml: string;
  mediaIssues: string[];
  language: 'pt-BR' | 'en-US';
  originalId: string;
};

export type SearchResponse = {
  items: Exercise[];
  warnings: string[];
  pagesVisited: number;
  fetchedAt: string;
  webPages?: { url: string; title: string; status: 'link' | 'extracted' | 'unrecognized' | 'unavailable' }[];
  searchProvider?: string;
};

export async function searchExercises(subject: string, topic: string, signal: AbortSignal): Promise<SearchResponse> {
  const response = await fetch('/api/search', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ subject, topic }),
    signal,
  });
  const data = await response.json();
  if (!response.ok) {
    throw new Error(data.detail ?? 'Não foi possível concluir a busca. Tente novamente.');
  }
  if (!Array.isArray(data.items) || !Array.isArray(data.warnings)) {
    throw new Error('A busca retornou uma resposta inesperada. Tente novamente.');
  }
  return data;
}
