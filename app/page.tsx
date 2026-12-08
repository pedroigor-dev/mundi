'use client';

import { FormEvent, useEffect, useLayoutEffect, useRef, useState } from 'react';
import OrbScene from './OrbScene';
import GlyphAura from './GlyphAura';
import Ribbons from './Ribbons';
import LiquidButton from './LiquidButton';
import Logo from './Logo';
import { searchExercises, SearchResponse } from '../lib/search-api';
import { downloadExam } from '../lib/exam-api';

type Result = SearchResponse & { subject: string; term: string; initialCount: number };
type Phase = 'idle' | 'searching' | 'leaving';

export default function Home() {
  const [subjectInput, setSubjectInput] = useState('');
  const [term, setTerm] = useState('');
  const [error, setError] = useState('');
  const [result, setResult] = useState<Result | null>(null);
  const [phase, setPhase] = useState<Phase>('idle');
  const [edge, setEdge] = useState(false);
  const [scene, setScene] = useState(false);
  const [focused, setFocused] = useState(false);
  const [signals, setSignals] = useState({ pulse: 0, burst: 0, deny: 0 });
  const timers = useRef<number[]>([]);
  const listRef = useRef<HTMLOListElement>(null);
  const [scrolls, setScrolls] = useState(false);
  const [subjects, setSubjects] = useState<string[]>([]);
  const activeRequest = useRef<AbortController | null>(null);
  const activeExport = useRef<AbortController | null>(null);
  const [exporting, setExporting] = useState(false);

  useLayoutEffect(() => {
    const list = listRef.current;
    if (!list) return;
    const measure = () => setScrolls(Array.from(list.children).reduce((total, item) => total + (item as HTMLElement).offsetHeight, 0) - list.clientHeight > 4);
    measure();
    const observer = new ResizeObserver(measure);
    Array.from(list.children).forEach(item => observer.observe(item));
    window.addEventListener('resize', measure);
    return () => { observer.disconnect(); window.removeEventListener('resize', measure); };
  }, [result]);

  useEffect(() => {
    const controller = new AbortController();
    fetch('/api/subjects', { signal: controller.signal })
      .then(response => response.ok ? response.json() : [])
      .then(data => { if (Array.isArray(data)) setSubjects(data); })
      .catch(() => {});
    return () => {
      controller.abort();
      activeRequest.current?.abort();
      activeExport.current?.abort();
      timers.current.forEach(id => window.clearTimeout(id));
    };
  }, []);

  const later = (fn: () => void, ms: number) => { timers.current.push(window.setTimeout(fn, ms)); };
  const signal = (key: 'pulse' | 'burst' | 'deny') => setSignals(current => ({ ...current, [key]: current[key] + 1 }));

  async function run(subjectValue: string, termValue: string) {
    if (phase !== 'idle') return;
    if (!subjectValue.trim() || !termValue.trim()) {
      setError('Preencha a matéria e o assunto.');
      signal('deny');
      return;
    }
    setError('');
    signal('burst');
    setEdge(true);
    setPhase('searching');
    setScene(true);
    const controller = new AbortController();
    activeRequest.current = controller;
    try {
      const response = await searchExercises(subjectValue.trim(), termValue.trim(), controller.signal);
      if (controller.signal.aborted) return;
      const next = { ...response, subject: subjectValue.trim(), term: termValue.trim(), initialCount: response.items.length };
      setPhase('leaving');
      later(() => { setResult(next); setPhase('idle'); setEdge(false); }, 450);
    } catch (cause) {
      if (controller.signal.aborted) return;
      setError(cause instanceof Error ? cause.message : 'Não foi possível concluir a busca.');
      setPhase('idle');
      setEdge(false);
      setScene(Boolean(result));
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    run(subjectInput, term);
  }

  function reset() {
    activeRequest.current?.abort();
    activeExport.current?.abort();
    setExporting(false);
    timers.current.forEach(id => window.clearTimeout(id));
    timers.current = [];
    setPhase('idle');
    setEdge(false);
    setError('');
    setResult(null);
    setScene(false);
    requestAnimationFrame(() => document.getElementById('materia')?.focus());
  }

  async function exportPdf() {
    if (!result || exporting) return;
    const controller = new AbortController();
    activeExport.current = controller;
    setExporting(true);
    setError('');
    try {
      await downloadExam(result.subject, result.term, result.items.map(item => item.id), controller.signal);
    } catch (cause) {
      if (!controller.signal.aborted) {
        setError(cause instanceof Error ? cause.message : 'Não foi possível gerar o PDF.');
      }
    } finally {
      if (!controller.signal.aborted) setExporting(false);
    }
  }

  const found = Boolean(result && result.items.length > 0);
  const busy = phase !== 'idle';

  return <>
    <div className="screen stage">
      <Ribbons active={scene} light />
      <OrbScene mode={result ? 'results' : 'idle'} see={scene} {...signals} />
      <div className={edge ? 'edge-glow on' : 'edge-glow'} aria-hidden="true"><span className="wave" /><span className="wave-core" /></div>
      <header className="top">
        <button type="button" className="brand" onClick={reset} aria-label="Mundi, voltar ao início"><Logo size={26} /><span>mundi<i>.</i></span></button>
        <a className="credit" href="https://www.instagram.com/devpedro.js/" target="_blank" rel="noreferrer">Design &amp; Dev · @devpedro</a>
      </header>

      <main className="center">
        {!result && <section className={phase === 'leaving' ? 'hero leaving' : 'hero'} key="form" aria-busy={busy}>
          <Logo size={64} animated />
          <h1>Ferramenta para buscar exercícios de forma rápida e eficiente</h1>
          <form onSubmit={submit} noValidate className={busy ? 'prompt busy' : 'prompt'} onFocus={() => setFocused(true)} onBlur={() => setFocused(false)}>
            <div className="prompt-aura" aria-hidden="true">
              <GlyphAura boost={busy ? 1 : focused ? 0.5 : 0} />
            </div>
            <label className="prompt-label" htmlFor="materia">Matéria:</label>
            <div className="dark-input">
              <input id="materia" list="materias" maxLength={80} autoComplete="off" placeholder="Ex.: Matemática" value={subjectInput} disabled={busy} onChange={event => { setSubjectInput(event.target.value); setError(''); signal('pulse'); }} aria-invalid={Boolean(error && !subjectInput.trim())} />
            </div>
            <datalist id="materias">{subjects.map(subject => <option key={subject} value={subject} />)}</datalist>
            <label className="prompt-label" htmlFor="assunto">Exercícios sobre:</label>
            <div className="dark-input">
              <input id="assunto" maxLength={120} autoComplete="off" placeholder="Ex.: frações" value={term} disabled={busy} onChange={event => { setTerm(event.target.value); setError(''); signal('pulse'); }} aria-invalid={Boolean(error && !term.trim())} />
            </div>
            <p className="error" role="alert">{error}</p>
            <LiquidButton type="submit" busy={busy} disabled={busy}>{busy ? 'Buscando…' : 'Gerar exercícios'}</LiquidButton>
          </form>
        </section>}

        {result && <section className="results" key="results" aria-live="polite">
          <div className="results-head">
            <div>
              <small>{result.subject}</small>
              <h2>{result.term}</h2>
            </div>
            <span className="count">{result.items.length} {result.items.length === 1 ? 'exercício' : 'exercícios'}</span>
          </div>

          {!found && <div className="empty">
            <p>{result.initialCount > 0
              ? 'Você removeu todos os exercícios desta lista. Faça uma nova busca para selecionar outras questões.'
              : 'Nenhum exercício encontrado nos índices consultados. A busca ainda não cobre toda a internet. Confira os avisos abaixo ou tente outro assunto.'}</p>
            <div className="chips">{subjects.map(subject => <button type="button" disabled={busy} key={subject} onClick={() => { setSubjectInput(subject); reset(); }}>{subject}</button>)}</div>
          </div>}
          <p className="crawl-status">{result.pagesVisited} {result.pagesVisited === 1 ? 'página consultada' : 'páginas consultadas'} · Confira os enunciados antes de usar em aula.</p>
          {result.warnings.length > 0 && <details className="crawl-warnings" open><summary>Avisos da busca ({result.warnings.length})</summary><ul>{result.warnings.map(warning => <li key={warning}>{warning}</li>)}</ul></details>}

          {found && <ol ref={listRef} className={scrolls ? 'list scroll' : 'list'}>{result.items.map((item, index) => <li key={item.id} style={{ animationDelay: `${index * 60}ms` }}>
            <span className="num">{String(index + 1).padStart(2, '0')}</span>
            <div className="exercise-content">
              {item.contentHtml
                ? <div className="rich-question" dangerouslySetInnerHTML={{ __html: item.contentHtml }} />
                : <p>{item.prompt}</p>}
              <a className="source-link" href={item.sourceUrl} target="_blank" rel="noreferrer">Fonte: {item.sourceName} ↗</a>
              {item.mediaIssues?.map(issue => <small className="image-notice" key={issue}>{issue}</small>)}
            </div>
            <button type="button" className="remove" disabled={exporting} aria-label={`Remover exercício ${index + 1}`} onClick={() => setResult(current => current && { ...current, items: current.items.filter(entry => entry.id !== item.id) })}>×</button>
          </li>)}</ol>}

          {error && <p className="error export-error" role="alert">{error}</p>}
          {exporting && <p className="crawl-status" role="status">Preparando o caderno e incorporando imagens e fórmulas…</p>}
          <div className="actions">
            <button type="button" className="ghost" disabled={exporting} onClick={reset}>Nova busca</button>
            {found && <LiquidButton type="button" icon="print" busy={exporting} disabled={exporting} onClick={exportPdf}>{exporting ? 'Preparando PDF…' : 'Baixar caderno PDF'}</LiquidButton>}
          </div>
        </section>}
      </main>
    </div>

  </>;
}
