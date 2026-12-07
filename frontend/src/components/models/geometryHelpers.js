import * as THREE from 'three';

/**
 * Shared PBR material configurations for consistent engineering surface realism.
 */
export const MATERIAL_PRESETS = {
  glossWhite: {
    color: '#f4f6f9',
    metalness: 0.12,
    roughness: 0.22,
    clearcoat: 0.75,
    clearcoatRoughness: 0.14,
  },
  glossBlue: {
    color: '#155eef',
    metalness: 0.18,
    roughness: 0.2,
    clearcoat: 0.85,
    clearcoatRoughness: 0.12,
  },
  deepBlue: {
    color: '#1e3a8a',
    metalness: 0.28,
    roughness: 0.25,
    clearcoat: 0.65,
    clearcoatRoughness: 0.18,
  },
  crimsonPaint: {
    color: '#dc2626',
    metalness: 0.22,
    roughness: 0.18,
    clearcoat: 0.9,
    clearcoatRoughness: 0.1,
  },
  emeraldPaint: {
    color: '#059669',
    metalness: 0.25,
    roughness: 0.18,
    clearcoat: 0.9,
    clearcoatRoughness: 0.12,
  },
  tealPaint: {
    color: '#0d9488',
    metalness: 0.2,
    roughness: 0.22,
    clearcoat: 0.8,
    clearcoatRoughness: 0.14,
  },
  industrialOrange: {
    color: '#ea580c',
    metalness: 0.22,
    roughness: 0.26,
    clearcoat: 0.65,
    clearcoatRoughness: 0.2,
  },
  amberChassis: {
    color: '#d97706',
    metalness: 0.35,
    roughness: 0.32,
    clearcoat: 0.4,
    clearcoatRoughness: 0.25,
  },
  anodizedGold: {
    color: '#eab308',
    metalness: 0.85,
    roughness: 0.22,
    clearcoat: 0.5,
    clearcoatRoughness: 0.15,
  },
  purpleCore: {
    color: '#7e22ce',
    metalness: 0.32,
    roughness: 0.22,
    clearcoat: 0.8,
    clearcoatRoughness: 0.14,
  },
  brushedSteel: {
    color: '#cbd5e1',
    metalness: 0.82,
    roughness: 0.26,
  },
  darkGraphite: {
    color: '#1e293b',
    metalness: 0.55,
    roughness: 0.38,
  },
  matteRubber: {
    color: '#111827',
    metalness: 0.04,
    roughness: 0.78,
  },
  tintedCanopy: {
    color: '#0284c7',
    metalness: 0.15,
    roughness: 0.08,
    clearcoat: 1.0,
    clearcoatRoughness: 0.05,
  },
};

/**
 * Centers an extruded shape along Z so symmetrical parts align on z = 0.
 */
export function buildCenteredExtrusion(shape, options) {
  const geo = new THREE.ExtrudeGeometry(shape, options);
  geo.translate(0, 0, -(options.depth || 0) / 2);
  geo.computeVertexNormals();
  return geo;
}

/**
 * Builds a TubeGeometry from an array of [x, y, z] control points.
 */
export function buildTubeFromPoints(points, radius = 0.03, tubularSegments = 24, radialSegments = 10) {
  const vectors = points.map(([x, y, z]) => new THREE.Vector3(x, y, z));
  const curve = new THREE.CatmullRomCurve3(vectors);
  return new THREE.TubeGeometry(curve, tubularSegments, radius, radialSegments, false);
}
