'use client';

import { useEffect, useRef } from 'react';

const glyphs = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789#*+-:=<>/';

export default function GlyphAura({ boost = 0 }: { boost?: number }) {
  const ref = useRef<HTMLCanvasElement>(null);
  const boostRef = useRef(boost);
  boostRef.current = boost;

  useEffect(() => {
    const canvas = ref.current;
    const context = canvas?.getContext('2d');
    if (!canvas || !context) return;
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
    const cellW = 9;
    const cellH = 13;
    let cols = 0, rows = 0, frame = 0, last = 0, level = 0;
    let chars: string[] = [];
    let seeds: number[] = [];

    const resize = () => {
      const ratio = Math.min(window.devicePixelRatio || 1, 2);
      const width = canvas.clientWidth;
      const height = canvas.clientHeight;
      canvas.width = Math.round(width * ratio);
      canvas.height = Math.round(height * ratio);
      context.setTransform(ratio, 0, 0, ratio, 0, 0);
      cols = Math.ceil(width / cellW);
      rows = Math.ceil(height / cellH);
      chars = Array.from({ length: cols * rows }, () => glyphs[Math.floor(Math.random() * glyphs.length)]);
      seeds = Array.from({ length: cols * rows }, () => Math.random());
    };

    const draw = (now: number) => {
      if (!reduce.matches) frame = requestAnimationFrame(draw);
      if (now - last < 66 && !reduce.matches) return;
      last = now;
      level += (boostRef.current - level) * 0.15;
      const width = canvas.clientWidth;
      const height = canvas.clientHeight;
      context.clearRect(0, 0, width, height);
      context.font = '600 10px ui-monospace, "SFMono-Regular", Menlo, Consolas, monospace';
      context.textBaseline = 'top';
      const t = now / 1000;
      const warm = { x: width * (0.2 + Math.sin(t * 0.5) * 0.03), y: height * 0.36 };
      const cool = { x: width * (0.8 + Math.cos(t * 0.45) * 0.03), y: height * 0.66 };
      const spread = Math.min(width, height) * (0.5 + level * 0.15);
      for (let y = 0; y < rows; y++) {
        for (let x = 0; x < cols; x++) {
          const index = y * cols + x;
          if (!reduce.matches && Math.random() < 0.04 + level * 0.1) chars[index] = glyphs[Math.floor(Math.random() * glyphs.length)];
          const px = x * cellW;
          const py = y * cellH;
          const a = Math.exp(-(((px - warm.x) ** 2) / (spread * spread * 1.6) + ((py - warm.y) ** 2) / (spread * spread * 0.35)));
          const b = Math.exp(-(((px - cool.x) ** 2) / (spread * spread * 1.6) + ((py - cool.y) ** 2) / (spread * spread * 0.35)));
          const flicker = 0.55 + 0.45 * Math.sin(t * (1.5 + seeds[index] * 3) + seeds[index] * 40);
          const alpha = (a + b) * flicker * (0.5 + level * 0.4);
          if (alpha < 0.05) continue;
          context.fillStyle = a > b ? `rgba(255,112,64,${Math.min(0.9, alpha)})` : `rgba(80,140,255,${Math.min(0.9, alpha)})`;
          context.fillText(chars[index], px, py);
        }
      }
    };

    resize();
    frame = requestAnimationFrame(draw);
    const observer = new ResizeObserver(() => { resize(); if (reduce.matches) requestAnimationFrame(draw); });
    observer.observe(canvas);
    return () => { cancelAnimationFrame(frame); observer.disconnect(); };
  }, []);

  return <canvas ref={ref} className="glyph-aura" aria-hidden="true" />;
}
