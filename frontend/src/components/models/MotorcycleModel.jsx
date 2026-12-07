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

export default function MotorcycleModel({ speed = 0.22, scale = 1.18 }) {
  const rootRef = useRef(null);
  const frontWheelRef = useRef(null);
  const rearWheelRef = useRef(null);
  const reducedMotion = usePrefersReducedMotion();

  const { fairingGeo, tailGeo, exhaustGeo, tireGeo } = useMemo(() => {
    // Sculpted Emerald Sportbike Fairing & Tank Profile
    const fairingShape = new THREE.Shape();
    fairingShape.moveTo(-0.35, 0.15);
    fairingShape.quadraticCurveTo(0.05, 0.56, 0.45, 0.52);
    fairingShape.quadraticCurveTo(0.88, 0.48, 1.08, 0.22);
    fairingShape.quadraticCurveTo(0.75, 0.05, 0.22, -0.06);
    fairingShape.closePath();

    const fairing = buildCenteredExtrusion(fairingShape, {
      depth: 0.38,
      bevelEnabled: true,
      bevelThickness: 0.06,
      bevelSize: 0.05,
      bevelSegments: 5,
    });

    // Swept Tail Cowl
    const tailShape = new THREE.Shape();
    tailShape.moveTo(-1.32, 0.58);
    tailShape.lineTo(-0.4, 0.34);
    tailShape.lineTo(-0.46, 0.22);
    tailShape.lineTo(-1.18, 0.42);
    tailShape.closePath();

    const tail = buildCenteredExtrusion(tailShape, {
      depth: 0.28,
      bevelEnabled: true,
      bevelThickness: 0.04,
      bevelSize: 0.035,
      bevelSegments: 4,
    });

    // Swept Exhaust Pipe
    const exhaust = buildTubeFromPoints(
      [
        [0.32, -0.18, 0.14],
        [-0.1, -0.34, 0.18],
        [-0.78, -0.22, 0.22],
        [-1.12, 0.02, 0.24],
      ],
      0.045,
      24,
      12
    );

    // Rounded sportbike tire via LatheGeometry
    const tirePoints = [
      new THREE.Vector2(0.33, -0.13),
      new THREE.Vector2(0.45, -0.13),
      new THREE.Vector2(0.51, -0.06),
      new THREE.Vector2(0.51, 0.06),
      new THREE.Vector2(0.45, 0.13),
      new THREE.Vector2(0.33, 0.13),
    ];
    const tire = new THREE.LatheGeometry(tirePoints, 36);

    return { fairingGeo: fairing, tailGeo: tail, exhaustGeo: exhaust, tireGeo: tire };
  }, []);

  useEffect(() => {
    return () => {
      fairingGeo.dispose();
      tailGeo.dispose();
      exhaustGeo.dispose();
      tireGeo.dispose();
    };
  }, [fairingGeo, tailGeo, exhaustGeo, tireGeo]);

  const trailVoxels = useMemo(
    () => [
      [-1.58, 0.48, 0.45, '#ec4899'],
      [-1.38, 0.36, -0.45, '#38bdf8'],
      [-1.78, 0.25, 0.18, '#f43f5e'],
      [1.48, 0.58, 0.42, '#38bdf8'],
      [1.7, 0.34, -0.35, '#a855f7'],
      [-1.22, 0.72, 0.55, '#fb7185'],
    ],
    []
  );

  useFrame((state, delta) => {
    if (reducedMotion) return;
    const d = Math.min(delta, 0.05);
    const t = state.clock.elapsedTime;
    if (rootRef.current) {
      rootRef.current.rotation.y = -0.48 + Math.sin(t * 0.55) * 0.28 + t * speed * 0.45;
      rootRef.current.rotation.z = -0.08 + Math.sin(t * 1.1) * 0.05;
      rootRef.current.position.y = Math.sin(t * 1.5) * 0.04;
    }
    if (frontWheelRef.current) frontWheelRef.current.rotation.z -= d * 3.8;
    if (rearWheelRef.current) rearWheelRef.current.rotation.z -= d * 3.8;
  });

  const renderWheel = (ref, position, scaleVal = 1) => (
    <group ref={ref} position={position} scale={scaleVal}>
      <mesh geometry={tireGeo} rotation={[Math.PI / 2, 0, 0]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.matteRubber} />
      </mesh>
      {/* Luminous White Rim Ring (Signature Look in rounds.png) */}
      <mesh>
        <torusGeometry args={[0.34, 0.048, 16, 40]} />
        <meshStandardMaterial color="#ffffff" emissive="#e2e8f0" emissiveIntensity={0.25} roughness={0.18} />
      </mesh>
      {/* 6-Spoke Alloy Wheel Hub */}
      {[0, 1, 2].map((s) => (
        <mesh key={s} rotation={[0, 0, (s * Math.PI) / 3]}>
          <boxGeometry args={[0.64, 0.042, 0.036]} />
          <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
        </mesh>
      ))}
      <mesh rotation={[Math.PI / 2, 0, 0]}>
        <cylinderGeometry args={[0.12, 0.12, 0.22, 22]} />
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>
    </group>
  );

  return (
    <group ref={rootRef} rotation={[0.14, -0.48, -0.08]} scale={scale}>
      {renderWheel(rearWheelRef, [-1.02, -0.44, 0], 1)}
      {renderWheel(frontWheelRef, [1.05, -0.44, 0], 0.94)}

      {/* Swingarm & Frame */}
      <RoundedBox args={[1.22, 0.14, 0.24]} radius={0.04} smoothness={3} position={[-0.48, -0.28, 0]} rotation={[0, 0, 0.24]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </RoundedBox>

      {/* Gold Inverted Front Forks */}
      {[-0.12, 0.12].map((z) => (
        <mesh key={z} position={[0.8, 0.1, z]} rotation={[0, 0, 0.38]}>
          <cylinderGeometry args={[0.046, 0.046, 1.18, 18]} />
          <meshPhysicalMaterial {...MATERIAL_PRESETS.anodizedGold} />
        </mesh>
      ))}

      {/* Sculpted Purple Engine Cowl & Gold Clutch Ring */}
      <mesh position={[0.08, -0.02, 0]}>
        <sphereGeometry args={[0.36, 28, 24]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.purpleCore} />
      </mesh>
      <mesh position={[0.08, -0.02, 0]} rotation={[0, Math.PI / 2, 0]}>
        <torusGeometry args={[0.29, 0.038, 16, 32]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.anodizedGold} />
      </mesh>

      {/* Sculpted Emerald Fairing & Tail */}
      <mesh geometry={fairingGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.emeraldPaint} />
      </mesh>
      <mesh geometry={tailGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.emeraldPaint} />
      </mesh>

      {/* Rider Seat */}
      <RoundedBox args={[0.58, 0.1, 0.32]} radius={0.04} smoothness={3} position={[-0.25, 0.38, 0]} rotation={[0, 0, 0.1]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.matteRubber} />
      </RoundedBox>

      {/* Tinted Windscreen */}
      <RoundedBox args={[0.36, 0.2, 0.28]} radius={0.04} smoothness={3} position={[0.84, 0.52, 0]} rotation={[0, 0, -0.68]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.tintedCanopy} />
      </RoundedBox>

      {/* Exhaust Pipe */}
      <mesh geometry={exhaustGeo}>
        <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
      </mesh>

      {/* Clip-on Handlebars */}
      <mesh position={[0.64, 0.62, 0]} rotation={[Math.PI / 2, 0, 0]}>
        <cylinderGeometry args={[0.028, 0.028, 0.78, 16]} />
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>

      {/* Voxel Trail */}
      {trailVoxels.map(([x, y, z, color], idx) => (
        <mesh key={idx} position={[x, y, z]}>
          <boxGeometry args={[0.075, 0.075, 0.075]} />
          <meshStandardMaterial color={color} emissive={color} emissiveIntensity={0.3} />
        </mesh>
      ))}
    </group>
  );
}
