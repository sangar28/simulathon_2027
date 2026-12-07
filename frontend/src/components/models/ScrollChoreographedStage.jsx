import { useRef } from 'react';
import { Environment, Lightformer } from '@react-three/drei';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import { usePrefersReducedMotion } from '../../hooks/usePrefersReducedMotion';
import AerospaceJetModel from './AerospaceJetModel';
import EngineeringRoverModel from './EngineeringRoverModel';
import FormulaCarModel from './FormulaCarModel';
import MotorcycleModel from './MotorcycleModel';
import QuadrupedRobotModel from './QuadrupedRobotModel';
import RoboticArmModel from './RoboticArmModel';
import TurbineFanModel from './TurbineFanModel';

/**
 * Anchors a 3D model to a DOM section element without React state re-renders.
 * Reads getBoundingClientRect() inside useFrame and maps scroll progress
 * into smooth X/Y/Yaw choreography matching reference/reference.mp4.
 */
function SectionAnchoredModel({
  sectionId,
  anchor = 'bottom',
  offsetY = 0,
  keyframesX = [0, 0],
  keyframesYaw = null,
  baseScale = 1,
  mobileScale = 0.58,
  children,
}) {
  const wrapperRef = useRef(null);
  const { viewport } = useThree();
  const reducedMotion = usePrefersReducedMotion();

  useFrame(() => {
    const group = wrapperRef.current;
    if (!group) return;

    const el = document.getElementById(sectionId);
    if (!el) {
      group.visible = false;
      return;
    }

    const rect = el.getBoundingClientRect();
    const winH = window.innerHeight || 900;
    const winW = window.innerWidth || 1440;

    const anchorPx =
      anchor === 'top'
        ? rect.top + offsetY
        : anchor === 'center'
          ? rect.top + rect.height * 0.5 + offsetY
          : rect.bottom + offsetY;

    if (anchorPx < -winH * 0.9 || anchorPx > winH * 1.9) {
      group.visible = false;
      return;
    }

    group.visible = true;

    const progress = Math.min(1, Math.max(0, 1 - anchorPx / winH));
    const worldY = (0.5 - anchorPx / winH) * viewport.height;

    const isMobile = winW < 768;
    const isTablet = winW >= 768 && winW < 1024;
    const responsiveFactor = isMobile ? mobileScale : isTablet ? 0.78 : 1;

    // Piecewise linear interpolation across keyframesX
    const segCountX = keyframesX.length - 1;
    const scaledX = progress * segCountX;
    const idxX = Math.min(segCountX - 1, Math.floor(scaledX));
    const fracX = scaledX - idxX;
    const smoothFracX = fracX * fracX * (3 - 2 * fracX);
    const xNorm =
      keyframesX[idxX] + (keyframesX[idxX + 1] - keyframesX[idxX]) * smoothFracX;

    const worldX = xNorm * (viewport.width * 0.5) * (isMobile ? 0.42 : 1);

    group.position.set(worldX, worldY, 0);
    group.scale.setScalar(baseScale * responsiveFactor);

    if (keyframesYaw && !reducedMotion) {
      const segCountY = keyframesYaw.length - 1;
      const scaledY = progress * segCountY;
      const idxY = Math.min(segCountY - 1, Math.floor(scaledY));
      const fracY = scaledY - idxY;
      const yaw =
        keyframesYaw[idxY] + (keyframesYaw[idxY + 1] - keyframesYaw[idxY]) * fracY;
      group.rotation.y = yaw;
    }
  });

  return <group ref={wrapperRef}>{children}</group>;
}

function ChoreographedScene() {
  return (
    <>
      {/* Studio IBL Environment (zero external network files) */}
      <Environment resolution={128}>
        <Lightformer
          form="rect"
          intensity={2.4}
          color="#ffffff"
          position={[0, 8, 4]}
          rotation={[Math.PI / 2, 0, 0]}
          scale={[16, 10, 1]}
        />
        <Lightformer
          form="rect"
          intensity={1.6}
          color="#e0f2fe"
          position={[-8, 3, 2]}
          rotation={[0, Math.PI / 2, 0]}
          scale={[10, 6, 1]}
        />
        <Lightformer
          form="rect"
          intensity={1.3}
          color="#fef3c7"
          position={[8, 2, 3]}
          rotation={[0, -Math.PI / 2, 0]}
          scale={[10, 6, 1]}
        />
        <Lightformer
          form="ring"
          intensity={0.9}
          color="#f8fafc"
          position={[0, -6, 2]}
          rotation={[-Math.PI / 2, 0, 0]}
          scale={[12, 12, 1]}
        />
      </Environment>

      <ambientLight intensity={0.75} />
      <hemisphereLight args={['#ffffff', '#cbd5e1', 0.7]} />
      <directionalLight position={[6, 10, 8]} intensity={1.85} color="#ffffff" />
      <directionalLight position={[-6, 4, -4]} intensity={0.85} color="#bae6fd" />

      {/* 1. Hero Quadruped Robot (00:00-00:07) */}
      <SectionAnchoredModel
        sectionId="hero"
        anchor="bottom"
        offsetY={-125}
        keyframesX={[0.02, -0.02]}
        baseScale={1.16}
        mobileScale={0.62}
      >
        <QuadrupedRobotModel speed={0.22} scale={1.15} showSensorDots />
      </SectionAnchoredModel>

      {/* 2. About -> Rounds Formula 1 Car (00:08-00:21 S-sweep across viewport) */}
      <SectionAnchoredModel
        sectionId="about"
        anchor="bottom"
        offsetY={45}
        keyframesX={[0.62, -0.58, 0.42, -0.22]}
        keyframesYaw={[-0.75, -0.15, 0.45, -0.55]}
        baseScale={1.14}
        mobileScale={0.56}
      >
        <FormulaCarModel speed={0.2} scale={1.15} />
      </SectionAnchoredModel>

      {/* 3. Rounds -> Domains Sport Motorcycle (00:25-00:34) */}
      <SectionAnchoredModel
        sectionId="rounds"
        anchor="bottom"
        offsetY={25}
        keyframesX={[0.52, 0.05, -0.38]}
        baseScale={1.16}
        mobileScale={0.58}
      >
        <MotorcycleModel speed={0.22} scale={1.18} />
      </SectionAnchoredModel>

      {/* 4. Domains -> Rules Axial Jet Turbofan Engine (00:35-00:40) */}
      <SectionAnchoredModel
        sectionId="domains"
        anchor="bottom"
        offsetY={-15}
        keyframesX={[-0.36, 0.05, 0.34]}
        baseScale={1.14}
        mobileScale={0.56}
      >
        <TurbineFanModel speed={0.2} scale={1.15} />
      </SectionAnchoredModel>

      {/* 5. Rules & Evaluation Robotic Arm (00:41-00:54) */}
      <SectionAnchoredModel
        sectionId="rules"
        anchor="center"
        offsetY={90}
        keyframesX={[-0.14, 0.06]}
        baseScale={1.24}
        mobileScale={0.6}
      >
        <RoboticArmModel speed={0.2} scale={1.18} />
      </SectionAnchoredModel>

      {/* 6. Awards -> Why Participate Aerospace Jet (00:54-01:01) */}
      <SectionAnchoredModel
        sectionId="prizes"
        anchor="bottom"
        offsetY={15}
        keyframesX={[0.56, 0.0, -0.56]}
        baseScale={1.12}
        mobileScale={0.56}
      >
        <AerospaceJetModel speed={0.22} scale={1.15} />
      </SectionAnchoredModel>

      {/* 7. Why Participate -> FAQ Space Engineering Rover (01:02-01:14) */}
      <SectionAnchoredModel
        sectionId="why-participate"
        anchor="bottom"
        offsetY={25}
        keyframesX={[-0.5, 0.42, -0.28]}
        baseScale={1.12}
        mobileScale={0.58}
      >
        <EngineeringRoverModel speed={0.24} scale={1.18} />
      </SectionAnchoredModel>

      {/* 8. FAQ -> Final CTA Quadruped Robot Return (01:15-01:24) */}
      <SectionAnchoredModel
        sectionId="register-cta"
        anchor="center"
        offsetY={-15}
        keyframesX={[0.42, 0.28]}
        baseScale={1.1}
        mobileScale={0.56}
      >
        <QuadrupedRobotModel speed={0.22} scale={1.12} showSensorDots />
      </SectionAnchoredModel>
    </>
  );
}

export default function ScrollChoreographedStage() {
  const reducedMotion = usePrefersReducedMotion();

  return (
    <div
      aria-hidden="true"
      className="fixed inset-0 z-[5] pointer-events-none select-none overflow-hidden"
      style={{ pointerEvents: 'none', touchAction: 'auto' }}
    >
      <Canvas
        dpr={[1, 1.5]}
        frameloop={reducedMotion ? 'demand' : 'always'}
        camera={{ position: [0, 0, 12], fov: 38 }}
        gl={{ alpha: true, antialias: true, powerPreference: 'low-power' }}
        style={{
          pointerEvents: 'none',
          touchAction: 'auto',
          width: '100%',
          height: '100%',
        }}
        onCreated={({ gl }) => {
          gl.domElement.style.pointerEvents = 'none';
          gl.domElement.style.touchAction = 'auto';
        }}
      >
        <ChoreographedScene />
      </Canvas>
    </div>
  );
}
