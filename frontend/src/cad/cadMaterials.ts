import * as THREE from 'three';

let cachedBrushedBump: THREE.CanvasTexture | null = null;
let cachedCarbonBump: THREE.CanvasTexture | null = null;

/**
 * Procedural brushed aluminum / titanium bump texture for realistic metallic sheen.
 */
export function getBrushedMetalTexture(): THREE.CanvasTexture {
  if (cachedBrushedBump) return cachedBrushedBump;
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 256;
  const ctx = canvas.getContext('2d')!;
  ctx.fillStyle = '#808080';
  ctx.fillRect(0, 0, 256, 256);

  for (let y = 0; y < 256; y++) {
    const v = 110 + Math.floor(Math.random() * 40);
    ctx.fillStyle = `rgb(${v},${v},${v})`;
    ctx.fillRect(0, y, 256, 1);
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(3, 3);
  cachedBrushedBump = tex;
  return tex;
}

/**
 * Procedural carbon-fiber twill weave bump texture.
 */
export function getCarbonWeaveTexture(): THREE.CanvasTexture {
  if (cachedCarbonBump) return cachedCarbonBump;
  const canvas = document.createElement('canvas');
  canvas.width = 64;
  canvas.height = 64;
  const ctx = canvas.getContext('2d')!;
  ctx.fillStyle = '#222';
  ctx.fillRect(0, 0, 64, 64);

  for (let y = 0; y < 64; y += 8) {
    for (let x = 0; x < 64; x += 8) {
      const shift = ((x + y) / 8) % 2 === 0;
      ctx.fillStyle = shift ? '#b5b5b5' : '#505050';
      ctx.fillRect(x, y, 6, 4);
      ctx.fillStyle = shift ? '#444444' : '#999999';
      ctx.fillRect(x + 2, y + 4, 6, 4);
    }
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(8, 8);
  cachedCarbonBump = tex;
  return tex;
}
