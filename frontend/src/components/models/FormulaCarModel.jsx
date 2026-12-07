import { useEffect, useMemo, useRef } from 'react';
import { RoundedBox } from '@react-three/drei';
import { useFrame } from '@react-three/fiber';
import * as THREE from 'three';
import { usePrefersReducedMotion } from '../../hooks/usePrefersReducedMotion';
import {
  buildCenteredExtrusion,
  buildTubeFromPoints,
  MATERIAL_PRESETS,
} from './geometryHelpers';

const WHEEL_COORDS = [
  [1.42, -0.08, 0.9],
  [1.42, -0.08, -0.9],
  [-1.22, -0.04, 0.94],
  [-1.22, -0.04, -0.94],
];

export default function FormulaCarModel({ speed = 0.2, scale = 1.15 }) {
  const wheelRefs = useRef([]);
  const reducedMotion = usePrefersReducedMotion();

  const {
    chassisGeo,
    airboxGeo,
    noseGeo,
    haloGeo,
    tireGeo,
    wishboneGeo,
  } = useMemo(() => {
    // Sleek sculpted red monocoque side profile
    const bodyShape = new THREE.Shape();
    bodyShape.moveTo(-1.55, -0.14);
    bodyShape.lineTo(1.15, -0.14);
    bodyShape.quadraticCurveTo(1.45, -0.06, 1.35, 0.18);
    bodyShape.lineTo(0.45, 0.24);
    bodyShape.quadraticCurveTo(0.05, 0.22, -0.25, 0.26);
    bodyShape.lineTo(-1.35, 0.24);
    bodyShape.quadraticCurveTo(-1.6, 0.15, -1.55, -0.14);

    const chassis = buildCenteredExtrusion(bodyShape, {
      depth: 0.56,
      bevelEnabled: true,
      bevelThickness: 0.06,
      bevelSize: 0.05,
      bevelSegments: 4,
    });

    // White sculpted engine cover & airbox scoop
    const coverShape = new THREE.Shape();
    coverShape.moveTo(-1.35, 0.16);
    coverShape.lineTo(0.05, 0.18);
    coverShape.quadraticCurveTo(-0.08, 0.54, -0.35, 0.56);
    coverShape.quadraticCurveTo(-0.95, 0.5, -1.35, 0.28);
    coverShape.closePath();

    const airbox = buildCenteredExtrusion(coverShape, {
      depth: 0.24,
      bevelEnabled: true,
      bevelThickness: 0.04,
      bevelSize: 0.035,
      bevelSegments: 4,
    });

    // Smooth tapered white F1 nose cone
    const nosePoints = [
      new THREE.Vector2(0.01, 0.65),
      new THREE.Vector2(0.11, 0.52),
      new THREE.Vector2(0.19, 0.05),
      new THREE.Vector2(0.25, -0.58),
    ];
    const nose = new THREE.LatheGeometry(nosePoints, 28);

    // Curved cockpit Halo hoop
    const halo = buildTubeFromPoints(
      [
        [0.05, 0.28, -0.24],
        [0.42, 0.36, -0.16],
        [0.58, 0.31, 0],
        [0.42, 0.36, 0.16],
        [0.05, 0.28, 0.24],
      ],
      0.032,
      28,
      10
    );

    // Rounded-shoulder F1 slick tire via LatheGeometry
    const tirePoints = [
      new THREE.Vector2(0.22, -0.16),
      new THREE.Vector2(0.35, -0.16),
      new THREE.Vector2(0.38, -0.11),
      new THREE.Vector2(0.38, 0.11),
      new THREE.Vector2(0.35, 0.16),
      new THREE.Vector2(0.22, 0.16),
    ];
    const tire = new THREE.LatheGeometry(tirePoints, 32);

    // Double wishbone V-arm
    const wishbone = buildTubeFromPoints(
      [
        [0.14, 0.04, 0],
        [0, 0, 0.64],
        [-0.14, 0.04, 0],
      ],
      0.02,
      16,
      8
    );

    return {
      chassisGeo: chassis,
      airboxGeo: airbox,
      noseGeo: nose,
      haloGeo: halo,
      tireGeo: tire,
      wishboneGeo: wishbone,
    };
  }, []);

  useEffect(() => {
    return () => {
      chassisGeo.dispose();
      airboxGeo.dispose();
      noseGeo.dispose();
      haloGeo.dispose();
      tireGeo.dispose();
      wishboneGeo.dispose();
    };
  }, [chassisGeo, airboxGeo, noseGeo, haloGeo, tireGeo, wishboneGeo]);

  const wakeParticles = useMemo(
    () => [
      [-2.2, 0.3, 0.45, '#0284c7'],
      [-2.45, 0.46, -0.35, '#38bdf8'],
      [-2.0, 0.14, -0.56, '#dc2626'],
      [2.25, 0.22, 0.5, '#f59e0b'],
      [2.48, 0.38, -0.3, '#dc2626'],
      [-2.68, 0.24, 0.16, '#1d4ed8'],
    ],
    []
  );

  useFrame((_, delta) => {
    if (reducedMotion) return;
    const d = Math.min(delta, 0.05) * (4.0 + speed * 2.5);
    wheelRefs.current.forEach((wheel) => {
      if (wheel) wheel.rotation.z -= d;
    });
  });

  return (
    <group rotation={[0.16, -0.42, 0]} scale={scale}>
      {/* Carbon Fiber Floor Plank & Diffuser */}
      <RoundedBox args={[3.55, 0.05, 1.28]} radius={0.02} smoothness={2} position={[0.05, -0.19, 0]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </RoundedBox>

      {/* Red Sculpted Monocoque Tub */}
      <mesh geometry={chassisGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
      </mesh>

      {/* White Sculpted Engine Cover + Airbox */}
      <mesh geometry={airboxGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} />
      </mesh>

      {/* Red Shark Fin */}
      <mesh position={[-1.08, 0.44, 0]}>
        <boxGeometry args={[0.64, 0.32, 0.04]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
      </mesh>

      {/* White Tapered Nose Cone */}
      <mesh geometry={noseGeo} position={[1.65, 0.02, 0]} rotation={[0, 0, -Math.PI / 2]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} />
      </mesh>

      {/* Sculpted Undercut Sidepods + Royal Blue Livery Stripe */}
      {[0.46, -0.46].map((z) => (
        <group key={z} position={[-0.18, 0.04, z]}>
          <RoundedBox args={[1.55, 0.26, 0.34]} radius={0.07} smoothness={4}>
            <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
          </RoundedBox>
          <RoundedBox
            args={[1.18, 0.08, 0.03]}
            radius={0.015}
            smoothness={2}
            position={[0.06, 0.04, z > 0 ? 0.175 : -0.175]}
          >
            <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
          </RoundedBox>
        </group>
      ))}

      {/* Cockpit Halo + Driver Helmet */}
      <mesh geometry={haloGeo}>
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>
      <mesh position={[0.25, 0.32, 0]}>
        <sphereGeometry args={[0.155, 24, 24]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.darkGraphite} clearcoat={0.9} />
      </mesh>

      {/* Multi-Element Front Wing Assembly */}
      <RoundedBox args={[0.42, 0.055, 1.72]} radius={0.02} smoothness={2} position={[2.12, -0.11, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} />
      </RoundedBox>
      <RoundedBox args={[0.24, 0.04, 1.64]} radius={0.015} smoothness={2} position={[1.98, -0.03, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
      </RoundedBox>
      {[0.86, -0.86].map((z) => (
        <RoundedBox
          key={z}
          args={[0.5, 0.26, 0.04]}
          radius={0.015}
          smoothness={2}
          position={[2.08, 0.01, z]}
        >
          <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
        </RoundedBox>
      ))}

      {/* Dual-Plane Rear Wing + Black Endplates */}
      <RoundedBox args={[0.38, 0.06, 1.3]} radius={0.02} smoothness={2} position={[-1.58, 0.56, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
      </RoundedBox>
      <RoundedBox
        args={[0.22, 0.045, 1.24]}
        radius={0.015}
        smoothness={2}
        position={[-1.66, 0.68, 0]}
        rotation={[0, 0, -0.22]}
      >
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </RoundedBox>
      {[0.65, -0.65].map((z) => (
        <RoundedBox
          key={z}
          args={[0.44, 0.54, 0.04]}
          radius={0.015}
          smoothness={2}
          position={[-1.56, 0.34, z]}
        >
          <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
        </RoundedBox>
      ))}

      {/* Four Contoured Slick Tires + Wishbone Suspension */}
      {WHEEL_COORDS.map(([x, y, z], idx) => (
        <group key={idx}>
          <mesh
            geometry={wishboneGeo}
            position={[x, y + 0.04, z > 0 ? 0.24 : -0.24]}
            rotation={[0, z > 0 ? 0 : Math.PI, 0]}
          >
            <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
          </mesh>
          <group
            ref={(el) => {
              wheelRefs.current[idx] = el;
            }}
            position={[x, y, z]}
          >
            <mesh geometry={tireGeo} rotation={[Math.PI / 2, 0, 0]}>
              <meshStandardMaterial {...MATERIAL_PRESETS.matteRubber} />
            </mesh>
            <mesh rotation={[Math.PI / 2, 0, 0]}>
              <cylinderGeometry args={[0.22, 0.22, 0.28, 24]} />
              <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
            </mesh>
            {/* 5-Spoke Star Hub */}
            {[0, 1, 2].map((spoke) => (
              <mesh
                key={spoke}
                position={[0, 0, z > 0 ? 0.145 : -0.145]}
                rotation={[0, 0, (spoke * Math.PI) / 3]}
              >
                <boxGeometry args={[0.38, 0.04, 0.02]} />
                <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
              </mesh>
            ))}
          </group>
        </group>
      ))}

      {/* Wake Particles */}
      {wakeParticles.map(([x, y, z, color], idx) => (
        <mesh key={idx} position={[x, y, z]}>
          <boxGeometry args={[0.075, 0.075, 0.075]} />
          <meshStandardMaterial color={color} emissive={color} emissiveIntensity={0.32} />
        </mesh>
      ))}
    </group>
  );
}
