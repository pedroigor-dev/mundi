'use client';

import { useEffect, useRef } from 'react';

const bayer4 = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5];

const permutation = (() => {
  const values = Array.from({ length: 256 }, (_, index) => index);
  let seed = 7;
  for (let i = 255; i > 0; i--) {
    seed = (seed * 16807) % 2147483647;
    const j = seed % (i + 1);
    [values[i], values[j]] = [values[j], values[i]];
  }
  return [...values, ...values];
})();

const fade = (t: number) => t * t * (3 - 2 * t);
const lattice = (x: number, y: number, z: number) => permutation[permutation[permutation[x & 255] + (y & 255)] + (z & 255)] / 255;

function noise(x: number, y: number, z: number) {
  const ix = Math.floor(x), iy = Math.floor(y), iz = Math.floor(z);
  const fx = fade(x - ix), fy = fade(y - iy), fz = fade(z - iz);
  const mix = (a: number, b: number, t: number) => a + (b - a) * t;
  return mix(
    mix(mix(lattice(ix, iy, iz), lattice(ix + 1, iy, iz), fx), mix(lattice(ix, iy + 1, iz), lattice(ix + 1, iy + 1, iz), fx), fy),
    mix(mix(lattice(ix, iy, iz + 1), lattice(ix + 1, iy, iz + 1), fx), mix(lattice(ix, iy + 1, iz + 1), lattice(ix + 1, iy + 1, iz + 1), fx), fy),
    fz,
  );
}

const land = (x: number, y: number, z: number) => noise(x * 1.8, y * 1.8, z * 1.8) * 0.65 + noise(x * 4.1, y * 4.1, z * 4.1) * 0.35;

export default function Logo({ size = 56, animated = false }: { size?: number; animated?: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = ref.current;
    const context = canvas?.getContext('2d');
    if (!canvas || !context) return;
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
    const grid = size >= 40 ? 26 : 15;
    const ratio = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.round(size * ratio);
    canvas.height = Math.round(size * ratio);
    const cell = (size * ratio) / grid;
    const radius = grid * 0.36;
    const cx = grid * 0.44;
    const cy = grid * 0.57;
    const sparks = Array.from({ length: grid > 20 ? 9 : 5 }, (_, index) => ({ angle: -1.25 + index * 0.17 + Math.sin(index * 7.3) * 0.08, distance: 1.18 + ((index * 37) % 10) / 22, phase: index * 1.9 }));
    let frame = 0;
    let last = 0;
    const born = performance.now();

    const draw = (now: number) => {
      if (!reduce.matches) frame = requestAnimationFrame(draw);
      if (now - last < 50 && !reduce.matches) return;
      last = now;
      const t = reduce.matches ? 0 : (now - born) / 1000;
      const spin = t * 0.55;
      const cos = Math.cos(spin), sin = Math.sin(spin);
      const grow = animated && !reduce.matches ? Math.min(1, t / 0.8) : 1;
      context.clearRect(0, 0, canvas.width, canvas.height);
      context.fillStyle = getComputedStyle(canvas).color || '#0d0d0d';
      for (let gy = 0; gy < grid; gy++) {
        for (let gx = 0; gx < grid; gx++) {
          const dx = (gx + 0.5 - cx) / radius;
          const dy = (gy + 0.5 - cy) / radius;
          const distance = Math.hypot(dx, dy);
          if (distance > grow) continue;
          const dz = Math.sqrt(1 - distance * distance);
          const rx = dx * cos + dz * sin;
          const rz = -dx * sin + dz * cos;
          const ground = land(rx + 4, dy + 4, rz + 4) > 0.5;
          const light = Math.max(0, -dx * 0.55 - dy * 0.55 + dz * 0.63);
          const value = (ground ? 0.42 + light * 0.9 : 0.02 + light * 0.2) + (distance > 0.9 ? 0.5 : 0);
          if (value > (bayer4[(gy % 4) * 4 + (gx % 4)] + 0.5) / 16) context.fillRect(gx * cell + cell * 0.08, gy * cell + cell * 0.08, cell * 0.84, cell * 0.84);
        }
      }
      for (const spark of sparks) {
        const flicker = 0.5 + 0.5 * Math.sin(t * 3 + spark.phase);
        if (flicker < 0.25) continue;
        const reach = spark.distance + flicker * 0.12;
        const sx = Math.round(cx + Math.cos(spark.angle) * radius * reach - 0.5);
        const sy = Math.round(cy + Math.sin(spark.angle) * radius * reach - 0.5);
        if (sx < 0 || sy < 0 || sx >= grid || sy >= grid) continue;
        context.fillRect(sx * cell + cell * 0.08, sy * cell + cell * 0.08, cell * 0.84, cell * 0.84);
      }
    };

    frame = requestAnimationFrame(draw);
    const onChange = () => { cancelAnimationFrame(frame); frame = requestAnimationFrame(draw); };
    reduce.addEventListener('change', onChange);
    return () => { cancelAnimationFrame(frame); reduce.removeEventListener('change', onChange); };
  }, [size, animated]);

  return <canvas ref={ref} className="logo" width={size} height={size} style={{ width: size, height: size }} aria-hidden="true" />;
}
