'use client';

import { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';

type Props = { mode: 'idle' | 'results'; pulse: number; burst: number; deny: number; dark?: boolean; see?: boolean };

const ORB_RADIUS = 0.3;
const SPARKS = 1400;
const DUST = 260;
const HAND_POINTS = 2800;
const ORB_POINTS = 700;
const COSMOS = HAND_POINTS + ORB_POINTS;

const chains = {
  index: ['index-finger-metacarpal', 'index-finger-phalanx-proximal', 'index-finger-phalanx-intermediate', 'index-finger-phalanx-distal', 'index-finger-tip'],
  middle: ['middle-finger-metacarpal', 'middle-finger-phalanx-proximal', 'middle-finger-phalanx-intermediate', 'middle-finger-phalanx-distal', 'middle-finger-tip'],
  ring: ['ring-finger-metacarpal', 'ring-finger-phalanx-proximal', 'ring-finger-phalanx-intermediate', 'ring-finger-phalanx-distal', 'ring-finger-tip'],
  pinky: ['pinky-finger-metacarpal', 'pinky-finger-phalanx-proximal', 'pinky-finger-phalanx-intermediate', 'pinky-finger-phalanx-distal', 'pinky-finger-tip'],
  thumb: ['thumb-metacarpal', 'thumb-phalanx-proximal', 'thumb-phalanx-distal', 'thumb-tip'],
};

const orbVertex = /* glsl */ `
  varying vec3 vPos;
  varying vec3 vNormal;
  varying vec3 vView;
  void main() {
    vPos = position;
    vNormal = normalize(normalMatrix * normal);
    vec4 mv = modelViewMatrix * vec4(position, 1.0);
    vView = normalize(-mv.xyz);
    gl_Position = projectionMatrix * mv;
  }
`;

const orbFragment = /* glsl */ `
  uniform float uTime;
  uniform float uEnergy;
  uniform float uFlash;
  varying vec3 vPos;
  varying vec3 vNormal;
  varying vec3 vView;
  float hash(vec3 p) { return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453); }
  float noise(vec3 p) {
    vec3 i = floor(p); vec3 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
  }
  float fbm(vec3 p) { float v = 0.0; float a = 0.5; for (int i = 0; i < 5; i++) { v += a * noise(p); p *= 2.03; a *= 0.5; } return v; }
  void main() {
    vec3 p = normalize(vPos) * 2.2;
    float warp = fbm(p + vec3(0.0, uTime * 0.25, uTime * 0.12));
    float clouds = fbm(p * 1.4 + warp * 1.8 - vec3(uTime * 0.18, 0.0, 0.0));
    float facing = clamp(dot(vNormal, vView), 0.0, 1.0);
    float dark = smoothstep(0.38, 0.58, clouds) * smoothstep(0.05, 0.7, facing);
    float rim = pow(1.0 - facing, 2.5);
    float value = 0.95 + uEnergy * 0.35 + uFlash * 4.0;
    value *= 1.0 - dark * (0.93 - uFlash * 0.6);
    value += rim * 0.9;
    gl_FragColor = vec4(vec3(value), 1.0);
  }
`;

const particleVertex = /* glsl */ `
  attribute float alpha;
  attribute float size;
  varying float vAlpha;
  void main() {
    vAlpha = alpha;
    gl_PointSize = size;
    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  }
`;

const particleFragment = /* glsl */ `
  varying float vAlpha;
  void main() { gl_FragColor = vec4(vec3(vAlpha * 1.6), 1.0); }
`;

const ditherVertex = /* glsl */ `
  void main() { gl_Position = vec4(position.xy, 0.0, 1.0); }
`;

const ditherFragment = /* glsl */ `
  precision highp float;
  uniform sampler2D tScene;
  uniform vec2 uGrid;
  uniform vec2 uViewport;
  uniform float uCell;
  uniform float uTime;
  uniform float uReveal;
  uniform vec2 uOrb;
  uniform vec4 uClear;
  uniform float uClearAmount;
  uniform float uExposure;
  uniform float uDark;
  uniform float uSee;
  uniform vec2 uHand;
  uniform vec2 uFocus;
  uniform float uFocusFloor;
  float bayer2(vec2 a) { a = floor(a); return fract(a.x / 2.0 + a.y * a.y * 0.75); }
  float bayer4(vec2 a) { return bayer2(0.5 * a) * 0.25 + bayer2(a); }
  float bayer8(vec2 a) { return bayer4(0.5 * a) * 0.25 + bayer2(a); }
  float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
  void main() {
    vec2 cell = floor(gl_FragCoord.xy / uCell);
    vec2 uv = (cell + 0.5) / uGrid;
    vec3 color = pow(max(texture2D(tScene, uv).rgb, 0.0), vec3(1.0 / 2.2));
    float l = dot(color, vec3(0.2126, 0.7152, 0.0722));
    l = 1.0 - exp(-l * uExposure);
    l = pow(l, 1.25);
    l = mix(l, pow(l, 1.9) * 0.8, uDark);
    vec2 px = vec2(gl_FragCoord.x, uViewport.y - gl_FragCoord.y);
    vec2 d = (px - uClear.xy) / uClear.zw;
    l *= 1.0 - uClearAmount * (1.0 - smoothstep(0.4, 1.0, dot(d, d))) * 0.92;
    l *= mix(uFocusFloor, 1.0, smoothstep(uFocus.y, uFocus.x, length(px - uHand)));
    l *= smoothstep(uReveal, uReveal - 220.0, length(px - uOrb));
    l += (hash(cell + floor(uTime * 20.0)) - 0.5) * 0.045 * step(0.03, l);
    float ink = l > 0.012 && l > bayer8(cell) ? 1.0 : 0.0;
    vec3 inkColor = mix(vec3(0.051), vec3(0.96), uDark);
    float paper = (1.0 - uDark) * (1.0 - uSee);
    float alpha = mix(paper, 1.0, ink);
    gl_FragColor = vec4(mix(vec3(paper), inkColor, ink), alpha);
  }
`;

function radialTexture(stops: [number, string][]) {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = 128;
  const context = canvas.getContext('2d')!;
  const gradient = context.createRadialGradient(64, 64, 0, 64, 64, 64);
  for (const [offset, color] of stops) gradient.addColorStop(offset, color);
  context.fillStyle = gradient;
  context.fillRect(0, 0, 128, 128);
  return new THREE.CanvasTexture(canvas);
}

function rayTexture() {
  const canvas = document.createElement('canvas');
  canvas.width = 64;
  canvas.height = 256;
  const context = canvas.getContext('2d')!;
  const along = context.createLinearGradient(0, 256, 0, 0);
  along.addColorStop(0, 'rgba(255,255,255,1)');
  along.addColorStop(0.35, 'rgba(255,255,255,0.35)');
  along.addColorStop(1, 'rgba(255,255,255,0)');
  context.fillStyle = along;
  context.fillRect(0, 0, 64, 256);
  context.globalCompositeOperation = 'destination-in';
  const across = context.createLinearGradient(0, 0, 64, 0);
  across.addColorStop(0, 'rgba(0,0,0,0)');
  across.addColorStop(0.5, 'rgba(0,0,0,1)');
  across.addColorStop(1, 'rgba(0,0,0,0)');
  context.fillStyle = across;
  context.fillRect(0, 0, 64, 256);
  return new THREE.CanvasTexture(canvas);
}

export default function OrbScene({ mode, pulse, burst, deny, dark = false, see = false }: Props) {
  const ref = useRef<HTMLCanvasElement>(null);
  const modeRef = useRef(mode);
  const darkRef = useRef(dark);
  darkRef.current = dark;
  const seeRef = useRef(see);
  seeRef.current = see;
  const signals = useRef({ pulse: 0, burst: 0, deny: 0 });
  modeRef.current = mode;

  useEffect(() => { signals.current.pulse++; }, [pulse]);
  useEffect(() => { signals.current.burst++; }, [burst]);
  useEffect(() => { signals.current.deny++; }, [deny]);

  useEffect(() => {
    const canvas = ref.current;
    if (!canvas) return;
    let renderer: THREE.WebGLRenderer;
    try {
      renderer = new THREE.WebGLRenderer({ canvas, antialias: false, alpha: true, powerPreference: 'high-performance' });
      renderer.setClearColor(0x000000, 0);
    } catch {
      return;
    }
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;

    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
    const seen = { ...signals.current };
    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0x000000);
    const camera = new THREE.PerspectiveCamera(26, 1, 0.1, 100);
    const renderTarget = new THREE.WebGLRenderTarget(1, 1, { minFilter: THREE.NearestFilter, magFilter: THREE.NearestFilter, type: THREE.HalfFloatType });

    scene.add(new THREE.HemisphereLight(0xffffff, 0x000000, 0.03));
    const rim = new THREE.DirectionalLight(0xffffff, 0.9);
    rim.position.set(2, 3, -3);
    scene.add(rim);

    const orbUniforms = { uTime: { value: 0 }, uEnergy: { value: 0 }, uFlash: { value: 0 } };
    const orb = new THREE.Mesh(new THREE.SphereGeometry(ORB_RADIUS, 64, 48), new THREE.ShaderMaterial({ uniforms: orbUniforms, vertexShader: orbVertex, fragmentShader: orbFragment }));
    scene.add(orb);

    const light = new THREE.PointLight(0xffffff, 9, 0, 2);
    light.castShadow = true;
    light.shadow.mapSize.set(1024, 1024);
    light.shadow.camera.near = ORB_RADIUS * 1.05;
    light.shadow.bias = -0.003;
    light.shadow.radius = 4;
    scene.add(light);

    const haloTexture = radialTexture([[0, 'rgba(255,255,255,1)'], [0.18, 'rgba(255,255,255,0.45)'], [0.45, 'rgba(255,255,255,0.1)'], [1, 'rgba(255,255,255,0)']]);
    const halo = new THREE.Sprite(new THREE.SpriteMaterial({ map: haloTexture, blending: THREE.AdditiveBlending, depthWrite: false, transparent: true }));
    scene.add(halo);

    const rays = new THREE.Group();
    const rayMap = rayTexture();
    const rayList: { mesh: THREE.Mesh; base: number; length: number; speed: number }[] = [];
    for (let i = 0; i < 9; i++) {
      const geometry = new THREE.PlaneGeometry(1, 1);
      geometry.translate(0, 0.5, 0);
      const mesh = new THREE.Mesh(geometry, new THREE.MeshBasicMaterial({ map: rayMap, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, opacity: 0.5 }));
      rayList.push({ mesh, base: 0.35 + (i - 4) * 0.2 + (Math.random() - 0.5) * 0.12, length: 1.6 + Math.random() * 1.8, speed: 0.3 + Math.random() * 0.5 });
      rays.add(mesh);
    }
    scene.add(rays);

    const ring = new THREE.Mesh(new THREE.RingGeometry(0.96, 1, 96), new THREE.MeshBasicMaterial({ color: 0xffffff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, opacity: 0 }));
    scene.add(ring);

    const sparkGeometry = new THREE.BufferGeometry();
    const sparkPositions = new Float32Array(SPARKS * 3);
    const sparkAlpha = new Float32Array(SPARKS);
    const sparkSize = new Float32Array(SPARKS);
    const sparkVelocity = new Float32Array(SPARKS * 3);
    const sparkLife = new Float32Array(SPARKS);
    const sparkMax = new Float32Array(SPARKS);
    sparkGeometry.setAttribute('position', new THREE.BufferAttribute(sparkPositions, 3));
    sparkGeometry.setAttribute('alpha', new THREE.BufferAttribute(sparkAlpha, 1));
    sparkGeometry.setAttribute('size', new THREE.BufferAttribute(sparkSize, 1));
    const particleMaterial = new THREE.ShaderMaterial({ vertexShader: particleVertex, fragmentShader: particleFragment, blending: THREE.AdditiveBlending, depthWrite: false, transparent: true });
    const sparks = new THREE.Points(sparkGeometry, particleMaterial);
    sparks.frustumCulled = false;
    scene.add(sparks);
    let sparkCursor = 0;

    const dustGeometry = new THREE.BufferGeometry();
    const dustPositions = new Float32Array(DUST * 3);
    const dustAlpha = new Float32Array(DUST);
    const dustSize = new Float32Array(DUST);
    const dustSeed = new Float32Array(DUST);
    for (let i = 0; i < DUST; i++) {
      dustPositions.set([(Math.random() - 0.5) * 16, (Math.random() - 0.5) * 9, (Math.random() - 0.5) * 6 - 1], i * 3);
      dustSize[i] = Math.random() < 0.85 ? 1 : 2;
      dustSeed[i] = Math.random() * 100;
    }
    dustGeometry.setAttribute('position', new THREE.BufferAttribute(dustPositions, 3));
    dustGeometry.setAttribute('alpha', new THREE.BufferAttribute(dustAlpha, 1));
    dustGeometry.setAttribute('size', new THREE.BufferAttribute(dustSize, 1));
    const dust = new THREE.Points(dustGeometry, particleMaterial);
    dust.frustumCulled = false;
    scene.add(dust);

    const cosmosGeometry = new THREE.BufferGeometry();
    const cosmosPositions = new Float32Array(COSMOS * 3);
    const cosmosAlpha = new Float32Array(COSMOS);
    const cosmosSize = new Float32Array(COSMOS);
    const cosmosHome = new Float32Array(COSMOS * 3);
    const cosmosSky = new Float32Array(COSMOS * 3);
    const cosmosDelay = new Float32Array(COSMOS);
    const cosmosArc = new Float32Array(COSMOS);
    const cosmosSeed = new Float32Array(COSMOS);
    for (let i = 0; i < COSMOS; i++) {
      cosmosSize[i] = Math.random() < 0.8 ? 1 : 2;
      cosmosSeed[i] = Math.random() * 100;
      cosmosArc[i] = (Math.random() - 0.3) * 1.2;
      cosmosDelay[i] = i < HAND_POINTS ? Math.random() * 0.4 : 0.15 + Math.random() * 0.3;
    }
    cosmosGeometry.setAttribute('position', new THREE.BufferAttribute(cosmosPositions, 3));
    cosmosGeometry.setAttribute('alpha', new THREE.BufferAttribute(cosmosAlpha, 1));
    cosmosGeometry.setAttribute('size', new THREE.BufferAttribute(cosmosSize, 1));
    const cosmos = new THREE.Points(cosmosGeometry, particleMaterial);
    cosmos.frustumCulled = false;
    cosmos.visible = false;
    scene.add(cosmos);
    let cosmosReady = false;
    let handMesh: THREE.SkinnedMesh | null = null;
    let handMaterial: THREE.MeshStandardMaterial | null = null;

    const hand = new THREE.Group();
    scene.add(hand);
    const bones: Record<string, THREE.Object3D> = {};
    const rest: Record<string, { p: THREE.Vector3; q: THREE.Quaternion }> = {};
    let handReady = false;
    const zAxis = new THREE.Vector3(0, 0, 1);
    const xAxis = new THREE.Vector3(1, 0, 0);
    const step = new THREE.Quaternion();
    let thumbAxis = new THREE.Vector3();

    const curl = (chain: string[], angles: number[], axis: THREE.Vector3) => {
      const rotation = new THREE.Quaternion();
      const position = rest[chain[0]].p.clone();
      const offset = new THREE.Vector3();
      chain.forEach((name, index) => {
        if (index > 0) position.add(offset.copy(rest[name].p).sub(rest[chain[index - 1]].p).applyQuaternion(rotation));
        bones[name].position.copy(position);
        rotation.premultiply(step.setFromAxisAngle(axis, angles[index] ?? 0));
        bones[name].quaternion.copy(rest[name].q).premultiply(rotation);
      });
    };

    const pose = (grip: number, breathe: number) => {
      if (!handReady) return;
      const c1 = 0.55 + grip * 0.35 + breathe * 0.03;
      const c2 = 0.6 + grip * 0.45 + breathe * 0.04;
      const c3 = 0.45 + grip * 0.3;
      curl(chains.index, [0.05, c1 * 0.9, c2, c3], zAxis);
      curl(chains.middle, [0.08, c1, c2, c3], zAxis);
      curl(chains.ring, [0.12, c1 * 1.1, c2 * 1.05, c3], zAxis);
      curl(chains.pinky, [0.16, c1 * 1.2, c2 * 1.1, c3], zAxis);
      curl(chains.thumb, [0, 0.1 + grip * 0.25, 0.1 + grip * 0.2], thumbAxis);
    };

    new GLTFLoader().load('/models/hand.glb', gltf => {
      const root = gltf.scene;
      root.scale.setScalar(12);
      root.traverse(object => {
        if ((object as THREE.Bone).isBone) bones[object.name] = object;
        const mesh = object as THREE.SkinnedMesh;
        if (mesh.isSkinnedMesh) {
          handMaterial = new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 0.62, metalness: 0, transparent: true });
          mesh.material = handMaterial;
          handMesh = mesh;
          mesh.castShadow = true;
          mesh.receiveShadow = true;
          mesh.frustumCulled = false;
        }
      });
      if (!bones['wrist'] || !bones['thumb-tip']) return;
      for (const [name, bone] of Object.entries(bones)) rest[name] = { p: bone.position.clone(), q: bone.quaternion.clone() };
      thumbAxis = rest['thumb-tip'].p.clone().sub(rest['thumb-metacarpal'].p).normalize().cross(xAxis).normalize();
      const orientation = new THREE.Quaternion().setFromEuler(new THREE.Euler(0.3, 0.6, -0.3, 'XYZ'));
      orientation.multiply(new THREE.Quaternion().setFromAxisAngle(zAxis, Math.PI / 2));
      hand.quaternion.copy(orientation);
      hand.add(root);
      handReady = true;
      pose(0, 0);
      hand.updateMatrixWorld(true);
      const a = new THREE.Vector3(); const b = new THREE.Vector3(); const c = new THREE.Vector3();
      bones['middle-finger-metacarpal'].getWorldPosition(a);
      bones['middle-finger-phalanx-proximal'].getWorldPosition(b);
      bones['ring-finger-metacarpal'].getWorldPosition(c);
      const center = a.add(b).add(c).multiplyScalar(1 / 3);
      const normal = xAxis.clone().applyQuaternion(orientation).normalize();
      hand.position.sub(center.addScaledVector(normal, ORB_RADIUS * 1.15));
    });

    const ditherUniforms = {
      tScene: { value: renderTarget.texture }, uGrid: { value: new THREE.Vector2() }, uViewport: { value: new THREE.Vector2() },
      uCell: { value: 3 }, uTime: { value: 0 }, uReveal: { value: 0 }, uOrb: { value: new THREE.Vector2() },
      uClear: { value: new THREE.Vector4() }, uClearAmount: { value: 1 }, uExposure: { value: 1.5 },
      uHand: { value: new THREE.Vector2() }, uFocus: { value: new THREE.Vector2() }, uDark: { value: 0 }, uSee: { value: 0 }, uFocusFloor: { value: 0.3 },
    };
    const postScene = new THREE.Scene();
    const postGeometry = new THREE.BufferGeometry();
    postGeometry.setAttribute('position', new THREE.BufferAttribute(new Float32Array([-1, -1, 0, 3, -1, 0, -1, 3, 0]), 3));
    const post = new THREE.Mesh(postGeometry, new THREE.ShaderMaterial({ uniforms: ditherUniforms, vertexShader: ditherVertex, fragmentShader: ditherFragment, depthTest: false, depthWrite: false, transparent: true, blending: THREE.NoBlending }));
    post.frustumCulled = false;
    postScene.add(post);
    const postCamera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);

    const state = { x: 0, y: 0, z: 0, vx: 0, vy: 0, vz: 0, energy: 0.2, flash: 0, shake: 0, lift: 0, ringScale: 0, ringAlpha: 0 };
    const pointer = { x: 0, y: 0, active: false };
    const look = { x: 0, y: 0 };
    let width = 0, height = 0, frame = 0, last = performance.now(), distance = 10, spawnDebt = 0;
    let lastReal = last, darkLevel = 0, seeLevel = 0;
    const born = last;

    const layout = () => {
      const mobile = width < 760;
      return {
        mobile,
        radiusPx: Math.min(width, height) * (mobile ? 0.085 : 0.1),
        rest: mobile ? { x: width * 0.62, y: height * 0.885 } : { x: Math.max(width * 0.76, width / 2 + 340), y: height * 0.5 },
        clear: mobile ? new THREE.Vector4(width / 2, height * 0.46, width * 0.62, height * 0.27) : new THREE.Vector4(width / 2, height * 0.52, 235, 300),
      };
    };

    const frameCamera = () => {
      const { radiusPx: size, rest: { x, y } } = layout();
      const ratio = renderer.getPixelRatio();
      distance = (ORB_RADIUS * (height / 2)) / (Math.tan(THREE.MathUtils.degToRad(camera.fov / 2)) * size);
      camera.setViewOffset(width, height, width / 2 - x, height / 2 - y, width, height);
      camera.updateProjectionMatrix();
      ditherUniforms.uHand.value.set((x + size * 0.7) * ratio, (y - size * 0.6) * ratio);
      ditherUniforms.uFocus.value.set(size * 3.1 * ratio, size * 4.6 * ratio);
    };

    const resize = () => {
      width = canvas.clientWidth;
      height = canvas.clientHeight;
      if (width < 2 || height < 2) return;
      const ratio = Math.min(window.devicePixelRatio || 1, 2);
      renderer.setPixelRatio(ratio);
      renderer.setSize(width, height, false);
      const cell = Math.max(2, Math.round((width < 760 ? 2 : 2.4) * ratio));
      const cols = Math.ceil((width * ratio) / cell);
      const rows = Math.ceil((height * ratio) / cell);
      renderTarget.setSize(cols, rows);
      ditherUniforms.uCell.value = cell;
      ditherUniforms.uGrid.value.set(cols, rows);
      ditherUniforms.uViewport.value.set(width * ratio, height * ratio);
      ditherUniforms.uClear.value.copy(layout().clear).multiplyScalar(ratio);
      camera.aspect = width / height;
      frameCamera();
    };

    const emit = (count: number, speed: number) => {
      const direction = new THREE.Vector3();
      for (let n = 0; n < count; n++) {
        const i = sparkCursor;
        sparkCursor = (sparkCursor + 1) % SPARKS;
        direction.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize();
        if (speed < 3) { direction.y = Math.abs(direction.y) + 0.35; direction.x -= 0.25; direction.normalize(); }
        const radius = ORB_RADIUS;
        sparkPositions.set([state.x + direction.x * radius, state.y + direction.y * radius, state.z + direction.z * radius], i * 3);
        const velocity = speed * (0.25 + Math.random() * 0.9);
        sparkVelocity.set([direction.x * velocity, direction.y * velocity, direction.z * velocity], i * 3);
        sparkLife[i] = 0;
        sparkMax[i] = 0.8 + Math.random() * 2.2;
        sparkSize[i] = Math.random() < 0.75 ? 1 : 2;
      }
    };

    const project = new THREE.Vector3();

    const sampleCosmos = () => {
      if (!handMesh) return;
      hand.updateMatrixWorld(true);
      handMesh.skeleton.update();
      const vertex = new THREE.Vector3();
      const count = handMesh.geometry.attributes.position.count;
      for (let i = 0; i < HAND_POINTS; i++) {
        handMesh.getVertexPosition(Math.floor(Math.random() * count), vertex);
        vertex.applyMatrix4(handMesh.matrixWorld);
        cosmosHome.set([vertex.x + (Math.random() - 0.5) * 0.02, vertex.y + (Math.random() - 0.5) * 0.02, vertex.z + (Math.random() - 0.5) * 0.02], i * 3);
      }
      for (let i = HAND_POINTS; i < COSMOS; i++) {
        vertex.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().multiplyScalar(ORB_RADIUS * Math.cbrt(Math.random()) * orb.scale.x).add(orb.position);
        cosmosHome.set([vertex.x, vertex.y, vertex.z], i * 3);
      }
      for (let i = 0; i < COSMOS; i++) {
        if (Math.random() < 0.3) {
          cosmosSky[i * 3] = Math.random() * 2 - 1;
          cosmosSky[i * 3 + 1] = Math.random() * 2 - 1;
        } else {
          const radius = Math.pow(Math.random(), 0.6) * 1.15;
          const angle = (i % 3) * 2.094 + radius * 3.4 + (Math.random() - 0.5) * 0.7;
          cosmosSky[i * 3] = Math.cos(angle) * radius;
          cosmosSky[i * 3 + 1] = Math.sin(angle) * radius * 0.9;
        }
        cosmosSky[i * 3 + 2] = 0.7 + Math.random() * 0.7;
      }
      cosmosReady = true;
    };

    let dissolve = 0;
    let scattered = false;
    let lastClock = performance.now();
    let lastBurst = -10;
    const point = new THREE.Vector3();

    const render = (now: number) => {
      const animate = !reduce.matches;
      frame = requestAnimationFrame(render);
      if (width < 2 || height < 2) return;
      const dt = animate ? Math.min(0.05, Math.max(0, (now - last) / 1000)) : 0;
      last = Math.max(last, now);
      const t = animate ? Math.max(0, (now - born) / 1000) : 4;
      const s = signals.current;
      const results = modeRef.current === 'results';
      const spots = layout();

      if (s.pulse !== seen.pulse) { seen.pulse = s.pulse; state.energy = Math.min(1, state.energy + 0.16); if (animate) emit(10, 1.4); }
      if (s.burst !== seen.burst) { seen.burst = s.burst; lastBurst = t; state.energy = 1; state.flash = 1; state.lift = 1; state.ringScale = ORB_RADIUS; state.ringAlpha = dissolve > 0.3 ? 0 : 1; if (animate && dissolve < 0.3) emit(spots.mobile ? 450 : 900, 7); }
      if (s.deny !== seen.deny) { seen.deny = s.deny; state.shake = 1; }

      const lookTarget = pointer.active && !spots.mobile ? { x: (pointer.x / width - 0.5) * 0.12, y: (pointer.y / height - 0.5) * 0.08 } : { x: 0, y: 0 };
      look.x += (lookTarget.x - look.x) * Math.min(1, dt * 2.5);
      look.y += (lookTarget.y - look.y) * Math.min(1, dt * 2.5);
      const yaw = Math.sin(t * 0.17) * 0.05 + look.x;
      const pitch = 0.32 + Math.sin(t * 0.13) * 0.025 + look.y;
      camera.position.set(Math.sin(yaw) * distance * Math.cos(pitch), Math.sin(pitch) * distance, Math.cos(yaw) * distance * Math.cos(pitch));
      camera.lookAt(0, 0, 0);
      camera.updateMatrixWorld();

      const lift = state.lift * state.lift * (3 - 2 * state.lift);
      const tx = Math.sin(t * 0.7) * 0.03 + Math.sin(t * 55) * state.shake * 0.06;
      const ty = Math.cos(t * 1.1) * 0.04 + 0.02 + lift * 0.75;
      const tz = 0;
      if (animate) {
        state.vx += ((tx - state.x) * 8 - state.vx * 5) * dt;
        state.vy += ((ty - state.y) * 8 - state.vy * 5) * dt;
        state.vz += ((tz - state.z) * 8 - state.vz * 5) * dt;
        state.x += state.vx * dt;
        state.y += state.vy * dt;
        state.z += state.vz * dt;
        state.energy += (0.2 - state.energy) * dt * 0.8;
        state.flash = Math.max(0, state.flash - dt * 1.5);
        state.shake = Math.max(0, state.shake - dt * 2.2);
        state.lift = Math.max(0, state.lift - dt * 0.55);
        state.ringScale += dt * 9;
        state.ringAlpha = Math.max(0, state.ringAlpha - dt * 1.2);
      } else {
        state.x = tx; state.y = ty; state.z = tz; state.flash = 0; state.lift = 0; state.ringAlpha = 0;
      }

      pose(-lift * 0.35, Math.sin(t * 1.3));
      if (!results) scattered = false;
      const scatter = handReady && results && (scattered || t - lastBurst > 2.1);
      if (scatter) scattered = true;
      if (scatter && dissolve === 0) sampleCosmos();
      const clockDt = Math.min(0.25, Math.max(0, (now - lastClock) / 1000));
      lastClock = now;
      dissolve = animate ? THREE.MathUtils.clamp(dissolve + (scatter ? clockDt * 0.36 : -clockDt * 0.85), 0, 1) : scatter ? 1 : 0;
      const body = 1 - THREE.MathUtils.smoothstep(dissolve, 0.02, 0.3);
      const core = 1 - THREE.MathUtils.smoothstep(dissolve, 0.05, 0.4);
      if (handMaterial) handMaterial.opacity = body;
      if (handMesh) handMesh.visible = body > 0.01;
      orb.visible = core > 0.01;
      const pulseScale = 1 + Math.sin(t * 2.2) * 0.025 * (0.4 + state.energy) + state.flash * 0.18;
      orb.position.set(state.x, state.y, state.z);
      orb.scale.setScalar(pulseScale * Math.max(0.001, core));
      orbUniforms.uTime.value = t;
      orbUniforms.uEnergy.value = state.energy;
      orbUniforms.uFlash.value = state.flash;
      light.position.copy(orb.position);
      light.intensity = (1.9 + state.energy * 1.2 + state.flash * 8) * (0.96 + Math.sin(t * 13) * 0.02) * core;
      halo.position.copy(orb.position);
      halo.scale.setScalar(ORB_RADIUS * (3.4 + state.energy * 1.2 + state.flash * 8));
      halo.material.opacity = (0.1 + state.energy * 0.12 + state.flash * 0.6) * core;

      rays.position.copy(orb.position);
      rays.quaternion.copy(camera.quaternion);
      rayList.forEach(({ mesh, base, length, speed }, i) => {
        mesh.rotation.z = base + Math.sin(t * 0.2 * speed + i) * 0.12;
        const reach = length * (0.8 + state.energy * 0.5 + state.flash * 1.6) * (0.9 + Math.sin(t * speed + i * 2) * 0.1);
        mesh.scale.set(0.16 + (i % 3) * 0.06, reach, 1);
        (mesh.material as THREE.MeshBasicMaterial).opacity = (0.045 + state.energy * 0.12 + state.flash * 0.4) * core;
      });

      ring.position.copy(orb.position);
      ring.quaternion.copy(camera.quaternion);
      ring.scale.setScalar(Math.max(0.001, state.ringScale));
      (ring.material as THREE.MeshBasicMaterial).opacity = state.ringAlpha * 0.9;

      if (animate) {
        spawnDebt += dt * (14 + state.energy * 80) * core;
        const whole = Math.floor(spawnDebt);
        if (whole > 0) { emit(whole, 1.2); spawnDebt -= whole; }
        const drag = 1 - dt * 1.1;
        for (let i = 0; i < SPARKS; i++) {
          if (sparkLife[i] >= sparkMax[i]) { sparkAlpha[i] = 0; continue; }
          sparkLife[i] += dt;
          sparkVelocity[i * 3] *= drag;
          sparkVelocity[i * 3 + 1] = sparkVelocity[i * 3 + 1] * drag + dt * 0.25;
          sparkVelocity[i * 3 + 2] *= drag;
          sparkPositions[i * 3] += sparkVelocity[i * 3] * dt;
          sparkPositions[i * 3 + 1] += sparkVelocity[i * 3 + 1] * dt;
          sparkPositions[i * 3 + 2] += sparkVelocity[i * 3 + 2] * dt;
          sparkAlpha[i] = Math.pow(1 - sparkLife[i] / sparkMax[i], 1.5);
        }
        for (let i = 0; i < DUST; i++) {
          dustPositions[i * 3] += Math.sin(t * 0.3 + dustSeed[i]) * dt * 0.05;
          dustPositions[i * 3 + 1] += dt * 0.08;
          if (dustPositions[i * 3 + 1] > 4.5) dustPositions[i * 3 + 1] = -4.5;
          dustAlpha[i] = 0.12 + 0.1 * Math.sin(t * 1.7 + dustSeed[i]);
        }
        sparkGeometry.attributes.position.needsUpdate = true;
        sparkGeometry.attributes.alpha.needsUpdate = true;
        sparkGeometry.attributes.size.needsUpdate = true;
        dustGeometry.attributes.position.needsUpdate = true;
        dustGeometry.attributes.alpha.needsUpdate = true;
      }

      cosmos.visible = cosmosReady && dissolve > 0;
      if (cosmos.visible) {
        const turn = -t * 0.035;
        const cos = Math.cos(turn), sin = Math.sin(turn);
        const aspect = width / height;
        for (let i = 0; i < COSMOS; i++) {
          const raw = THREE.MathUtils.clamp((dissolve - cosmosDelay[i]) / 0.55, 0, 1);
          const e = raw * raw * (3 - 2 * raw);
          const sx = cosmosSky[i * 3] * aspect, sy = cosmosSky[i * 3 + 1];
          point.set((sx * cos - sy * sin) / aspect, sx * sin + sy * cos, 0.5).unproject(camera).sub(camera.position).normalize().multiplyScalar(distance * cosmosSky[i * 3 + 2]).add(camera.position);
          point.y += Math.sin(t * 0.5 + cosmosSeed[i]) * 0.03 * e;
          const hx = cosmosHome[i * 3], hy = cosmosHome[i * 3 + 1], hz = cosmosHome[i * 3 + 2];
          const arc = Math.sin(Math.PI * e) * cosmosArc[i];
          cosmosPositions[i * 3] = hx + (point.x - hx) * e;
          cosmosPositions[i * 3 + 1] = hy + (point.y - hy) * e + arc;
          cosmosPositions[i * 3 + 2] = hz + (point.z - hz) * e;
          const twinkle = 0.5 + 0.5 * Math.sin(t * (1.2 + (cosmosSeed[i] % 1) * 2) + cosmosSeed[i]);
          cosmosAlpha[i] = (1 - body * (1 - e)) * (e < 1 ? 0.9 : 0.3 + 0.55 * twinkle);
        }
        cosmosGeometry.attributes.position.needsUpdate = true;
        cosmosGeometry.attributes.alpha.needsUpdate = true;
      }
      ditherUniforms.uFocusFloor.value = 0.3 + 0.7 * dissolve;

      project.copy(orb.position).project(camera);
      const ratio = renderer.getPixelRatio();
      ditherUniforms.uOrb.value.set(((project.x + 1) / 2) * width * ratio, ((1 - project.y) / 2) * height * ratio);
      ditherUniforms.uReveal.value = animate ? THREE.MathUtils.smootherstep(t, 0.2, 2.6) * Math.hypot(width, height) * ratio * 1.3 : 1e6;
      ditherUniforms.uClearAmount.value += ((results ? 0 : 1) - ditherUniforms.uClearAmount.value) * (animate ? Math.min(1, dt * 3) : 1);
      ditherUniforms.uTime.value = t;
      const realDt = Math.min(0.25, Math.max(0, (now - lastReal) / 1000));
      lastReal = now;
      darkLevel = animate ? THREE.MathUtils.clamp(darkLevel + (darkRef.current ? 1 : -1) * realDt * 1.8, 0, 1) : darkRef.current ? 1 : 0;
      ditherUniforms.uDark.value = darkLevel * darkLevel * (3 - 2 * darkLevel);
      seeLevel = animate ? THREE.MathUtils.clamp(seeLevel + (seeRef.current ? 1 : -1) * realDt * 1.8, 0, 1) : seeRef.current ? 1 : 0;
      ditherUniforms.uSee.value = seeLevel * seeLevel * (3 - 2 * seeLevel);
      ditherUniforms.uExposure.value = 1.7 + state.flash * 0.8;

      renderer.setRenderTarget(renderTarget);
      renderer.render(scene, camera);
      renderer.setRenderTarget(null);
      renderer.render(postScene, postCamera);
    };

    const move = (event: PointerEvent) => {
      const rect = canvas.getBoundingClientRect();
      pointer.x = event.clientX - rect.left;
      pointer.y = event.clientY - rect.top;
      pointer.active = event.pointerType === 'mouse';
    };
    const leave = () => { pointer.active = false; };

    resize();
    frame = requestAnimationFrame(render);
    window.addEventListener('resize', resize);
    window.addEventListener('pointermove', move);
    document.documentElement.addEventListener('pointerleave', leave);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener('resize', resize);
      window.removeEventListener('pointermove', move);
      document.documentElement.removeEventListener('pointerleave', leave);
      scene.traverse(object => {
        const mesh = object as THREE.Mesh;
        mesh.geometry?.dispose();
        const material = mesh.material as THREE.Material | THREE.Material[] | undefined;
        if (Array.isArray(material)) material.forEach(item => item.dispose()); else material?.dispose();
      });
      haloTexture.dispose();
      rayMap.dispose();
      renderTarget.dispose();
      postGeometry.dispose();
      (post.material as THREE.Material).dispose();
      renderer.dispose();
    };
  }, []);

  return <canvas ref={ref} className="orb-scene" aria-hidden="true" />;
}
