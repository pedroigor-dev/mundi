import type { Exercise } from './search-api';

async function post<T>(path: string, body: unknown, signal: AbortSignal): Promise<T> {
  const response = await fetch(path, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body), signal,
  });
  const data = await response.json();
  if (!response.ok) throw new Error(data.detail ?? 'Não foi possível traduzir. O original foi mantido.');
  return data;
}

export function translateExercises(exerciseIds: string[], labels: string[], signal: AbortSignal) {
  return post<{ items: Exercise[]; labels: string[] }>('/api/translations', { exerciseIds, labels }, signal);
}

export function translateQuery(subject: string, topic: string, signal: AbortSignal) {
  return post<{ subject: string; topic: string }>('/api/translations/query', { subject, topic }, signal);
}
