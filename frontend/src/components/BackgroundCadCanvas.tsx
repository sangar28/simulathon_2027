import React, { useEffect, useRef } from 'react';
import * as THREE from 'three';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';
import {
  applyCadRenderMode,
  createCadAssembly,
  DogActionMode,
} from '../cad/cadModels';

export interface DogBubbleState {
  visible: boolean;
  text: string;
  screenX: number;
  screenY: number;
}

interface BackgroundCadCanvasProps {
  posterRef: React.RefObject<HTMLDivElement | null>;
  overviewRef: React.RefObject<HTMLElement | null>;
  challengeRef: React.RefObject<HTMLElement | null>;
  scheduleRef: React.RefObject<HTMLElement | null>;
  participationRef: React.RefObject<HTMLElement | null>;
  prizesRef: React.RefObject<HTMLElement | null>;
  sponsorsRef: React.RefObject<HTMLElement | null>;
  onBubbleChange: (state: DogBubbleState) => void;
}

function lerpAngle(a: number, b: number, t: number): number {
  let diff = ((b - a + Math.PI) % (Math.PI * 2)) - Math.PI;
  if (diff < -Math.PI) diff += Math.PI * 2;
  return a + diff * t;
}

function easeInOut(t: number): number {
  const c = THREE.MathUtils.clamp(t, 0, 1);
  return c < 0.5 ? 2 * c * c : 1 - Math.pow(-2 * c + 2, 2) / 2;
}

function screenToWorldAtZ(
  px: number,
  py: number,
  targetZ: number,
  camera: THREE.PerspectiveCamera,
  out: THREE.Vector3
): THREE.Vector3 {
  const ndcX = (px / window.innerWidth) * 2 - 1;
  const ndcY = -(py / window.innerHeight) * 2 + 1;
  out.set(ndcX, ndcY, 0.5).unproject(camera);
  out.sub(camera.position).normalize();
  const dist = (targetZ - camera.position.z) / out.z;
  return out.multiplyScalar(dist).add(camera.position);
}

function sampleRoamPosition(
  t: number,
  scrollProgress: number,
  isDesktop: boolean,
  out: THREE.Vector3
): THREE.Vector3 {
  const xAmp = isDesktop ? 3.8 : 1.25;
  const yAmp = isDesktop ? 1.25 : 0.85;
  const x =
    Math.sin(t * 0.44) * xAmp * 0.68 +
    Math.cos(t * 0.25 + 1.1) * xAmp * 0.32 +
    Math.sin(scrollProgress * Math.PI * 2.5) * (isDesktop ? 0.8 : 0.25);
  const y = Math.sin(t * 0.33 + 0.6) * yAmp * 0.65 + Math.cos(t * 0.51) * yAmp * 0.35 - 0.1;
  const z = Math.cos(t * 0.38) * 1.2 + Math.sin(t * 0.2 + 2.0) * 0.5;
  return out.set(x, y, z);
}

/**
 * Evaluates a fast, sweeping Formula 1 figure-8 chicane racing track across Section 2.
 */
function sampleF1TrackPosition(
  t: number,
  isDesktop: boolean,
  out: THREE.Vector3
): THREE.Vector3 {
  const theta = t * 0.92;
  const x = Math.cos(theta) * (isDesktop ? 4.25 : 1.7);
  const z = Math.sin(theta) * (isDesktop ? 3.85 : 2.25) + 0.35;
  const y = -0.3 + Math.sin(theta) * 0.16;
  return out.set(x, y, z);
}

/**
 * Evaluates a sweeping futuristic superbike 360-degree front-to-back circuit across Section 3 (#challenge).
 */
function sampleBikeTrackPosition(
  t: number,
  isDesktop: boolean,
  out: THREE.Vector3
): THREE.Vector3 {
  const theta = t * 0.88;
  const x = -Math.cos(theta) * (isDesktop ? 4.35 : 1.72);
  const z = Math.sin(theta) * (isDesktop ? 3.9 : 2.25) + 0.35;
  const y = -0.22 + Math.sin(theta) * 0.18;
  return out.set(x, y, z);
}

/**
 * Evaluates a smooth banking inspection flight trajectory for the Aerospace Turbofan in Section 4.
 */
function sampleTurbofanPosition(
  t: number,
  isDesktop: boolean,
  out: THREE.Vector3
): THREE.Vector3 {
  const xAmp = isDesktop ? 3.2 : 1.25;
  const x = Math.cos(t * 0.56) * xAmp;
  const y = -0.32 + Math.sin(t * 0.85) * 0.22;
  const z = 0.55 + Math.sin(t * 0.56) * 0.55;
  return out.set(x, y, z);
}

/**
 * Evaluates a graceful sweeping airshow flight pass for the 3D Aeroplane in Section 6 (#prizes).
 */
function sampleAeroplanePosition(
  t: number,
  isDesktop: boolean,
  out: THREE.Vector3
): THREE.Vector3 {
  const theta = t * 0.78;
  const x = Math.cos(theta) * (isDesktop ? 4.3 : 1.75);
  const z = Math.sin(theta) * (isDesktop ? 3.95 : 2.3) + 0.35;
  const y = 0.06 + Math.sin(theta) * 0.24 + Math.cos(theta * 2.0) * 0.1;
  return out.set(x, y, z);
}

/**
 * Evaluates a steady 360-degree Martian exploration traverse across Section 7 (#sponsors).
 */
function sampleRoverPosition(
  t: number,
  isDesktop: boolean,
  out: THREE.Vector3
): THREE.Vector3 {
  const theta = t * 0.54;
  const x = Math.cos(theta) * (isDesktop ? 4.0 : 1.65);
  const z = Math.sin(theta) * (isDesktop ? 3.65 : 2.1) + 0.35;
  const y = -0.34 + Math.sin(theta * 3.0) * 0.08;
  return out.set(x, y, z);
}

export const BackgroundCadCanvas: React.FC<BackgroundCadCanvasProps> = ({
  posterRef,
  overviewRef,
  challengeRef,
  scheduleRef,
  participationRef,
  prizesRef,
  sponsorsRef,
  onBubbleChange,
}) => {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const onBubbleRef = useRef(onBubbleChange);
  onBubbleRef.current = onBubbleChange;

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = window.innerWidth;
    const height = window.innerHeight;

    const scene = new THREE.Scene();

    const initialAspect = width / height;
    const camera = new THREE.PerspectiveCamera(initialAspect < 0.85 ? 54 : 42, initialAspect, 0.1, 100);
    camera.position.set(0, 0.45, 9.6);

    const renderer = new THREE.WebGLRenderer({
      antialias: true,
      alpha: true,
      powerPreference: 'high-performance',
    });
    renderer.setSize(width, height);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.08;
    renderer.domElement.style.pointerEvents = 'none';
    renderer.domElement.style.touchAction = 'auto';
    container.appendChild(renderer.domElement);

    const pmrem = new THREE.PMREMGenerator(renderer);
    const roomEnv = new RoomEnvironment();
    const envTex = pmrem.fromScene(roomEnv, 0.04).texture;
    scene.environment = envTex;

    const hemi = new THREE.HemisphereLight(0xffffff, 0xcbd5e1, 0.95);
    scene.add(hemi);

    const keyLight = new THREE.DirectionalLight(0xffffff, 1.55);
    keyLight.position.set(6, 9, 7);
    scene.add(keyLight);

    const rimLight = new THREE.DirectionalLight(0x93c5fd, 0.8);
    rimLight.position.set(-6, 4, -5);
    scene.add(rimLight);

    // 1. Robot Dog Holder (Hero + Lower Roaming Sections)
    const dogHolder = new THREE.Group();
    const dogInspect = new THREE.Group();
    dogHolder.add(dogInspect);
    scene.add(dogHolder);

    const robotDog = createCadAssembly('robotdog');
    applyCadRenderMode(robotDog, 'shaded', null, null);
    dogInspect.add(robotDog.group);

    // 2. Formula 1 Race Car Holder (Section 2 - #overview Background!)
    const f1Holder = new THREE.Group();
    const f1Inspect = new THREE.Group();
    f1Holder.add(f1Inspect);
    f1Holder.scale.setScalar(0.001);
    f1Holder.visible = false;
    scene.add(f1Holder);

    const f1Car = createCadAssembly('f1car');
    applyCadRenderMode(f1Car, 'shaded', null, null);
    f1Inspect.add(f1Car.group);

    // 3. Futuristic Hyperbike Holder (Section 3 - #challenge Background!)
    const bikeHolder = new THREE.Group();
    const bikeInspect = new THREE.Group();
    bikeHolder.add(bikeInspect);
    bikeHolder.scale.setScalar(0.001);
    bikeHolder.visible = false;
    scene.add(bikeHolder);

    const superbike = createCadAssembly('superbike');
    applyCadRenderMode(superbike, 'shaded', null, null);
    bikeInspect.add(superbike.group);

    // 4. Aerospace Turbofan Engine Holder (Section 4 - #schedule Background!)
    const turbofanHolder = new THREE.Group();
    const turbofanInspect = new THREE.Group();
    turbofanHolder.add(turbofanInspect);
    turbofanHolder.scale.setScalar(0.001);
    turbofanHolder.visible = false;
    scene.add(turbofanHolder);

    const turbofan = createCadAssembly('turbofan');
    applyCadRenderMode(turbofan, 'shaded', null, null);
    turbofanInspect.add(turbofan.group);

    // 5. 6-Axis Robotic Workcell + Gyroscope Holder (Section 5 - #participation Background!)
    const workcellHolder = new THREE.Group();
    const workcellInspect = new THREE.Group();
    workcellHolder.add(workcellInspect);
    workcellHolder.scale.setScalar(0.001);
    workcellHolder.visible = false;
    scene.add(workcellHolder);

    const robotArm = createCadAssembly('robotarm');
    applyCadRenderMode(robotArm, 'shaded', null, null);
    workcellInspect.add(robotArm.group);

    // 6. High-Detailed 3D Aeroplane Holder (Section 6 - #prizes Background!)
    const planeHolder = new THREE.Group();
    const planeInspect = new THREE.Group();
    planeHolder.add(planeInspect);
    planeHolder.scale.setScalar(0.001);
    planeHolder.visible = false;
    scene.add(planeHolder);

    const aeroplane = createCadAssembly('aeroplane');
    applyCadRenderMode(aeroplane, 'shaded', null, null);
    planeInspect.add(aeroplane.group);

    // 7. 6-Wheel Mars Exploration Rover Holder (Section 7 - #sponsors Background!)
    const roverHolder = new THREE.Group();
    const roverInspect = new THREE.Group();
    roverHolder.add(roverInspect);
    roverHolder.scale.setScalar(0.001);
    roverHolder.visible = false;
    scene.add(roverHolder);

    const rover = createCadAssembly('rover');
    applyCadRenderMode(rover, 'shaded', null, null);
    roverInspect.add(rover.group);

    const contactRingGeo = new THREE.RingGeometry(0.12, 0.2, 32);
    const contactRingMat = new THREE.MeshBasicMaterial({
      color: 0x0a58ca,
      transparent: true,
      opacity: 0,
      side: THREE.DoubleSide,
      depthWrite: false,
    });
    const contactRing = new THREE.Mesh(contactRingGeo, contactRingMat);
    contactRing.rotation.y = -0.35;
    scene.add(contactRing);

    const smoothMouseX = 0;
    const smoothMouseY = 0;
    let smoothScroll = 0;

    let choreoClock = 0.2;
    let roamClock = 0;
    let f1Clock = 0.75;
    let bikeClock = 0.85;
    let turboClock = 0.4;
    let armClock = 0;
    let planeClock = 0.85;
    let roverClock = 0.7;
    const HERO_LOOP_DURATION = 26.5;

    const targetPos = new THREE.Vector3(0.05, -0.65, 2.05);
    const smoothPos = new THREE.Vector3(0.05, -0.65, 2.05);
    const prevPos = new THREE.Vector3(0.05, -0.65, 2.05);
    const roamNextPos = new THREE.Vector3();

    const f1CurPos = new THREE.Vector3(3.1, -0.2, 2.8);
    const f1NextPos = new THREE.Vector3();
    const f1SmoothPos = new THREE.Vector3(3.1, -0.2, 2.8);
    let f1Yaw = -Math.PI * 0.35;
    let f1Steer = 0;

    const bikeCurPos = new THREE.Vector3(-2.9, -0.1, 3.0);
    const bikeNextPos = new THREE.Vector3();
    const bikeSmoothPos = new THREE.Vector3(-2.9, -0.1, 3.0);
    let bikeYaw = Math.PI * 0.35;
    let bikeLean = -0.32;

    const turboCurPos = new THREE.Vector3(2.4, -0.05, 0.6);
    const turboSmoothPos = new THREE.Vector3(2.4, -0.05, 0.6);

    const planeCurPos = new THREE.Vector3(2.8, 0.2, 3.2);
    const planeNextPos = new THREE.Vector3();
    const planeSmoothPos = new THREE.Vector3(2.8, 0.2, 3.2);
    let planeYaw = -Math.PI * 0.35;
    let planeBank = 0.28;

    const roverCurPos = new THREE.Vector3(3.1, -0.34, 2.5);
    const roverNextPos = new THREE.Vector3();
    const roverSmoothPos = new THREE.Vector3(3.1, -0.34, 2.5);
    let roverYaw = -Math.PI * 0.35;
    let roverSteer = 0;

    const worldCornerBase = new THREE.Vector3();
    const worldCornerPushed = new THREE.Vector3();
    const headWorldPos = new THREE.Vector3();

    let currentYaw = 0.18;
    let lastBubbleKey = '';

    let smoothPosterX = 0;
    let smoothPosterRotZ = 0;
    let smoothPosterRotY = 0;
    let smoothPosterScale = 1;

    const handleResize = () => {
      const w = window.innerWidth;
      const h = window.innerHeight;
      const aspect = w / h;
      camera.fov = aspect < 0.85 ? 54 : 42;
      camera.aspect = aspect;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    };

    window.addEventListener('resize', handleResize);

    const clock = new THREE.Clock();
    let rafId = 0;

    const animate = () => {
      rafId = requestAnimationFrame(animate);
      const dt = Math.min(clock.getDelta(), 0.05);

      const maxScroll = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      const rawScroll = THREE.MathUtils.clamp(window.scrollY / maxScroll, 0, 1);
      smoothScroll = THREE.MathUtils.lerp(smoothScroll, rawScroll, 0.07);

      const isDesktop = window.innerWidth >= 1024;
      const xScale = isDesktop ? 1.0 : 0.42;

      const posterEl = posterRef.current;
      let isNearPoster = false;
      let posterBaseLeftPx = window.innerWidth * 0.56;
      let posterContactYPx = window.innerHeight * 0.58;

      if (posterEl) {
        const rect = posterEl.getBoundingClientRect();
        isNearPoster = isDesktop
          ? rect.bottom > 220 && rect.top < window.innerHeight - 80 && window.scrollY < 260
          : rect.bottom > 180 && rect.top < window.innerHeight - 160 && window.scrollY < 560;
        posterBaseLeftPx = rect.left - smoothPosterX;
        posterContactYPx = rect.top + rect.height * 0.64;
      }

      // Check whether Section 2 (#overview) or Section 3 (#challenge) is active
      const overviewEl = overviewRef.current;
      let isInOverview = false;
      if (!isNearPoster && overviewEl) {
        const oRect = overviewEl.getBoundingClientRect();
        isInOverview = oRect.top < window.innerHeight * 0.72 && oRect.bottom > window.innerHeight * 0.22;
      }

      const challengeEl = challengeRef.current;
      let isInChallenge = false;
      if (!isNearPoster && !isInOverview && challengeEl) {
        const cRect = challengeEl.getBoundingClientRect();
        isInChallenge = cRect.top < window.innerHeight * 0.72 && cRect.bottom > window.innerHeight * 0.22;
      }

      const scheduleEl = scheduleRef.current;
      let isInSchedule = false;
      if (!isNearPoster && !isInOverview && !isInChallenge && scheduleEl) {
        const sRect = scheduleEl.getBoundingClientRect();
        isInSchedule = sRect.top < window.innerHeight * 0.72 && sRect.bottom > window.innerHeight * 0.22;
      }

      const participationEl = participationRef.current;
      let isInParticipation = false;
      if (!isNearPoster && !isInOverview && !isInChallenge && !isInSchedule && participationEl) {
        const pRect = participationEl.getBoundingClientRect();
        isInParticipation =
          pRect.top < window.innerHeight * 0.72 && pRect.bottom > window.innerHeight * 0.22;
      }

      const prizesEl = prizesRef.current;
      let isInPrizes = false;
      if (
        !isNearPoster &&
        !isInOverview &&
        !isInChallenge &&
        !isInSchedule &&
        !isInParticipation &&
        prizesEl
      ) {
        const prRect = prizesEl.getBoundingClientRect();
        isInPrizes = prRect.top < window.innerHeight * 0.72 && prRect.bottom > window.innerHeight * 0.22;
      }

      const sponsorsEl = sponsorsRef.current;
      let isInSponsors = false;
      if (
        !isNearPoster &&
        !isInOverview &&
        !isInChallenge &&
        !isInSchedule &&
        !isInParticipation &&
        !isInPrizes &&
        sponsorsEl
      ) {
        const spRect = sponsorsEl.getBoundingClientRect();
        isInSponsors = spRect.top < window.innerHeight * 0.72 && spRect.bottom > window.innerHeight * 0.22;
      }

      rimLight.intensity = THREE.MathUtils.lerp(rimLight.intensity, isInChallenge ? 1.55 : 0.8, 0.08);
      const isVehicleInFront =
        isDesktop &&
        ((isInOverview && f1SmoothPos.z > 0.85) ||
          (isInChallenge && bikeSmoothPos.z > 0.85) ||
          (isInPrizes && planeSmoothPos.z > 0.85) ||
          (isInSponsors && roverSmoothPos.z > 0.85));
      container.style.zIndex =
        isDesktop && isNearPoster ? '4' : isVehicleInFront ? '3' : '1';

      let actionMode: DogActionMode = 'trot';
      let actionProgress = 0;
      let bubbleText = '';
      let showBubble = false;
      let forcedYaw: number | null = null;
      const posLerp = 0.1;

      let targetPosterX = 0;
      let targetPosterRotZ = 0;
      let targetPosterRotY = 0;
      let targetPosterScale = 1;
      let showContactPulse = false;

      if (isNearPoster) {
        choreoClock += dt;
        const t = choreoClock % HERO_LOOP_DURATION;
        const pushDistPx = isDesktop ? 205 : 64;

        screenToWorldAtZ(posterBaseLeftPx, posterContactYPx, 2.05, camera, worldCornerBase);
        screenToWorldAtZ(
          posterBaseLeftPx + pushDistPx,
          posterContactYPx,
          2.05,
          camera,
          worldCornerPushed
        );

        const pushWorldSpan = worldCornerPushed.x - worldCornerBase.x;
        const pawReachOffset = isDesktop ? 1.28 : 0.72;
        const contactBaseDogX = THREE.MathUtils.clamp(
          worldCornerBase.x - pawReachOffset,
          isDesktop ? -5.0 : -1.15,
          3.5
        );
        const contactBaseDogY = THREE.MathUtils.clamp(worldCornerBase.y - 0.12, -1.65, 1.4);
        const clearedSpotX = worldCornerBase.x + 0.72 * xScale;
        const detailsSpotX = THREE.MathUtils.clamp(worldCornerBase.x - 2.35 * xScale, -3.5, 1.8);

        if (t < 2.4) {
          targetPos.set(worldCornerBase.x - 1.35 * xScale, contactBaseDogY - 0.12, 2.15);
          actionMode = 'wave';
          forcedYaw = 0.18 + smoothMouseX * 0.2;
          showBubble = true;
          bubbleText = 'Hii! Welcome to SIMULATHON 👋';
        } else if (t < 3.3) {
          const p = easeInOut((t - 2.4) / 0.9);
          targetPos.set(
            THREE.MathUtils.lerp(worldCornerBase.x - 1.35 * xScale, contactBaseDogX, p),
            THREE.MathUtils.lerp(contactBaseDogY - 0.12, contactBaseDogY, p),
            THREE.MathUtils.lerp(2.15, 2.05, p)
          );
          actionMode = 'trot';
          forcedYaw = Math.PI * 0.5;
        } else if (t < 5.6) {
          const p = easeInOut((t - 3.3) / 2.3);
          targetPos.set(contactBaseDogX + pushWorldSpan * p, contactBaseDogY, 2.05);
          actionMode = 'push';
          forcedYaw = Math.PI * 0.5;
          targetPosterX = pushDistPx * p;
          targetPosterRotZ = 6.5 * p;
          targetPosterRotY = -10.5 * p;
          targetPosterScale = 1 - 0.03 * p;
          showContactPulse = true;
          contactRing.position.set(
            worldCornerBase.x + pushWorldSpan * p + 0.03,
            worldCornerBase.y + 0.08,
            2.15
          );
          showBubble = true;
          bubbleText = 'Pushing poster aside... 🐾';
        } else if (t < 6.6) {
          const p = easeInOut((t - 5.6) / 1.0);
          targetPos.set(
            THREE.MathUtils.lerp(contactBaseDogX + pushWorldSpan, clearedSpotX, p),
            contactBaseDogY,
            THREE.MathUtils.lerp(2.05, 1.75, p)
          );
          actionMode = 'trot';
          forcedYaw = -0.2;
          targetPosterX = pushDistPx;
          targetPosterRotZ = 6.5;
          targetPosterRotY = -10.5;
          targetPosterScale = 0.97;
        } else if (t < 7.7) {
          targetPos.set(clearedSpotX, contactBaseDogY, 1.75);
          actionMode = 'bow';
          forcedYaw = -0.2;
          targetPosterX = pushDistPx;
          targetPosterRotZ = 6.5;
          targetPosterRotY = -10.5;
          targetPosterScale = 0.97;
          showBubble = true;
          bubbleText = 'Watch this stunt!';
        } else if (t < 9.9) {
          targetPos.set(clearedSpotX, contactBaseDogY, 1.75);
          actionMode = 'flip';
          actionProgress = (t - 7.7) / 2.2;
          forcedYaw = -0.2;
          targetPosterX = pushDistPx;
          targetPosterRotZ = 6.5;
          targetPosterRotY = -10.5;
          targetPosterScale = 0.97;
          showBubble = true;
          bubbleText = '360° Flip Stunt!';
        } else if (t < 11.1) {
          const p = easeInOut((t - 9.9) / 1.2);
          targetPos.set(
            THREE.MathUtils.lerp(clearedSpotX, detailsSpotX, p),
            THREE.MathUtils.lerp(contactBaseDogY, contactBaseDogY + 0.1, p),
            THREE.MathUtils.lerp(1.75, 2.05, p)
          );
          actionMode = 'trot';
          targetPosterX = pushDistPx;
          targetPosterRotZ = 6.5;
          targetPosterRotY = -10.5;
          targetPosterScale = 0.97;
        } else if (t < 13.5) {
          targetPos.set(detailsSpotX, contactBaseDogY + 0.1, 2.05);
          actionMode = 'inspect';
          forcedYaw = -0.75;
          targetPosterX = pushDistPx;
          targetPosterRotZ = 6.5;
          targetPosterRotY = -10.5;
          targetPosterScale = 0.97;
          showBubble = true;
          bubbleText = 'Checking event: 28 Jan 2027 · ₹400 🔍';
        } else if (t < 14.5) {
          const p = easeInOut((t - 13.5) / 1.0);
          targetPos.set(
            THREE.MathUtils.lerp(detailsSpotX, contactBaseDogX + pushWorldSpan, p),
            THREE.MathUtils.lerp(contactBaseDogY + 0.1, contactBaseDogY, p),
            2.05
          );
          actionMode = 'trot';
          forcedYaw = Math.PI * 0.5;
          targetPosterX = pushDistPx;
          targetPosterRotZ = 6.5;
          targetPosterRotY = -10.5;
          targetPosterScale = 0.97;
        } else if (t < 17.0) {
          const p = easeInOut((t - 14.5) / 2.5);
          targetPos.set(contactBaseDogX + pushWorldSpan * (1 - p), contactBaseDogY, 2.05);
          actionMode = 'pull';
          forcedYaw = Math.PI * 0.5;
          targetPosterX = pushDistPx * (1 - p);
          targetPosterRotZ = 6.5 * (1 - p) - 4.0 * Math.sin(p * Math.PI);
          targetPosterRotY = -10.5 * (1 - p) + 8.0 * Math.sin(p * Math.PI);
          targetPosterScale = 1 - 0.03 * (1 - p);
          showContactPulse = true;
          contactRing.position.set(
            worldCornerBase.x + pushWorldSpan * (1 - p) + 0.03,
            worldCornerBase.y + 0.08,
            2.15
          );
          showBubble = true;
          bubbleText = 'Pulling poster back into place! 🐾';
        } else if (t < 18.0) {
          const p = easeInOut((t - 17.0) / 1.0);
          targetPos.set(
            THREE.MathUtils.lerp(contactBaseDogX, worldCornerBase.x - 1.5 * xScale, p),
            contactBaseDogY - 0.08,
            THREE.MathUtils.lerp(2.05, 2.15, p)
          );
          actionMode = 'trot';
        } else if (t < 21.6) {
          targetPos.set(worldCornerBase.x - 1.5 * xScale, contactBaseDogY - 0.08, 2.15);
          actionMode = 'pushup';
          forcedYaw = 0.42;
          showBubble = true;
          bubbleText = 'Training pushups! 💪';
        } else if (t < 23.8) {
          targetPos.set(worldCornerBase.x - 1.5 * xScale, contactBaseDogY - 0.08, 2.15);
          actionMode = 'play_spin';
          forcedYaw = 0.25;
          showBubble = true;
          bubbleText = 'Play time! 🐕';
        } else {
          const walkP = (t - 23.8) / (HERO_LOOP_DURATION - 23.8);
          targetPos.set(
            worldCornerBase.x - 1.35 * xScale + Math.sin(walkP * Math.PI * 2) * (0.75 * xScale),
            contactBaseDogY - 0.12,
            2.15 - Math.sin(walkP * Math.PI) * 0.45
          );
          actionMode = 'trot';
        }
      } else {
        roamClock += dt;
        sampleRoamPosition(roamClock, smoothScroll, isDesktop, targetPos);
        sampleRoamPosition(roamClock + 0.08, smoothScroll, isDesktop, roamNextPos);
        const rMod = roamClock % 18;
        if (rMod > 7.5 && rMod < 10.5) {
          actionMode = 'pushup';
          forcedYaw = 0.48;
        } else if (rMod > 13.0 && rMod < 15.2) {
          actionMode = 'play_spin';
          forcedYaw = 0.25;
        } else if (rMod > 15.2 && rMod < 17.5) {
          actionMode = 'sim_squat';
          forcedYaw = 0.45;
        } else {
          actionMode = 'trot';
          const rvx = roamNextPos.x - targetPos.x;
          const rvz = roamNextPos.z - targetPos.z;
          if (Math.hypot(rvx, rvz) > 0.001) {
            forcedYaw = Math.atan2(rvx, rvz);
          }
        }
        targetPosterX = 0;
        targetPosterRotZ = 0;
        targetPosterRotY = 0;
        targetPosterScale = 1;
      }

      if (showContactPulse) {
        const pulse = (choreoClock * 2.8) % 1;
        contactRing.visible = true;
        contactRing.scale.setScalar(0.7 + pulse * 1.15);
        contactRingMat.opacity = (1 - pulse) * 0.55;
      } else {
        contactRing.visible = false;
        contactRingMat.opacity = 0;
      }

      smoothPosterX = THREE.MathUtils.lerp(smoothPosterX, targetPosterX, 0.2);
      smoothPosterRotZ = THREE.MathUtils.lerp(smoothPosterRotZ, targetPosterRotZ, 0.2);
      smoothPosterRotY = THREE.MathUtils.lerp(smoothPosterRotY, targetPosterRotY, 0.2);
      smoothPosterScale = THREE.MathUtils.lerp(smoothPosterScale, targetPosterScale, 0.2);

      if (posterEl) {
        if (
          isNearPoster &&
          (Math.abs(smoothPosterX) > 0.3 ||
            Math.abs(smoothPosterRotZ) > 0.05 ||
            Math.abs(smoothPosterRotY) > 0.05)
        ) {
          posterEl.dataset.choreoActive = '1';
          posterEl.style.transform = `perspective(950px) translate3d(${smoothPosterX.toFixed(1)}px, 0px, 0px) rotateY(${smoothPosterRotY.toFixed(2)}deg) rotateZ(${smoothPosterRotZ.toFixed(2)}deg) scale(${smoothPosterScale.toFixed(3)})`;
          const shadowX = (-smoothPosterX * 0.08).toFixed(1);
          posterEl.style.boxShadow = `${shadowX}px 28px 60px rgba(10, 88, 202, 0.2), 0 6px 18px rgba(15, 23, 42, 0.09)`;
        } else if (posterEl.dataset.choreoActive === '1') {
          posterEl.dataset.choreoActive = '0';
          posterEl.style.transform = '';
          posterEl.style.boxShadow = '';
        }
      }

      // Cross-blend Hero Dog, Sec 2 F1, Sec 3 Superbike, Sec 4 Turbofan, Sec 5 Workcell, Sec 6 Plane, Sec 7 Rover, Sec 8+ Dog!
      const targetDogScale =
        isInOverview || isInChallenge || isInSchedule || isInParticipation || isInPrizes || isInSponsors
          ? 0.001
          : isNearPoster
            ? isDesktop
              ? 1.0
              : 0.72
            : isDesktop
              ? 1.26 + smoothScroll * 0.24
              : 0.72;
      const nextDogScale = THREE.MathUtils.lerp(
        dogHolder.scale.x,
        targetDogScale,
        targetDogScale < 0.01 ? 0.5 : 0.34
      );
      dogHolder.scale.setScalar(nextDogScale);
      dogHolder.visible = nextDogScale > 0.04;

      const targetF1Scale = isInOverview ? (isDesktop ? 1.08 : 0.66) : 0.001;
      const nextF1Scale = THREE.MathUtils.lerp(
        f1Holder.scale.x,
        targetF1Scale,
        targetF1Scale < 0.01 ? 0.5 : 0.34
      );
      f1Holder.scale.setScalar(nextF1Scale);
      f1Holder.visible = nextF1Scale > 0.04;

      const targetBikeScale = isInChallenge ? (isDesktop ? 1.14 : 0.7) : 0.001;
      const nextBikeScale = THREE.MathUtils.lerp(
        bikeHolder.scale.x,
        targetBikeScale,
        targetBikeScale < 0.01 ? 0.5 : 0.34
      );
      bikeHolder.scale.setScalar(nextBikeScale);
      bikeHolder.visible = nextBikeScale > 0.04;

      const targetTurboScale = isInSchedule ? (isDesktop ? 0.86 : 0.52) : 0.001;
      const nextTurboScale = THREE.MathUtils.lerp(
        turbofanHolder.scale.x,
        targetTurboScale,
        targetTurboScale < 0.01 ? 0.5 : 0.34
      );
      turbofanHolder.scale.setScalar(nextTurboScale);
      turbofanHolder.visible = nextTurboScale > 0.04;

      const targetArmScale = isInParticipation ? (isDesktop ? 1.24 : 0.62) : 0.001;
      const nextArmScale = THREE.MathUtils.lerp(
        workcellHolder.scale.x,
        targetArmScale,
        targetArmScale < 0.01 ? 0.5 : 0.34
      );
      workcellHolder.scale.setScalar(nextArmScale);
      workcellHolder.visible = nextArmScale > 0.04;

      const targetPlaneScale = isInPrizes ? (isDesktop ? 0.96 : 0.6) : 0.001;
      const nextPlaneScale = THREE.MathUtils.lerp(
        planeHolder.scale.x,
        targetPlaneScale,
        targetPlaneScale < 0.01 ? 0.5 : 0.34
      );
      planeHolder.scale.setScalar(nextPlaneScale);
      planeHolder.visible = nextPlaneScale > 0.04;

      const targetRoverScale = isInSponsors ? (isDesktop ? 1.08 : 0.66) : 0.001;
      const nextRoverScale = THREE.MathUtils.lerp(
        roverHolder.scale.x,
        targetRoverScale,
        targetRoverScale < 0.01 ? 0.5 : 0.34
      );
      roverHolder.scale.setScalar(nextRoverScale);
      roverHolder.visible = nextRoverScale > 0.04;

      if (f1Holder.visible) {
        f1Clock += dt;
        sampleF1TrackPosition(f1Clock, isDesktop, f1CurPos);
        sampleF1TrackPosition(f1Clock + 0.08, isDesktop, f1NextPos);
        f1SmoothPos.lerp(f1CurPos, 0.12);
        f1Holder.position.copy(f1SmoothPos);

        const fvx = f1NextPos.x - f1CurPos.x;
        const fvz = f1NextPos.z - f1CurPos.z;
        if (Math.hypot(fvx, fvz) > 0.001) {
          const nextYaw = Math.atan2(fvx, fvz);
          let yawDelta = nextYaw - f1Yaw;
          while (yawDelta > Math.PI) yawDelta -= Math.PI * 2;
          while (yawDelta < -Math.PI) yawDelta += Math.PI * 2;
          f1Steer = THREE.MathUtils.lerp(
            f1Steer,
            THREE.MathUtils.clamp(yawDelta * 3.4, -0.46, 0.46),
            0.15
          );
          f1Yaw = lerpAngle(f1Yaw, nextYaw, 0.14);
        }
        const pitchDynamics = Math.cos(f1Clock * 1.7) * 0.045;
        f1Holder.rotation.set(0.14 + pitchDynamics + smoothMouseY * 0.04, f1Yaw, -f1Steer * 0.28);
        f1Car.animate(f1Clock, 0, true, 'trot', f1Steer);
      }

      if (bikeHolder.visible) {
        bikeClock += dt;
        sampleBikeTrackPosition(bikeClock, isDesktop, bikeCurPos);
        sampleBikeTrackPosition(bikeClock + 0.08, isDesktop, bikeNextPos);
        bikeSmoothPos.lerp(bikeCurPos, 0.14);
        bikeHolder.position.copy(bikeSmoothPos);

        const bvx = bikeNextPos.x - bikeCurPos.x;
        const bvz = bikeNextPos.z - bikeCurPos.z;
        if (Math.hypot(bvx, bvz) > 0.001) {
          const nextBikeYaw = Math.atan2(bvx, bvz);
          let bikeDelta = nextBikeYaw - bikeYaw;
          while (bikeDelta > Math.PI) bikeDelta -= Math.PI * 2;
          while (bikeDelta < -Math.PI) bikeDelta += Math.PI * 2;
          // Deep futuristic MotoGP cornering lean angle + throttle wheelie surge!
          bikeLean = THREE.MathUtils.lerp(
            bikeLean,
            THREE.MathUtils.clamp(-bikeDelta * 4.5, -0.58, 0.58),
            0.14
          );
          bikeYaw = lerpAngle(bikeYaw, nextBikeYaw, 0.14);
        }
        const wheeliePitch = -Math.max(0, Math.sin(bikeClock * 1.84)) * 0.12 + 0.08;
        bikeHolder.rotation.set(wheeliePitch + smoothMouseY * 0.04, bikeYaw, bikeLean);
        superbike.animate(bikeClock, 0, true);
      }

      if (turbofanHolder.visible) {
        turboClock += dt;
        sampleTurbofanPosition(turboClock, isDesktop, turboCurPos);
        turboSmoothPos.lerp(turboCurPos, 0.1);
        turbofanHolder.position.copy(turboSmoothPos);
        // Bank cleanly toward camera while showing cutaway fan intake & exhaust plume!
        const yawSweep = Math.sin(turboClock * 0.56) * 0.42 + smoothMouseX * 0.28;
        const bankRoll = -Math.cos(turboClock * 0.56) * 0.14;
        turbofanHolder.rotation.set(0.08 + smoothMouseY * 0.16, yawSweep, bankRoll);
        turbofan.animate(turboClock, 0, true);
      }

      if (workcellHolder.visible) {
        armClock += dt;
        const driftX = Math.sin(armClock * 0.45) * (isDesktop ? 0.45 : 0.15);
        workcellHolder.position.set(driftX, -0.08 + Math.sin(armClock * 0.8) * 0.06, 0.5);
        workcellHolder.rotation.set(
          0.14 + smoothMouseY * 0.12,
          Math.sin(armClock * 0.4) * 0.22 + smoothMouseX * 0.22,
          0
        );
        robotArm.animate(armClock, 0, true);
      }

      if (planeHolder.visible) {
        planeClock += dt;
        sampleAeroplanePosition(planeClock, isDesktop, planeCurPos);
        sampleAeroplanePosition(planeClock + 0.09, isDesktop, planeNextPos);
        planeSmoothPos.lerp(planeCurPos, 0.12);
        planeHolder.position.copy(planeSmoothPos);

        const pvx = planeNextPos.x - planeCurPos.x;
        const pvy = planeNextPos.y - planeCurPos.y;
        const pvz = planeNextPos.z - planeCurPos.z;
        const horizSpeed = Math.hypot(pvx, pvz);
        if (horizSpeed > 0.001) {
          const nextPlaneYaw = Math.atan2(pvx, pvz);
          let yawDelta = nextPlaneYaw - planeYaw;
          while (yawDelta > Math.PI) yawDelta -= Math.PI * 2;
          while (yawDelta < -Math.PI) yawDelta += Math.PI * 2;
          planeBank = THREE.MathUtils.lerp(
            planeBank,
            THREE.MathUtils.clamp(-yawDelta * 3.8, -0.48, 0.48),
            0.12
          );
          planeYaw = lerpAngle(planeYaw, nextPlaneYaw, 0.12);
        }
        const climbPitch = THREE.MathUtils.clamp(-pvy / Math.max(0.05, horizSpeed) * 0.7, -0.25, 0.25);
        planeHolder.rotation.set(
          0.14 + climbPitch + smoothMouseY * 0.05,
          planeYaw,
          planeBank
        );
        aeroplane.animate(planeClock, 0, true);
      }

      if (roverHolder.visible) {
        roverClock += dt;
        sampleRoverPosition(roverClock, isDesktop, roverCurPos);
        sampleRoverPosition(roverClock + 0.1, isDesktop, roverNextPos);
        roverSmoothPos.lerp(roverCurPos, 0.12);
        roverHolder.position.copy(roverSmoothPos);

        const rvx = roverNextPos.x - roverCurPos.x;
        const rvz = roverNextPos.z - roverCurPos.z;
        if (Math.hypot(rvx, rvz) > 0.001) {
          const nextRoverYaw = Math.atan2(rvx, rvz);
          let yawDelta = nextRoverYaw - roverYaw;
          while (yawDelta > Math.PI) yawDelta -= Math.PI * 2;
          while (yawDelta < -Math.PI) yawDelta += Math.PI * 2;
          roverSteer = THREE.MathUtils.lerp(
            roverSteer,
            THREE.MathUtils.clamp(yawDelta * 2.8, -0.35, 0.35),
            0.14
          );
          roverYaw = lerpAngle(roverYaw, nextRoverYaw, 0.12);
        }
        const terrainRoll = Math.sin(roverClock * 2.2) * 0.04;
        const terrainPitch = Math.cos(roverClock * 1.9) * 0.04;
        roverHolder.rotation.set(0.12 + terrainPitch + smoothMouseY * 0.04, roverYaw, terrainRoll);
        rover.animate(roverClock, 0, true, 'trot', roverSteer);
      }

      prevPos.copy(smoothPos);
      smoothPos.lerp(targetPos, posLerp);
      dogHolder.position.copy(smoothPos);

      if (forcedYaw !== null) {
        currentYaw = lerpAngle(currentYaw, forcedYaw, 0.12);
      } else {
        const vx = smoothPos.x - prevPos.x;
        const vz = smoothPos.z - prevPos.z;
        if (Math.hypot(vx, vz) > 0.002) {
          const walkYaw = Math.atan2(vx, vz);
          currentYaw = lerpAngle(currentYaw, walkYaw, 0.12);
        }
      }

      dogHolder.rotation.set(0.12 + smoothMouseY * 0.05, currentYaw, 0);

      camera.position.set(0, 0.45, 9.6);
      camera.lookAt(0, 0, 0);

      if (dogHolder.visible) {
        robotDog.animate(
          isNearPoster ? choreoClock : roamClock,
          0,
          true,
          actionMode,
          actionProgress
        );
      }

      if (showBubble && isNearPoster && dogHolder.visible) {
        headWorldPos.set(0, 1.15, 0.55);
        dogHolder.localToWorld(headWorldPos);
        headWorldPos.project(camera);
        const padX = Math.min(130, window.innerWidth * 0.28);
        const sx = THREE.MathUtils.clamp(
          ((headWorldPos.x + 1) / 2) * window.innerWidth,
          padX,
          window.innerWidth - padX
        );
        const sy = THREE.MathUtils.clamp(
          ((-headWorldPos.y + 1) / 2) * window.innerHeight,
          90,
          window.innerHeight - 90
        );
        const nextKey = `${bubbleText}:${Math.round(sx)}:${Math.round(sy)}`;
        if (nextKey !== lastBubbleKey) {
          lastBubbleKey = nextKey;
          onBubbleRef.current({ visible: true, text: bubbleText, screenX: sx, screenY: sy });
        }
      } else if (lastBubbleKey !== 'hidden') {
        lastBubbleKey = 'hidden';
        onBubbleRef.current({ visible: false, text: '', screenX: 0, screenY: 0 });
      }

      renderer.render(scene, camera);
    };
    animate();

    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener('resize', handleResize);
      pmrem.dispose();
      envTex.dispose();
      roomEnv.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, [posterRef, overviewRef, challengeRef, scheduleRef, participationRef, prizesRef, sponsorsRef]);

  return (
    <div
      ref={mountRef}
      aria-hidden="true"
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 1,
        pointerEvents: 'none',
      }}
    />
  );
};
