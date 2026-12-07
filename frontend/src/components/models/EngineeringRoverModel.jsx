import { useEffect, useMemo, useRef } from 'react';
import { RoundedBox } from '@react-three/drei';
import { useFrame } from '@react-three/fiber';
import * as THREE from 'three';
import { usePrefersReducedMotion } from '../../hooks/usePrefersReducedMotion';
import { buildTubeFromPoints, MATERIAL_PRESETS } from './geometryHelpers';

const WHEEL_COORDS = [
  [0.84, -0.52, 0.68],
  [0.02, -0.52, 0.72],
  [-0.82, -0.52, 0.68],
  [0.84, -0.52, -0.68],
  [0.02, -0.52, -0.72],
  [-0.82, -0.52, -0.68],
];

export default function EngineeringRoverModel({ speed = 0.24, scale = 1.18 }) {
  const rootRef = useRef(null);
  const dishRef = useRef(null);
  const mastRef = useRef(null);
  const wheelRefs = useRef([]);
  const reducedMotion = usePrefersReducedMotion();

  const { dishGeo, tireGeo, rockerLeftGeo, rockerRightGeo } = useMemo(() => {
    // High-Gain Parabolic Dish
    const dishPoints = [
      new THREE.Vector2(0.01, 0),
      new THREE.Vector2(0.18, 0.04),
      new THREE.Vector2(0.32, 0.14),
      new THREE.Vector2(0.38, 0.24),
    ];
    const dish = new THREE.LatheGeometry(dishPoints, 32);

    // Cleated Rover Tire
    const tirePoints = [
      new THREE.Vector2(0.15, -0.09),
      new THREE.Vector2(0.23, -0.09),
      new THREE.Vector2(0.24, 0),
      new THREE.Vector2(0.23, 0.09),
      new THREE.Vector2(0.15, 0.09),
    ];
    const tire = new THREE.LatheGeometry(tirePoints, 28);

    // Rocker-Bogie Tubular Struts
    const rockerLeft = buildTubeFromPoints(
      [
        [0.84, -0.52, 0.64],
        [0.42, -0.1, 0.52],
        [0.02, -0.52, 0.68],
        [-0.38, -0.1, 0.52],
        [-0.82, -0.52, 0.64],
      ],
      0.03,
      36,
      10
    );

    const rockerRight = buildTubeFromPoints(
      [
        [0.84, -0.52, -0.64],
        [0.42, -0.1, -0.52],
        [0.02, -0.52, -0.68],
        [-0.38, -0.1, -0.52],
        [-0.82, -0.52, -0.64],
      ],
      0.03,
      36,
      10
    );

    return {
      dishGeo: dish,
      tireGeo: tire,
      rockerLeftGeo: rockerLeft,
      rockerRightGeo: rockerRight,
    };
  }, []);

  useEffect(() => {
    return () => {
      dishGeo.dispose();
      tireGeo.dispose();
      rockerLeftGeo.dispose();
      rockerRightGeo.dispose();
    };
  }, [dishGeo, tireGeo, rockerLeftGeo, rockerRightGeo]);

  useFrame((state, delta) => {
    if (reducedMotion) return;
    const t = state.clock.elapsedTime;
    const d = Math.min(delta, 0.05);
    if (rootRef.current) {
      rootRef.current.rotation.y = -0.52 + Math.sin(t * (0.21 + speed)) * 0.32;
      rootRef.current.position.y = Math.sin(t * 1.4) * 0.03;
    }
    if (dishRef.current) {
      dishRef.current.rotation.y = Math.sin(t * 0.85) * 0.5;
    }
    if (mastRef.current) {
      mastRef.current.rotation.y = Math.cos(t * 1.15) * 0.4;
    }
    wheelRefs.current.forEach((w) => {
      if (w) w.rotation.z -= d * 1.9;
    });
  });

  return (
    <group ref={rootRef} rotation={[0.18, -0.52, 0]} scale={scale}>
      {/* Cream Avionics Upper Hull */}
      <RoundedBox args={[1.48, 0.4, 0.92]} radius={0.05} smoothness={4} position={[0, 0.08, 0]}>
        <meshPhysicalMaterial color="#fef3c7" metalness={0.14} roughness={0.28} clearcoat={0.5} />
      </RoundedBox>

      {/* Gold Kapton Thermal Lower Deck */}
      <RoundedBox args={[1.38, 0.16, 0.86]} radius={0.03} smoothness={3} position={[0, -0.18, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.anodizedGold} />
      </RoundedBox>

      {/* Red Side Instrument Plates */}
      <RoundedBox args={[0.96, 0.22, 0.04]} radius={0.015} smoothness={2} position={[0, 0.08, 0.46]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
      </RoundedBox>
      <RoundedBox args={[0.96, 0.22, 0.04]} radius={0.015} smoothness={2} position={[0, 0.08, -0.46]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.crimsonPaint} />
      </RoundedBox>

      {/* Deployable Solar Deck Wings */}
      {[0.84, -0.84].map((z) => (
        <RoundedBox
          key={z}
          args={[1.18, 0.045, 0.68]}
          radius={0.015}
          smoothness={2}
          position={[-0.08, 0.27, z]}
          rotation={[z > 0 ? 0.12 : -0.12, 0, 0]}
        >
          <meshPhysicalMaterial {...MATERIAL_PRESETS.deepBlue} />
        </RoundedBox>
      ))}

      {/* Stereo Optical Camera Mast */}
      <mesh position={[0.54, 0.58, 0.16]}>
        <cylinderGeometry args={[0.046, 0.056, 0.68, 16]} />
        <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
      </mesh>
      <group ref={mastRef} position={[0.56, 0.96, 0.16]}>
        <RoundedBox args={[0.3, 0.18, 0.36]} radius={0.03} smoothness={3}>
          <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} />
        </RoundedBox>
        {[-0.08, 0.08].map((z) => (
          <mesh key={z} position={[0.16, 0, z]} rotation={[0, 0, Math.PI / 2]}>
            <cylinderGeometry args={[0.045, 0.045, 0.04, 16]} />
            <meshStandardMaterial color="#0284c7" emissive="#38bdf8" emissiveIntensity={0.5} />
          </mesh>
        ))}
      </group>

      {/* Scanning Parabolic Dish Antenna */}
      <group ref={dishRef} position={[-0.44, 0.56, -0.14]} rotation={[0.45, 0, 0.36]}>
        <mesh geometry={dishGeo}>
          <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} side={THREE.DoubleSide} />
        </mesh>
        <mesh position={[0, 0.22, 0]}>
          <cylinderGeometry args={[0.015, 0.015, 0.24, 10]} />
          <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
        </mesh>
        <mesh position={[0, -0.16, 0]}>
          <cylinderGeometry args={[0.032, 0.032, 0.32, 12]} />
          <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
        </mesh>
      </group>

      {/* Tubular Rocker-Bogie Suspension */}
      <mesh geometry={rockerLeftGeo}>
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>
      <mesh geometry={rockerRightGeo}>
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>

      {/* Six Open-Spoke Rover Wheels */}
      {WHEEL_COORDS.map(([x, y, z], idx) => (
        <group
          key={idx}
          ref={(el) => {
            wheelRefs.current[idx] = el;
          }}
          position={[x, y, z]}
        >
          <mesh geometry={tireGeo} rotation={[Math.PI / 2, 0, 0]}>
            <meshStandardMaterial {...MATERIAL_PRESETS.matteRubber} />
          </mesh>
          {[0, 1, 2].map((s) => (
            <mesh key={s} rotation={[0, 0, (s * Math.PI) / 3]}>
              <boxGeometry args={[0.32, 0.025, 0.04]} />
              <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
            </mesh>
          ))}
          <mesh rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.075, 0.075, 0.18, 16]} />
            <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
          </mesh>
        </group>
      ))}
    </group>
  );
}
