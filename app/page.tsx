'use client';

import { FormEvent, useEffect, useLayoutEffect, useRef, useState } from 'react';
import OrbScene from './OrbScene';
import GlyphAura from './GlyphAura';
import Ribbons from './Ribbons';
import LiquidButton from './LiquidButton';
import Logo from './Logo';
import { searchExercises, SearchResponse } from '../lib/search-api';
import { downloadExam } from '../lib/exam-api';
import { Language, messages, subjectLabel } from '../lib/i18n';
import { translateExercises, translateQuery } from '../lib/translation-api';
import { searchReportUrl } from '../lib/search-report';

type Result = SearchResponse & { subject: string; term: string; initialCount: number };
type Phase = 'idle' | 'searching' | 'leaving';

export default function Home() {
  const [subjectInput, setSubjectInput] = useState('');
  const [term, setTerm] = useState('');
  const [pdfUrl, setPdfUrl] = useState('');
  const [firstQuestion, setFirstQuestion] = useState(1);
  const [firstPage, setFirstPage] = useState('');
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
  const [language, setLanguage] = useState<Language>('pt-BR');
  const [translating, setTranslating] = useState(false);
  const originalResult = useRef<Result | null>(null);
  const activeTranslation = useRef<AbortController | null>(null);
  const t = messages[language];

  useEffect(() => {
    try {
      if (localStorage.getItem('mundi-language') === 'en-US') setLanguage('en-US');
    } catch { /* Storage may be disabled by the browser. */ }
  }, []);

  useEffect(() => {
    document.documentElement.lang = language;
  }, [language]);

  function saveLanguage(next: Language) {
    setLanguage(next);
    try { localStorage.setItem('mundi-language', next); } catch { /* Optional preference. */ }
  }

  async function inEnglish(original: Result, signal: AbortSignal): Promise<Result> {
    const translated = await translateExercises(original.items.map(item => item.id),
      [original.subject, original.term, ...original.warnings], signal);
    return { ...original, items: translated.items, subject: translated.labels[0],
      term: translated.labels[1], warnings: translated.labels.slice(2) };
  }

  async function changeLanguage(next: Language) {
    if (phase !== 'idle' || exporting || translating || next === language) return;
    setError('');
    if (!result || !originalResult.current) { saveLanguage(next); return; }
    if (next === 'pt-BR') {
      setResult(originalResult.current);
      saveLanguage(next);
      return;
    }
    const controller = new AbortController();
    activeTranslation.current = controller;
    setTranslating(true);
    try {
      const translated = await inEnglish(originalResult.current, controller.signal);
      if (controller.signal.aborted) return;
      setResult(translated);
      saveLanguage(next);
    } catch {
      if (!controller.signal.aborted) setError(t.translateError);
    } finally {
      if (!controller.signal.aborted) setTranslating(false);
    }
  }

  function removeExercise(id: string, originalId: string) {
    setResult(current => current && { ...current, items: current.items.filter(entry => entry.id !== id) });
    if (originalResult.current) originalResult.current = { ...originalResult.current,
      items: originalResult.current.items.filter(entry => entry.id !== originalId) };
  }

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
      activeTranslation.current?.abort();
      timers.current.forEach(id => window.clearTimeout(id));
    };
  }, []);

  const later = (fn: () => void, ms: number) => { timers.current.push(window.setTimeout(fn, ms)); };
  const signal = (key: 'pulse' | 'burst' | 'deny') => setSignals(current => ({ ...current, [key]: current[key] + 1 }));

  async function run(subjectValue: string, termValue: string) {
    if (phase !== 'idle') return;
    if (!pdfUrl.trim() && (!subjectValue.trim() || !termValue.trim())) {
      setError(t.required);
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
      const query = language === 'en-US' && !pdfUrl.trim()
        ? await translateQuery(subjectValue.trim(), termValue.trim(), controller.signal)
        : { subject: subjectValue.trim(), topic: termValue.trim() };
      let response: SearchResponse;
      if (pdfUrl.trim()) {
        const imported = await fetch('/api/pdfs/import', { method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ url: pdfUrl.trim(), topic: termValue.trim(), firstQuestion,
            firstPage: firstPage ? Number(firstPage) : undefined }),
          signal: controller.signal });
        response = await imported.json();
        if (!imported.ok) throw new Error((response as unknown as { detail: string }).detail);
        query.subject = subjectValue.trim() || 'Prova em PDF';
        query.topic = termValue.trim() || 'Questões importadas';
      } else {
        response = await searchExercises(query.subject, query.topic, controller.signal);
      }
      if (controller.signal.aborted) return;
      const original = { ...response, subject: query.subject, term: query.topic, initialCount: response.items.length };
      originalResult.current = original;
      let next = original;
      if (language === 'en-US') {
        setTranslating(true);
        next = await inEnglish(original, controller.signal);
      }
      if (controller.signal.aborted) return;
      setTranslating(false);
      setPhase('leaving');
      later(() => { setResult(next); setPhase('idle'); setEdge(false); }, 450);
    } catch (cause) {
      if (controller.signal.aborted) return;
      setTranslating(false);
      setError(language === 'pt-BR' && cause instanceof Error ? cause.message : t.searchError);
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
    activeTranslation.current?.abort();
    setTranslating(false);
    originalResult.current = null;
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
      await downloadExam(result.subject, result.term, result.items.map(item => item.id), controller.signal, language);
    } catch (cause) {
      if (!controller.signal.aborted) {
        setError(language === 'pt-BR' && cause instanceof Error ? cause.message : t.pdfError);
      }
    } finally {
      if (!controller.signal.aborted) setExporting(false);
    }
  }

  const found = Boolean(result && result.items.length > 0);
  const busy = phase !== 'idle' || translating;

  const languageSwitch = <div className="card-toolbar">
    <div className="language-switch" role="group" aria-label="Language / Idioma">
            {(['pt-BR', 'en-US'] as const).map(locale => <button key={locale} type="button"
              aria-pressed={language === locale} disabled={busy || exporting}
              onClick={() => changeLanguage(locale)}>{locale.toUpperCase()}</button>)}
          </div>
  </div>;

  return <>
    <div className="screen stage">
      <Ribbons active={scene} light />
      <OrbScene mode={result ? 'results' : 'idle'} see={scene} {...signals} />
      <div className={edge ? 'edge-glow on' : 'edge-glow'} aria-hidden="true"><span className="wave" /><span className="wave-core" /></div>
      <header className="top">
        <button type="button" className="brand" onClick={reset} aria-label={t.home}><Logo size={26} /><span>mundi<i>.</i></span></button>
        <div className="header-tools">
        <a className="credit" href="https://www.instagram.com/devpedro.js/" target="_blank" rel="noreferrer">Design &amp; Dev · @devpedro</a></div>
      </header>

      <main className="center">
        {!result && <section className={phase === 'leaving' ? 'hero leaving' : 'hero'} key="form" aria-busy={busy}>
          {languageSwitch}
          <Logo size={64} animated />
          <h1>{t.title}</h1>
          <p className="subject-hint">{t.subjectHint}</p>
          <form onSubmit={submit} noValidate className={busy ? 'prompt busy' : 'prompt'} onFocus={() => setFocused(true)} onBlur={() => setFocused(false)}>
            <div className="prompt-aura" aria-hidden="true">
              <GlyphAura boost={busy ? 1 : focused ? 0.5 : 0} />
            </div>
            <label className="prompt-label" htmlFor="materia">{t.subject}</label>
            <div className="dark-input">
              <input id="materia" list="materias" maxLength={80} autoComplete="off" placeholder={t.subjectExample} value={subjectInput} disabled={busy} onChange={event => { setSubjectInput(event.target.value); setError(''); signal('pulse'); }} aria-invalid={Boolean(error && !subjectInput.trim())} />
            </div>
            <datalist id="materias">{subjects.map(subject => <option key={subject} value={subjectLabel(subject, language)} />)}</datalist>
            <label className="prompt-label" htmlFor="assunto">{t.topic}</label>
            <div className="dark-input">
              <input id="assunto" maxLength={120} autoComplete="off" placeholder={t.topicExample} value={term} disabled={busy} onChange={event => { setTerm(event.target.value); setError(''); signal('pulse'); }} aria-invalid={Boolean(error && !term.trim())} />
            </div>
            <p className="error" role="alert">{error}</p>
            <details className="pdf-import">
              <summary>{language === 'pt-BR' ? 'Importar questões de uma prova em PDF' : 'Import questions from an exam PDF'}</summary>
              <p>{language === 'pt-BR' ? 'Cole o link HTTPS direto. O assunto é um filtro opcional. Até 20 questões por vez; recortes preservam o idioma original.' : 'Paste a direct HTTPS link. Topic is an optional filter. Up to 20 questions; crops retain the original language.'}</p>
              <label className="prompt-label" htmlFor="pdf-url">PDF URL</label>
              <div className="dark-input"><input id="pdf-url" type="url" maxLength={1800} value={pdfUrl}
                disabled={busy} placeholder="https://…/prova.pdf" onChange={event => setPdfUrl(event.target.value)} /></div>
              <label className="prompt-label" htmlFor="pdf-first">{language === 'pt-BR' ? 'A partir da questão' : 'Starting at question'}</label>
              <div className="dark-input"><input id="pdf-first" type="number" min={1} max={999} value={firstQuestion}
                disabled={busy} onChange={event => setFirstQuestion(Number(event.target.value))} /></div>
              <label className="prompt-label" htmlFor="pdf-page">{language === 'pt-BR' ? 'Página inicial (opcional; lê 2 páginas)' : 'Starting page (optional; reads 2 pages)'}</label>
              <div className="dark-input"><input id="pdf-page" type="number" min={1} max={10000} value={firstPage}
                disabled={busy} placeholder={language === 'pt-BR' ? 'Automático' : 'Automatic'}
                onChange={event => setFirstPage(event.target.value)} /></div>
              {pdfUrl && <button type="button" className="ghost" disabled={busy} onClick={() => setPdfUrl('')}>{language === 'pt-BR' ? 'Voltar à busca na web' : 'Back to web search'}</button>}
            </details>
            <LiquidButton type="submit" busy={busy} disabled={busy}>{translating ? t.translating : busy ? t.searching : pdfUrl.trim() ? (language === 'pt-BR' ? 'Importar questões' : 'Import questions') : t.search}</LiquidButton>
            {busy && <p role="status">{t.startupHint}</p>}
          </form>
        </section>}

        {result && <section className="results" key="results" aria-live="polite">
          {languageSwitch}
          <div className="results-head">
            <div>
              <small>{result.subject}</small>
              <h2>{result.term}</h2>
            </div>
            <span className="count">{result.items.length} {result.items.length === 1 ? t.exercise : t.exercises}</span>
          </div>

          {!found && <div className="empty">
            <p>{result.initialCount > 0
              ? t.removedAll
              : result.webPages?.length ? t.webOnly : t.empty}</p>
            {!result.webPages?.length && <div className="chips">{subjects.map(subject => <button type="button" disabled={busy} key={subject} onClick={() => { setSubjectInput(subjectLabel(subject, language)); reset(); }}>{subjectLabel(subject, language)}</button>)}</div>}
          </div>}
          <p className="crawl-status">{result.pagesVisited} {result.pagesVisited === 1 ? t.page : t.pages} · {t.review}</p>
          {language === 'en-US' && <p className="translation-note">{t.translationNote}</p>}
          {translating && <p className="crawl-status" role="status">{t.translating}</p>}
          {result.warnings.length > 0 && <details className="crawl-warnings" open><summary>{t.warnings} ({result.warnings.length})</summary><ul>{result.warnings.map(warning => <li key={warning}>{warning}</li>)}</ul></details>}

          {Boolean(result.webPages?.length) && <details className="web-pages" open={!found}>
            <summary>{t.webTitle} ({result.webPages!.length})</summary>
            <p>{t.webNote}</p>
            <ul>{result.webPages!.map(page => <li key={page.url}>
              <a href={page.url} target="_blank" rel="noopener noreferrer">{page.title} ↗</a>
              <small>{new URL(page.url).hostname} · {page.status === 'extracted' ? t.webExtracted
                : page.status === 'unrecognized' ? t.webUnrecognized
                : page.status === 'unavailable' ? t.webUnavailable : t.webLink}</small>
            </li>)}</ul>
          </details>}
          {result.searchProvider && <p className="search-attribution">{t.webProvider}{' '}
            <a href={result.searchProvider === 'Mwmbl' ? 'https://mwmbl.org/' : result.searchProvider === 'SearXNG' ? 'https://docs.searxng.org/' : 'https://search.brave.com/'} target="_blank" rel="noreferrer">{result.searchProvider}</a>
            {result.searchProvider === 'Mwmbl' && <> · <a href="https://creativecommons.org/licenses/by-nc-sa/4.0/" target="_blank" rel="noreferrer">CC BY-NC-SA 4.0</a></>}
          </p>}

          {found && <ol ref={listRef} className={scrolls ? 'list scroll' : 'list'}>{result.items.map((item, index) => <li key={item.id} style={{ animationDelay: `${index * 60}ms` }}>
            <span className="num">{String(index + 1).padStart(2, '0')}</span>
            <div className="exercise-content">
              {item.contentHtml
                ? <div className="rich-question" dangerouslySetInnerHTML={{ __html: item.contentHtml }} />
                : <p>{item.prompt}</p>}
              <a className="source-link" href={item.sourceUrl} target="_blank" rel="noreferrer">{t.source} {item.sourceName} ↗</a>
              {item.mediaIssues?.map(issue => <small className="image-notice" key={issue}>{language === 'en-US' ? 'An image could not be preserved. Check the original source.' : issue}</small>)}
            </div>
            <button type="button" className="remove" disabled={exporting || translating} aria-label={`${t.remove} ${index + 1}`} onClick={() => removeExercise(item.id, item.originalId)}>×</button>
          </li>)}</ol>}

          <p className="search-feedback">
            <a href={searchReportUrl(result)} target="_blank" rel="noopener noreferrer">{t.report} ↗</a>
            <small>{t.reportNote}</small>
          </p>
          {error && <p className="error export-error" role="alert">{error}</p>}
          {exporting && <p className="crawl-status" role="status">{t.preparing}</p>}
          <div className="actions">
            <button type="button" className="ghost" disabled={exporting || translating} onClick={reset}>{t.newSearch}</button>
            {found && <LiquidButton type="button" icon="print" busy={exporting} disabled={exporting || translating} onClick={exportPdf}>{exporting ? t.preparingPdf : t.pdf}</LiquidButton>}
          </div>
        </section>}
      </main>
    </div>

  </>;
}
