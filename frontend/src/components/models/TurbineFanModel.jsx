import { useEffect, useMemo, useRef } from 'react';
import { useFrame } from '@react-three/fiber';
import * as THREE from 'three';
import { usePrefersReducedMotion } from '../../hooks/usePrefersReducedMotion';
import { buildCenteredExtrusion, MATERIAL_PRESETS } from './geometryHelpers';

export default function TurbineFanModel({ speed = 0.2, scale = 1.15 }) {
  const rootRef = useRef(null);
  const rotorRef = useRef(null);
  const reducedMotion = usePrefersReducedMotion();
  const blades = useMemo(() => Array.from({ length: 18 }, (_, idx) => idx), []);

  const { intakeLipGeo, compressorGeo, turbineGeo, nozzleGeo, bladeGeo } = useMemo(() => {
    // Smooth blue intake cowl bellmouth
    const lipPoints = [
      new THREE.Vector2(1.18, 0.68),
      new THREE.Vector2(1.36, 0.66),
      new THREE.Vector2(1.42, 0.45),
      new THREE.Vector2(1.36, -0.08),
      new THREE.Vector2(1.22, -0.08),
      new THREE.Vector2(1.26, 0.45),
      new THREE.Vector2(1.18, 0.68),
    ];
    const intakeLip = new THREE.LatheGeometry(lipPoints, 48);

    // Ribbed metallic compressor casing
    const compPoints = [
      new THREE.Vector2(1.16, -0.08),
      new THREE.Vector2(1.06, -0.32),
      new THREE.Vector2(1.12, -0.36),
      new THREE.Vector2(1.0, -0.62),
      new THREE.Vector2(1.06, -0.66),
      new THREE.Vector2(0.92, -0.94),
    ];
    const compressor = new THREE.LatheGeometry(compPoints, 40);

    // Orange high-pressure turbine section
    const turbPoints = [
      new THREE.Vector2(0.92, -0.94),
      new THREE.Vector2(0.84, -1.25),
      new THREE.Vector2(0.9, -1.3),
      new THREE.Vector2(0.72, -1.68),
      new THREE.Vector2(0.56, -1.85),
    ];
    const turbine = new THREE.LatheGeometry(turbPoints, 36);

    // Exhaust plug cone
    const nozPoints = [
      new THREE.Vector2(0.48, -1.68),
      new THREE.Vector2(0.28, -2.05),
      new THREE.Vector2(0.01, -2.35),
    ];
    const nozzle = new THREE.LatheGeometry(nozPoints, 28);

    // Airfoil-shaped curved fan blade
    const bladeShape = new THREE.Shape();
    bladeShape.moveTo(0, -0.08);
    bladeShape.quadraticCurveTo(0.45, -0.11, 0.86, -0.05);
    bladeShape.quadraticCurveTo(0.9, 0.04, 0.84, 0.09);
    bladeShape.quadraticCurveTo(0.42, 0.1, 0, 0.06);
    bladeShape.closePath();

    const blade = buildCenteredExtrusion(bladeShape, {
      depth: 0.032,
      bevelEnabled: true,
      bevelThickness: 0.01,
      bevelSize: 0.01,
      bevelSegments: 2,
    });

    return {
      intakeLipGeo: intakeLip,
      compressorGeo: compressor,
      turbineGeo: turbine,
      nozzleGeo: nozzle,
      bladeGeo: blade,
    };
  }, []);

  useEffect(() => {
    return () => {
      intakeLipGeo.dispose();
      compressorGeo.dispose();
      turbineGeo.dispose();
      nozzleGeo.dispose();
      bladeGeo.dispose();
    };
  }, [intakeLipGeo, compressorGeo, turbineGeo, nozzleGeo, bladeGeo]);

  useFrame((state, delta) => {
    if (reducedMotion) return;
    const d = Math.min(delta, 0.05);
    const t = state.clock.elapsedTime;
    if (rotorRef.current) {
      rotorRef.current.rotation.y -= d * 1.9;
    }
    if (rootRef.current) {
      rootRef.current.rotation.y = -0.65 + Math.sin(t * (0.18 + speed)) * 0.45;
      rootRef.current.rotation.x = 0.16 + Math.cos(t * 0.45) * 0.05;
    }
  });

  return (
    <group ref={rootRef} rotation={[0.16, -0.65, 0.05]} scale={scale}>
      <group rotation={[0, 0, -Math.PI / 2]}>
        {/* Blue Intake Bellmouth Shroud */}
        <mesh geometry={intakeLipGeo}>
          <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} side={THREE.DoubleSide} />
        </mesh>

        {/* Metallic Ribbed Compressor Housing */}
        <mesh geometry={compressorGeo}>
          <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} side={THREE.DoubleSide} />
        </mesh>

        {/* Orange High-Pressure Turbine Section */}
        <mesh geometry={turbineGeo}>
          <meshPhysicalMaterial {...MATERIAL_PRESETS.industrialOrange} side={THREE.DoubleSide} />
        </mesh>

        {/* Exhaust Tail Cone */}
        <mesh geometry={nozzleGeo}>
          <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
        </mesh>

        {/* Spinning Fan Rotor + Nose Spinner */}
        <group ref={rotorRef} position={[0, 0.28, 0]}>
          <mesh position={[0, 0.25, 0]}>
            <coneGeometry args={[0.38, 0.56, 32]} />
            <meshPhysicalMaterial {...MATERIAL_PRESETS.deepBlue} />
          </mesh>
          <mesh>
            <cylinderGeometry args={[0.38, 0.38, 0.28, 32]} />
            <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
          </mesh>

          {blades.map((idx) => {
            const angle = (idx / blades.length) * Math.PI * 2;
            return (
              <group key={idx} rotation={[0, angle, 0]}>
                <mesh
                  geometry={bladeGeo}
                  position={[0.34, 0, 0]}
                  rotation={[0.48, 0, 0.06]}
                >
                  <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
                </mesh>
              </group>
            );
          })}
        </group>
      </group>
    </group>
  );
}
