'use client';

import { useEffect, useRef } from 'react';

export const ribbonShader = /* glsl */ `
  precision highp float;
  uniform vec2 uRes;
  uniform float uTime;
  uniform float uIntro;
  uniform float uLight;

  float band(float f, float sharp) {
    return exp(-pow((1.0 - f) * sharp, 2.0));
  }

  vec3 ribbons(vec2 p, float t, out vec3 pearl) {
    vec2 c = vec2(1.45, -0.55);
    vec2 d = p - c;
    float r = length(d);
    vec2 n = d / max(r, 1e-4);
    float a = atan(d.y, d.x);
    r += 0.018 * sin(a * 3.0 + t * 0.35) + 0.01 * sin(a * 7.0 - t * 0.5 + r * 4.0);
    float x = r * 5.6 - t * 0.09;
    float id = floor(x);
    float f = fract(x);

    float body = smoothstep(0.0, 1.0, f);
    vec3 col = vec3(0.02 + 0.09 * body * body + 0.1 * pow(body, 7.0));
    float sheen = pow(0.5 + 0.5 * sin(a * 2.0 + id * 0.9 - t * 0.25), 3.0);
    col += vec3(0.06) * sheen * body;

    float light = smoothstep(-0.2, 0.95, dot(n, normalize(vec2(-0.75, 0.66))));
    float travel = 0.5 + 0.5 * sin(a * 6.0 - t * 1.1 + id * 2.1);
    float glint = pow(travel, 16.0) + 0.8 * pow(0.5 + 0.5 * sin(a * 4.0 + t * 0.7 + id * 3.3), 22.0);
    float lit = light * (0.03 + 2.2 * glint);

    float spread = 0.07 + 0.025 * sin(id * 1.3 + t * 0.4);
    float red = band(fract(x + spread), 7.0);
    float mid = band(fract(x + spread * 0.3), 8.0);
    float blue = band(fract(x - spread * 0.6), 7.0);
    vec3 flare = vec3(1.0, 0.5, 0.18) * red * 1.3 + vec3(1.0, 0.95, 0.88) * mid * 1.5 + vec3(0.25, 0.55, 1.0) * blue * 1.4;
    col += flare * lit * 1.8;

    float rim = band(f, 70.0);
    col += vec3(0.8, 0.88, 1.0) * rim * (0.12 + lit);
    col *= mix(0.2, 1.0, smoothstep(1.0, 0.93, f));

    vec3 l = vec3(0.985 - 0.06 * (1.0 - body) - 0.12 * pow(body, 8.0));
    l += vec3(0.03) * sheen * body;
    l = mix(l, vec3(1.0, 0.62, 0.3), clamp(red * lit * 0.75, 0.0, 1.0));
    l = mix(l, vec3(0.36, 0.6, 1.0), clamp(blue * lit * 0.75, 0.0, 1.0));
    l = mix(l, vec3(1.0), clamp(mid * lit * 0.6, 0.0, 1.0));
    l -= vec3(0.22, 0.2, 0.17) * rim * (0.5 + 0.5 * light);
    l *= mix(0.84, 1.0, smoothstep(1.0, 0.93, f));
    pearl = l;
    return col;
  }

  void main() {
    vec2 p = (gl_FragCoord.xy - 0.5 * uRes) / uRes.y;
    float t = uTime;
    vec3 pearl;
    vec3 col = ribbons(p, t, pearl);
    float grain = fract(sin(dot(gl_FragCoord.xy + t, vec2(12.9898, 78.233))) * 43758.5453) - 0.5;
    if (uLight > 0.5) {
      float reach = smoothstep(-0.95, 0.25, p.x) * smoothstep(2.1, 0.4, length(p - vec2(0.45, -0.1)));
      vec3 light = mix(vec3(1.0), pearl, reach) + grain * 0.012;
      gl_FragColor = vec4(mix(vec3(1.0), light, uIntro), 1.0);
      return;
    }
    col *= smoothstep(1.9, 0.2, length(p - vec2(0.45, -0.1)));
    col *= mix(0.25, 1.0, smoothstep(-0.9, 0.2, p.x));
    col = 1.0 - exp(-col * 1.5);
    col = pow(col, vec3(0.92));
    col += grain * 0.025;
    gl_FragColor = vec4(col * uIntro, 1.0);
  }
`;

const vertex = `attribute vec2 position; void main() { gl_Position = vec4(position, 0.0, 1.0); }`;

export default function Ribbons({ active, light = false }: { active: boolean; light?: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null);
  const activeRef = useRef(active);
  activeRef.current = active;
  const kick = useRef<() => void>(() => {});

  useEffect(() => {
    const canvas = ref.current;
    const gl = canvas?.getContext('webgl', { antialias: false, premultipliedAlpha: false });
    if (!canvas || !gl) return;
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
    if (reduce.matches) return;
    const compile = (type: number, source: string) => {
      const shader = gl.createShader(type)!;
      gl.shaderSource(shader, source);
      gl.compileShader(shader);
      return shader;
    };
    const program = gl.createProgram()!;
    gl.attachShader(program, compile(gl.VERTEX_SHADER, vertex));
    gl.attachShader(program, compile(gl.FRAGMENT_SHADER, ribbonShader));
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) return;
    gl.useProgram(program);
    const buffer = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    const position = gl.getAttribLocation(program, 'position');
    gl.enableVertexAttribArray(position);
    gl.vertexAttribPointer(position, 2, gl.FLOAT, false, 0, 0);
    const uRes = gl.getUniformLocation(program, 'uRes');
    const uTime = gl.getUniformLocation(program, 'uTime');
    const uIntro = gl.getUniformLocation(program, 'uIntro');
    gl.uniform1f(gl.getUniformLocation(program, 'uLight'), light ? 1 : 0);
    canvas.dataset.ready = 'true';

    let frame = 0;
    let running = false;
    let intro = 0;
    let last = performance.now();
    const start = last;

    const resize = () => {
      const ratio = Math.min(window.devicePixelRatio || 1, 1.5);
      canvas.width = Math.round(canvas.clientWidth * ratio);
      canvas.height = Math.round(canvas.clientHeight * ratio);
      gl.viewport(0, 0, canvas.width, canvas.height);
    };

    const render = (now: number) => {
      const dt = Math.min(0.25, Math.max(0, (now - last) / 1000));
      last = now;
      intro = Math.min(1, Math.max(0, intro + (activeRef.current ? 1 : -1) * dt * 1.6));
      gl.uniform2f(uRes, canvas.width, canvas.height);
      gl.uniform1f(uTime, (now - start) / 1000 + 20);
      gl.uniform1f(uIntro, intro * intro * (3 - 2 * intro));
      gl.drawArrays(gl.TRIANGLES, 0, 3);
      if (!activeRef.current && intro <= 0) { running = false; return; }
      frame = requestAnimationFrame(render);
    };

    kick.current = () => {
      if (running) return;
      running = true;
      last = performance.now();
      frame = requestAnimationFrame(render);
    };

    resize();
    window.addEventListener('resize', resize);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener('resize', resize);
      gl.deleteProgram(program);
      gl.deleteBuffer(buffer);
      kick.current = () => {};
    };
  }, [light]);

  useEffect(() => { if (active) kick.current(); }, [active]);

  return (
    <div className={`ribbons${light ? ' light' : ''}${active ? ' on' : ''}`} aria-hidden="true">
      <canvas ref={ref} />
    </div>
  );
}
