export async function downloadExam(
  subject: string,
  topic: string,
  exerciseIds: string[],
  signal: AbortSignal,
  language: 'pt-BR' | 'en-US' = 'pt-BR',
): Promise<void> {
  const response = await fetch('/api/exams/pdf', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ subject, topic, exerciseIds, language }),
    signal,
  });
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.detail ?? 'Não foi possível baixar o PDF. Tente novamente.');
  }
  if (!response.headers.get('content-type')?.includes('application/pdf')) {
    throw new Error('A exportação retornou um arquivo inesperado.');
  }
  const blob = await response.blob();
  if (signal.aborted) return;
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = language === 'en-US' ? 'mundi-practice-booklet.pdf' : 'mundi-caderno-de-questoes.pdf';
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 30_000);
}
