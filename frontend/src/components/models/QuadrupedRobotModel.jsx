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

const LEG_CONFIGS = [
  { x: 0.76, z: 0.44, side: 1, front: true },
  { x: 0.76, z: -0.44, side: -1, front: true },
  { x: -0.76, z: 0.44, side: 1, front: false },
  { x: -0.76, z: -0.44, side: -1, front: false },
];

function SculptedLeg({ config, thighGeo, shinGeo }) {
  const hipRef = useRef(null);
  const kneeRef = useRef(null);
  const reducedMotion = usePrefersReducedMotion();

  // Gentle organic weight-shift micro-motion while planted (matching reference 00:00)
  useFrame((state) => {
    if (reducedMotion || !hipRef.current || !kneeRef.current) return;
    const t = state.clock.elapsedTime * 1.45;
    const baseHip = config.front ? 0.28 : -0.22;
    const baseKnee = config.front ? -0.62 : 0.48;
    hipRef.current.rotation.z = baseHip + Math.sin(t) * 0.025;
    kneeRef.current.rotation.z = baseKnee - Math.sin(t) * 0.03;
  });

  return (
    <group position={[config.x, 0.04, config.z]}>
      {/* Hip Abduction Servo Drum */}
      <mesh rotation={[Math.PI / 2, 0, 0]}>
        <cylinderGeometry args={[0.17, 0.17, 0.18, 28]} />
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
      </mesh>
      <mesh position={[0, 0, config.side * 0.095]} rotation={[Math.PI / 2, 0, 0]}>
        <cylinderGeometry args={[0.105, 0.105, 0.03, 24]} />
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </mesh>

      {/* Upper Femur Link */}
      <group
        ref={hipRef}
        position={[0, 0, config.side * 0.06]}
        rotation={[0, 0, config.front ? 0.28 : -0.22]}
      >
        <mesh geometry={thighGeo}>
          <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
        </mesh>

        {/* Knee Actuator */}
        <group
          ref={kneeRef}
          position={[0, -0.58, 0]}
          rotation={[0, 0, config.front ? -0.62 : 0.48]}
        >
          <mesh rotation={[Math.PI / 2, 0, 0]}>
            <cylinderGeometry args={[0.095, 0.095, 0.14, 24]} />
            <meshPhysicalMaterial {...MATERIAL_PRESETS.deepBlue} />
          </mesh>

          {/* Tapered Tibia */}
          <mesh geometry={shinGeo} position={[0, -0.32, 0]}>
            <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
          </mesh>

          {/* Ankle Collar & Rubberized Foot Pad */}
          <mesh position={[0, -0.64, 0]}>
            <cylinderGeometry args={[0.055, 0.065, 0.05, 18]} />
            <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
          </mesh>
          <mesh position={[0, -0.69, 0]}>
            <sphereGeometry args={[0.085, 22, 22]} />
            <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
          </mesh>
        </group>
      </group>
    </group>
  );
}

export default function QuadrupedRobotModel({
  speed = 0.22,
  scale = 1.15,
  showSensorDots = true,
}) {
  const rootRef = useRef(null);
  const lidarRef = useRef(null);
  const reducedMotion = usePrefersReducedMotion();

  const { chassisGeo, thighGeo, shinGeo, antennaGeo } = useMemo(() => {
    // Sculpted Spot-style side silhouette
    const bodyShape = new THREE.Shape();
    bodyShape.moveTo(-1.05, -0.1);
    bodyShape.lineTo(0.95, -0.1);
    bodyShape.quadraticCurveTo(1.22, -0.08, 1.24, 0.14);
    bodyShape.quadraticCurveTo(1.2, 0.34, 0.9, 0.36);
    bodyShape.lineTo(-0.88, 0.36);
    bodyShape.quadraticCurveTo(-1.18, 0.34, -1.18, 0.1);
    bodyShape.quadraticCurveTo(-1.18, -0.08, -1.05, -0.1);

    const chassis = buildCenteredExtrusion(bodyShape, {
      depth: 0.7,
      bevelEnabled: true,
      bevelThickness: 0.07,
      bevelSize: 0.06,
      bevelSegments: 5,
    });

    // Tapered thigh link
    const thighShape = new THREE.Shape();
    thighShape.moveTo(-0.085, 0.06);
    thighShape.lineTo(0.085, 0.06);
    thighShape.lineTo(0.062, -0.58);
    thighShape.lineTo(-0.062, -0.58);
    thighShape.closePath();

    const thigh = buildCenteredExtrusion(thighShape, {
      depth: 0.08,
      bevelEnabled: true,
      bevelThickness: 0.02,
      bevelSize: 0.018,
      bevelSegments: 3,
    });

    // Tapered shin cylinder via Lathe
    const shinPoints = [
      new THREE.Vector2(0.032, -0.32),
      new THREE.Vector2(0.042, 0.0),
      new THREE.Vector2(0.056, 0.32),
    ];
    const shin = new THREE.LatheGeometry(shinPoints, 20);

    // Swept rear telemetry antenna
    const antenna = buildTubeFromPoints(
      [
        [-0.95, 0.36, -0.18],
        [-1.08, 0.62, -0.22],
        [-1.16, 0.84, -0.24],
      ],
      0.022,
      16,
      10
    );

    return { chassisGeo: chassis, thighGeo: thigh, shinGeo: shin, antennaGeo: antenna };
  }, []);

  useEffect(() => {
    return () => {
      chassisGeo.dispose();
      thighGeo.dispose();
      shinGeo.dispose();
      antennaGeo.dispose();
    };
  }, [chassisGeo, thighGeo, shinGeo, antennaGeo]);

  const sensorRing = useMemo(() => {
    const items = [];
    for (let i = 0; i < 48; i += 1) {
      const angle = (i / 48) * Math.PI * 2;
      const radius = 1.62 + Math.sin(angle * 4) * 0.14;
      items.push([
        Math.cos(angle) * radius,
        -1.15,
        Math.sin(angle) * radius,
      ]);
    }
    return items;
  }, []);

  useFrame((state, delta) => {
    if (reducedMotion) return;
    const d = Math.min(delta, 0.05);
    const t = state.clock.elapsedTime;
    if (rootRef.current) {
      rootRef.current.rotation.y += d * speed;
      rootRef.current.position.y = Math.sin(t * 1.45) * 0.03;
    }
    if (lidarRef.current) {
      lidarRef.current.rotation.y += d * 2.4;
    }
  });

  return (
    <group ref={rootRef} rotation={[0.14, -0.56, 0]} scale={scale}>
      {/* Sculpted Beveled White Main Body */}
      <mesh geometry={chassisGeo} position={[0, 0.08, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossWhite} />
      </mesh>

      {/* Recessed Orange Lower Side Chassis */}
      <RoundedBox args={[1.66, 0.22, 0.85]} radius={0.05} smoothness={4} position={[0, 0.03, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.amberChassis} />
      </RoundedBox>

      {/* Blue Top Heatsink Deck + Fins */}
      <RoundedBox args={[1.38, 0.07, 0.64]} radius={0.02} smoothness={3} position={[-0.08, 0.51, 0]}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
      </RoundedBox>
      {[-0.56, -0.38, -0.2, -0.02, 0.16, 0.34].map((x) => (
        <RoundedBox
          key={x}
          args={[0.075, 0.03, 0.56]}
          radius={0.01}
          smoothness={2}
          position={[x, 0.555, 0]}
        >
          <meshPhysicalMaterial {...MATERIAL_PRESETS.deepBlue} />
        </RoundedBox>
      ))}

      {/* Front Depth Sensor Visor */}
      <RoundedBox args={[0.16, 0.22, 0.56]} radius={0.03} smoothness={3} position={[1.22, 0.22, 0]}>
        <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
      </RoundedBox>
      <mesh position={[1.305, 0.23, 0]}>
        <boxGeometry args={[0.02, 0.09, 0.42]} />
        <meshStandardMaterial color="#38bdf8" emissive="#0284c7" emissiveIntensity={0.65} />
      </mesh>

      {/* Spinning LiDAR Puck */}
      <group ref={lidarRef} position={[0.72, 0.62, 0]}>
        <mesh>
          <cylinderGeometry args={[0.19, 0.21, 0.2, 32]} />
          <meshStandardMaterial {...MATERIAL_PRESETS.darkGraphite} />
        </mesh>
        <mesh position={[0, 0.02, 0]}>
          <cylinderGeometry args={[0.195, 0.195, 0.045, 32]} />
          <meshStandardMaterial color="#0ea5e9" emissive="#0284c7" emissiveIntensity={0.5} />
        </mesh>
        <mesh position={[0, 0.11, 0]}>
          <cylinderGeometry args={[0.16, 0.16, 0.025, 32]} />
          <meshStandardMaterial {...MATERIAL_PRESETS.brushedSteel} />
        </mesh>
      </group>

      {/* Curved Rear Antenna */}
      <mesh geometry={antennaGeo}>
        <meshPhysicalMaterial {...MATERIAL_PRESETS.glossBlue} />
      </mesh>

      {/* Four Sculpted Articulated Legs */}
      {LEG_CONFIGS.map((leg, idx) => (
        <SculptedLeg key={idx} config={leg} thighGeo={thighGeo} shinGeo={shinGeo} />
      ))}

      {/* Ground Shadow Disc */}
      <mesh position={[0, -1.16, 0]} rotation={[-Math.PI / 2, 0, 0]} scale={[1.3, 0.9, 1]}>
        <circleGeometry args={[1.15, 36]} />
        <meshBasicMaterial color="#cbd5e1" transparent opacity={0.42} />
      </mesh>

      {/* Circular Cyan Sensor Particle Ring */}
      {showSensorDots &&
        sensorRing.map((pos, idx) => (
          <mesh key={idx} position={pos}>
            <boxGeometry args={[0.048, 0.048, 0.048]} />
            <meshStandardMaterial color="#0284c7" emissive="#38bdf8" emissiveIntensity={0.45} />
          </mesh>
        ))}
    </group>
  );
}
