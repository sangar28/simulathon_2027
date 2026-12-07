import { useEffect, useMemo, useRef } from 'react';
import { useFrame } from '@react-three/fiber';
import * as THREE from 'three';
import { usePrefersReducedMotion } from '../../hooks/usePrefersReducedMotion';
import { buildCenteredExtrusion, MATERIAL_PRESETS } from './geometryHelpers';

export default function AerospaceJetModel({ speed = 0.22, scale = 1.15 }) {
  const rootRef = useRef(null);
  const leftFanRef = useRef(null);
  const rightFanRef = useRef(null);
  const reducedMotion = usePrefersReducedMotion();

  const windowOffsets = useMemo(
    () => [-0.72, -0.56, -0.4, -0.24, -0.08, 0.08, 0.24, 0.4, 0.56, 0.72],
    []
  );

  const wakeDots = useMemo(
    () => [
      [-1.7, -0.34, 0.34, '#38bdf8'],
      [-1.4, -0.46, -0.38, '#38bdf8'],
      [-2.0, -0.24, -0.1, '#0ea5e9'],
      [-0.85, -0.5, 0.54, '#f59e0b'],
      [1.45, -0.36, 0.48, '#38bdf8'],
      [1.8, -0.28, -0.28, '#0ea5e9'],
    ],
    []
  );

  const { fuselageGeo, wingGeo, tailFinGeo, nacelleGeo } = useMemo(() => {
    // Lofted airliner fuselage along Y (rotated to X)
    const fusePoints = [
      new THREE.Vector2(0.01, 1.68),
      new THREE.Vector2(0.14, 1.54),
      new THREE.Vector2(0.28, 1.24),
      new THREE.Vector2(0.35, 0.85),
      new THREE.Vector2(0.35, -0.78),
      new THREE.Vector2(0.24, -1.28),
      new THREE.Vector2(0.08, -1.68),
      new THREE.Vector2(0.01, -1.75),
    ];
    const fuselage = new THREE.LatheGeometry(fusePoints, 36);

    // Swept airfoil main wing (extruded thin wing section)
    const wingShape = new THREE.Shape();
    wingShape.moveTo(0.42, 0.16);
    wingShape.lineTo(-0.35, 1.88);
    wingShape.lineTo(-0.62, 1.88);
    wingShape.lineTo(-0.22, 0.16);
    wingShape.closePath();

    const wing = buildCenteredExtrusion(wingShape, {
      depth: 0.045,
      bevelEnabled: true,
      bevelThickness: 0.015,
      bevelSize: 0.015,
      bevelSegments: 2,
    });

    // Swept Teal Vertical Tail Stabilizer
    const tailShape = new THREE.Shape();
    tailShape.moveTo(-0.85, 0.18);
    tailShape.lineTo(-1.45, 0.18);
    tailShape.lineTo(-1.72, 1.04);
    tailShape.lineTo(-1.38, 1.04);
    tailShape.closePath();

    const tailFin = buildCenteredExtrusion(tailShape, {
      depth: 0.045,
      bevelEnabled: true,
      bevelThickness: 0.015,
      bevelSize: 0.015,
      bevelSegments: 2,
    });

    // Turbofan Nacelle Cowl
    const nacPoints = [
      new THREE.Vector2(0.13, 0.34),
      new THREE.Vector2(0.17, 0.32),
      new THREE.Vector2(0.18, 0.05),
      new THREE.Vector2(0.14, -0.32),
      new THREE.Vector2(0.11, -0.32),
    ];
    const nacelle = new THREE.LatheGeometry(nacPoints, 28);

    return { fuselageGeo: fuselage, wingGeo: wing, tailFinGeo: tailFin, nacelleGeo: nacelle };
  }, []);

  useEffect(() => {
    return () => {
      fuselageGeo.dispose();
      wingGeo.dispose();
      tailFinGeo.dispose();
      nacelleGeo.dispose();
    };
  }, [fuselageGeo, wingGeo, tailFinGeo, nacelleGeo]);

  useFrame((state, delta) => {
    if (reducedMotion) return;
    const d = Math.min(delta, 0.05);
    const t = state.clock.elapsedTime;
    if (rootRef.current) {
      rootRef.current.rotation.y = -0.62 + Math.sin(t * (0.2 + speed)) * 0.25;
      rootRef.current.rotation.x = 0.14 + Math.sin(t * 0.9) * 0.05;
      rootRef.current.rotation.z = -0.06 + Math.cos(t * 0.95) * 0.08;
      rootRef.current.position.y = Math.sin(t * 1.3) * 0.05;
    }
    if (leftFanRef.current) leftFanRef.current.rotation.x += d * 6.5;
    if (rightFanRef.current) rightFanRef.current.rotation.x += d * 6.5;
  });

  return (
    <group ref={rootRef} rotation={[0.14, -0.62, -0.06]} scale={scale}>
      {/* Lofted White Fuselage */}
      <mesh geometry={fuselageGeo} rotation={[0, 0, -Math.PI / 2]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} />
      </mesh>

      {/* Teal Belly Fairing */}
      <mesh position={[-0.08, -0.18, 0]} rotation={[0, 0, Math.PI / 2]}>
        <capsuleGeometry args={[0.2, 1.45, 12, 24]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.tealPaint} />
      </mesh>

      {/* Wraparound Blue Cockpit Windshield */}
      <mesh position={[1.18, 0.16, 0]} scale={[1.25, 0.82, 0.96]}>
        <sphereGeometry args={[0.22, 24, 18]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.tintedCanopy} />
      </mesh>

      {/* Cabin Windows Along Both Sides */}
      {windowOffsets.map((x) => (
        <group key={x}>
          <mesh position={[x, 0.12, 0.345]}>
            <boxGeometry args={[0.07, 0.075, 0.015]} />
            <meshPhysicalMaterial {...MATERIAL_PRESETS.tintedCanopy} />
          </mesh>
          <mesh position={[x, 0.12, -0.345]}>
            <boxGeometry args={[0.07, 0.075, 0.015]} />
            <meshPhysicalMaterial {...MATERIAL_PRESETS.tintedCanopy} />
          </mesh>
        </group>
      ))}

      {/* Swept Wings + Teal Winglets */}
      <mesh geometry={wingGeo} position={[0, -0.05, 0]} rotation={[Math.PI / 2, 0, 0]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
      </mesh>
      <mesh geometry={wingGeo} position={[0, -0.05, 0]} rotation={[-Math.PI / 2, 0, 0]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
      </mesh>
      {[1.9, -1.9].map((z) => (
        <mesh
          key={z}
          position={[-0.48, 0.1, z]}
          rotation={[z > 0 ? 0.24 : -0.24, 0, 0.25]}
        >
          <boxGeometry args={[0.28, 0.34, 0.04]} />
          <meshPhysicalMaterial {...MATERIAL_PRESETS.tealPaint} />
        </mesh>
      ))}

      {/* Underwing Turbofan Nacelles */}
      {[0.78, -0.78].map((z, idx) => (
        <group key={z} position={[0.16, -0.24, z]}>
          <mesh geometry={nacelleGeo} rotation={[0, 0, -Math.PI / 2]}>
            <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} side={THREE.DoubleSide} />
          </mesh>
          <group ref={idx === 0 ? leftFanRef : rightFanRef} position={[0.24, 0, 0]}>
            <mesh rotation={[0, 0, Math.PI / 2]}>
              <cylinderGeometry args={[0.13, 0.13, 0.03, 20]} />
              <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
            </mesh>
            <mesh>
              <boxGeometry args={[0.02, 0.24, 0.03]} />
              <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
            </mesh>
          </group>
        </group>
      ))}

      {/* Teal Vertical Tail Stabilizer */}
      <mesh geometry={tailFinGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.tealPaint} />
      </mesh>

      {/* Horizontal Tailplanes */}
      <mesh position={[-1.42, 0.06, 0]}>
        <boxGeometry args={[0.38, 0.045, 1.18]} />
        <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
      </mesh>

      {/* Wake Voxels */}
      {wakeDots.map(([x, y, z, color], idx) => (
        <mesh key={idx} position={[x, y, z]}>
          <boxGeometry args={[0.065, 0.065, 0.065]} />
          <meshStandardMaterial color={color} emissive={color} emissiveIntensity={0.3} />
        </mesh>
      ))}
    </group>
  );
}
