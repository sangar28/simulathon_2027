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

export default function RoboticArmModel({ speed = 0.2, scale = 1.18 }) {
  const waistRef = useRef(null);
  const shoulderRef = useRef(null);
  const elbowRef = useRef(null);
  const wristRef = useRef(null);
  const leftFingerRef = useRef(null);
  const rightFingerRef = useRef(null);
  const reducedMotion = usePrefersReducedMotion();

  const { pedestalGeo, lowerArmGeo, forearmGeo, conduitGeo } = useMemo(() => {
    // Flanged Industrial Pedestal
    const pedPoints = [
      new THREE.Vector2(0.86, 0),
      new THREE.Vector2(0.86, 0.09),
      new THREE.Vector2(0.66, 0.14),
      new THREE.Vector2(0.62, 0.34),
      new THREE.Vector2(0.46, 0.42),
    ];
    const pedestal = new THREE.LatheGeometry(pedPoints, 36);

    // Tapered KUKA-style Lower Boom Arm
    const armShape = new THREE.Shape();
    armShape.moveTo(-0.18, -0.05);
    armShape.lineTo(0.18, -0.05);
    armShape.lineTo(0.13, 1.32);
    armShape.lineTo(-0.13, 1.32);
    armShape.closePath();

    const lowerArm = buildCenteredExtrusion(armShape, {
      depth: 0.24,
      bevelEnabled: true,
      bevelThickness: 0.035,
      bevelSize: 0.03,
      bevelSegments: 4,
    });

    // Tapered Forearm Link
    const forePoints = [
      new THREE.Vector2(0.16, 0),
      new THREE.Vector2(0.13, 0.62),
      new THREE.Vector2(0.11, 1.1),
    ];
    const forearm = new THREE.LatheGeometry(forePoints, 28);

    // Flexible Industrial Cable Harness
    const conduit = buildTubeFromPoints(
      [
        [-0.22, 0.28, 0.18],
        [-0.36, 0.65, 0.22],
        [-0.24, 1.05, 0.16],
      ],
      0.035,
      20,
      10
    );

    return {
      pedestalGeo: pedestal,
      lowerArmGeo: lowerArm,
      forearmGeo: forearm,
      conduitGeo: conduit,
    };
  }, []);

  useEffect(() => {
    return () => {
      pedestalGeo.dispose();
      lowerArmGeo.dispose();
      forearmGeo.dispose();
      conduitGeo.dispose();
    };
  }, [pedestalGeo, lowerArmGeo, forearmGeo, conduitGeo]);

  // Multi-axis articulated robot motion matching reference 00:41–00:54
  useFrame((state) => {
    if (reducedMotion) return;
    const t = state.clock.elapsedTime;
    if (waistRef.current) {
      waistRef.current.rotation.y = -0.45 + Math.sin(t * (0.45 + speed * 0.2)) * 0.55;
    }
    if (shoulderRef.current) {
      shoulderRef.current.rotation.z = -0.36 + Math.sin(t * 0.85) * 0.18;
    }
    if (elbowRef.current) {
      elbowRef.current.rotation.z = 1.08 + Math.cos(t * 1.05) * 0.24;
    }
    if (wristRef.current) {
      wristRef.current.rotation.z = 0.42 + Math.sin(t * 1.45) * 0.22;
      wristRef.current.rotation.y = t * 0.6;
    }
    const gripOffset = 0.085 + Math.sin(t * 2.1) * 0.025;
    if (leftFingerRef.current) leftFingerRef.current.position.x = -gripOffset;
    if (rightFingerRef.current) rightFingerRef.current.position.x = gripOffset;
  });

  return (
    <group scale={scale} position={[0, -1.05, 0]}>
      {/* Bolted Pedestal Base */}
      <mesh geometry={pedestalGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.industrialOrange} />
      </mesh>
      <mesh position={[0, 0.09, 0]}>
        <cylinderGeometry args={[0.88, 0.88, 0.03, 36]} />
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>

      {/* Rotating Waist Turret */}
      <group ref={waistRef} rotation={[0, -0.45, 0]}>
        <RoundedBox args={[0.54, 0.36, 0.5]} radius={0.07} smoothness={4} position={[0, 0.56, 0]}>
          <meshPhysicalMaterial {...MATERIAL_PRESETS.industrialOrange} />
        </RoundedBox>
        {/* Rear Counterweight */}
        <RoundedBox args={[0.3, 0.28, 0.38]} radius={0.06} smoothness={3} position={[-0.28, 0.58, 0]}>
          <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
        </RoundedBox>
        <mesh geometry={conduitGeo}>
          <meshStandardMaterial {...MATERIAL_PRESETS.matteRubber} />
        </mesh>

        {/* Shoulder Servo Joint */}
        <group ref={shoulderRef} position={[0.04, 0.72, 0]} rotation={[0, 0, -0.36]}>
          <mesh rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.21, 0.21, 0.56, 28]} />
            <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
          </mesh>
          <mesh geometry={lowerArmGeo}>
            <meshPhysicalMaterial {...MATERIAL_PRESETS.industrialOrange} />
          </mesh>

          {/* Elbow Joint */}
          <group ref={elbowRef} position={[0, 1.3, 0]} rotation={[0, 0, 1.08]}>
            <mesh rotation={[Math.PI / 2, 0, 0]}>
              <cylinderGeometry args={[0.18, 0.18, 0.42, 24]} />
              <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
            </mesh>
            <mesh position={[-0.2, 0.06, 0]}>
              <cylinderGeometry args={[0.13, 0.13, 0.34, 20]} />
              <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
            </mesh>

            {/* Forearm */}
            <mesh geometry={forearmGeo}>
              <meshPhysicalMaterial {...MATERIAL_PRESETS.industrialOrange} />
            </mesh>

            {/* Wrist & Parallel Gripper */}
            <group ref={wristRef} position={[0, 1.12, 0]} rotation={[0, 0, 0.42]}>
              <mesh>
                <cylinderGeometry args={[0.125, 0.125, 0.2, 22]} />
                <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
              </mesh>
              <RoundedBox args={[0.3, 0.08, 0.14]} radius={0.02} smoothness={2} position={[0, 0.13, 0]}>
                <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
              </RoundedBox>
              <RoundedBox
                ref={leftFingerRef}
                args={[0.048, 0.26, 0.09]}
                radius={0.015}
                smoothness={2}
                position={[-0.09, 0.27, 0]}
              >
                <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
              </RoundedBox>
              <RoundedBox
                ref={rightFingerRef}
                args={[0.048, 0.26, 0.09]}
                radius={0.015}
                smoothness={2}
                position={[0.09, 0.27, 0]}
              >
                <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
              </RoundedBox>
            </group>
          </group>
        </group>
      </group>
    </group>
  );
}
