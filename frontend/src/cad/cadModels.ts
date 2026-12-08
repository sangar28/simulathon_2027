import * as THREE from 'three';
import { getBrushedMetalTexture, getCarbonWeaveTexture } from './cadMaterials';

export type CadModelId =
  | 'turbofan'
  | 'robotdog'
  | 'humanoid'
  | 'satellite'
  | 'f1car'
  | 'superbike'
  | 'robotarm'
  | 'aeroplane'
  | 'rover';
export type CadRenderMode = 'shaded' | 'wireframe' | 'xray' | 'fea';

export interface CadPartEntry {
  mesh: THREE.Object3D;
  basePos: THREE.Vector3;
  explodeVec: THREE.Vector3;
  role: 'primary' | 'secondary' | 'accent' | 'steel' | 'dark' | 'gold';
  partName: string;
  materialSpec: string;
  stressMpa: number;
  safetyFactor: number;
}

export type DogActionMode =
  | 'trot'
  | 'wave'
  | 'push'
  | 'pull'
  | 'bow'
  | 'flip'
  | 'inspect'
  | 'pushup'
  | 'play_spin'
  | 'sim_squat';

export interface CadAssembly {
  id: CadModelId;
  label: string;
  domain: string;
  code: string;
  material: string;
  group: THREE.Group;
  simGroup: THREE.Group;
  parts: CadPartEntry[];
  polyCount: number;
  animate: (
    elapsed: number,
    explode: number,
    simEnabled: boolean,
    actionMode?: DogActionMode,
    actionProgress?: number,
    lookAt?: { x: number; y: number }
  ) => void;
}

export function applyFeaVertexColors(geometry: THREE.BufferGeometry, stressBias = 0): void {
  const pos = geometry.attributes.position;
  if (!pos) return;
  geometry.computeBoundingBox();
  const box = geometry.boundingBox!;
  const maxDim = Math.max(
    0.001,
    Math.hypot(box.max.x - box.min.x, box.max.y - box.min.y, box.max.z - box.min.z) * 0.5
  );
  const center = new THREE.Vector3();
  box.getCenter(center);

  const colors = new Float32Array(pos.count * 3);
  const c = new THREE.Color();

  for (let i = 0; i < pos.count; i++) {
    const x = pos.getX(i) - center.x;
    const y = pos.getY(i) - center.y;
    const z = pos.getZ(i) - center.z;
    const dist = Math.hypot(x, y, z) / maxDim;
    const wave = 0.5 + 0.5 * Math.sin(x * 3.6 + y * 2.8 + z * 2.4);
    const t = THREE.MathUtils.clamp(dist * 0.64 + wave * 0.36 + stressBias, 0, 1);

    if (t < 0.25) {
      c.setRGB(0.12, 0.35 + (t / 0.25) * 0.45, 0.95);
    } else if (t < 0.5) {
      const k = (t - 0.25) / 0.25;
      c.setRGB(0.12 + k * 0.1, 0.8 + k * 0.12, 0.95 - k * 0.55);
    } else if (t < 0.75) {
      const k = (t - 0.5) / 0.25;
      c.setRGB(0.22 + k * 0.74, 0.92 - k * 0.22, 0.4 - k * 0.32);
    } else {
      const k = (t - 0.75) / 0.25;
      c.setRGB(0.96, 0.7 - k * 0.52, 0.08);
    }

    colors[i * 3] = c.r;
    colors[i * 3 + 1] = c.g;
    colors[i * 3 + 2] = c.b;
  }

  geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3));
}

function attachCadEdges(mesh: THREE.Mesh): void {
  const edges = new THREE.EdgesGeometry(mesh.geometry, 26);
  const lineMat = new THREE.LineBasicMaterial({
    color: 0x0f172a,
    transparent: true,
    opacity: 0.2,
  });
  const wireframeOverlay = new THREE.LineSegments(edges, lineMat);
  wireframeOverlay.name = '__cad_edges';
  mesh.add(wireframeOverlay);
}

function createPartMesh(geometry: THREE.BufferGeometry, stressBias = 0): THREE.Mesh {
  applyFeaVertexColors(geometry, stressBias);
  const mat = new THREE.MeshStandardMaterial({
    color: 0xcbd5e1,
    metalness: 0.72,
    roughness: 0.26,
    envMapIntensity: 1.2,
  });
  const mesh = new THREE.Mesh(geometry, mat);
  attachCadEdges(mesh);
  return mesh;
}

function createExtrudedChamferBox(w: number, h: number, d: number, bevel = 0.04): THREE.ExtrudeGeometry {
  const hw = w * 0.5 - bevel;
  const hh = h * 0.5 - bevel;
  const shape = new THREE.Shape();
  shape.moveTo(-hw, -hh);
  shape.lineTo(hw, -hh);
  shape.lineTo(hw, hh);
  shape.lineTo(-hw, hh);
  shape.closePath();

  const geo = new THREE.ExtrudeGeometry(shape, {
    depth: Math.max(0.02, d - bevel * 2),
    bevelEnabled: true,
    bevelThickness: bevel,
    bevelSize: bevel,
    bevelSegments: 2,
  });
  geo.center();
  return geo;
}

function createTubeConduit(points: THREE.Vector3[], radius = 0.032): THREE.TubeGeometry {
  const curve = new THREE.CatmullRomCurve3(points);
  return new THREE.TubeGeometry(curve, 32, radius, 10, false);
}

function tagPartHierarchy(
  root: THREE.Object3D,
  entry: CadPartEntry,
  partIndex: number
): void {
  root.traverse((obj) => {
    if (obj instanceof THREE.Mesh) {
      obj.userData = {
        ...obj.userData,
        partIndex,
        partName: entry.partName,
        materialSpec: entry.materialSpec,
        stressMpa: entry.stressMpa,
        safetyFactor: entry.safetyFactor,
      };
    }
  });
}

function countTriangles(obj: THREE.Object3D): number {
  let tris = 0;
  obj.traverse((child) => {
    if (child instanceof THREE.Mesh && child.geometry) {
      const geo = child.geometry;
      if (geo.index) tris += geo.index.count / 3;
      else if (geo.attributes.position) tris += geo.attributes.position.count / 3;
    }
  });
  return Math.round(tris);
}

/**
 * 1. AEROSPACE HIGH-BYPASS TURBOFAN ENGINE + LIVE 3D CFD AIRFLOW STREAMLINES
 */
function buildAerospaceTurbofan(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((420 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // Concentric LP & HP Drive Shafts (kept strictly inside spinner & exhaust cone)
  const mainShaftGeo = new THREE.CylinderGeometry(0.15, 0.15, 3.9, 28);
  mainShaftGeo.rotateX(Math.PI / 2);
  const mainShaft = createPartMesh(mainShaftGeo, 0.22);
  mainShaft.position.set(0, 0, -0.15);
  reg(mainShaft, new THREE.Vector3(0, 0, -0.5), 'steel', 'LP_CORE_DRIVE_SHAFT', '4340 Cr-Mo Steel', 184);

  // Aerodynamic Nose Spinner Cone + Helical Balance Stripe
  const conePts = [
    new THREE.Vector2(0.01, 1.08),
    new THREE.Vector2(0.21, 0.74),
    new THREE.Vector2(0.45, 0.34),
    new THREE.Vector2(0.57, 0.0),
    new THREE.Vector2(0.01, 0.0),
  ];
  const spinnerGeo = new THREE.LatheGeometry(conePts, 36);
  spinnerGeo.rotateX(Math.PI / 2);
  const spinner = createPartMesh(spinnerGeo, 0.06);
  spinner.position.set(0, 0, 1.86);
  reg(spinner, new THREE.Vector3(0, 0, 2.3), 'dark', 'INTAKE_SPINNER_CONE', 'CFRP Composite', 68);

  // Titanium Fan Hub Disk with Bolted Retaining Collar
  const fanHubGeo = new THREE.CylinderGeometry(0.57, 0.63, 0.48, 36);
  fanHubGeo.rotateX(Math.PI / 2);
  const fanHub = createPartMesh(fanHubGeo, 0.24);
  fanHub.position.set(0, 0, 1.56);
  reg(fanHub, new THREE.Vector3(0, 0, 1.65), 'primary', 'TI_FAN_HUB_DISK', 'Ti-6Al-4V Forged', 198);

  // 24 Twisted Wide-Chord Swept Titanium Fan Blades
  const fanGroup = new THREE.Group();
  fanGroup.position.set(0, 0, 1.56);
  const fanBladeShape = new THREE.Shape();
  fanBladeShape.moveTo(-0.1, 0);
  fanBladeShape.quadraticCurveTo(-0.04, 0.55, -0.15, 1.09);
  fanBladeShape.lineTo(0.13, 1.06);
  fanBladeShape.quadraticCurveTo(0.16, 0.5, 0.1, 0);
  fanBladeShape.closePath();
  const fanBladeGeo = new THREE.ExtrudeGeometry(fanBladeShape, {
    depth: 0.032,
    bevelEnabled: true,
    bevelThickness: 0.008,
    bevelSize: 0.008,
    bevelSegments: 2,
  });
  fanBladeGeo.translate(0, 0, -0.016);

  const fanBlades = 24;
  for (let i = 0; i < fanBlades; i++) {
    const ang = (i / fanBlades) * Math.PI * 2;
    const pivot = new THREE.Group();
    const blade = createPartMesh(fanBladeGeo.clone(), 0.28);
    blade.position.y = 0.57;
    blade.rotation.y = 0.6;
    pivot.add(blade);
    pivot.rotation.z = ang;
    fanGroup.add(pivot);
  }
  reg(fanGroup, new THREE.Vector3(0, 0, 1.65), 'secondary', 'SWEPT_FAN_ROTOR_24X', 'Ti-6Al-4V / Hollow Core', 214);

  // Sculpted Lathe Intake Lip & Camera-Facing Cutaway Bypass Cowling (reveals internal HPC/combustor stages!)
  const intakeRingGeo = new THREE.TorusGeometry(1.74, 0.14, 18, 54, Math.PI * 1.22);
  const intakeRing = createPartMesh(intakeRingGeo, -0.06);
  intakeRing.position.set(0, 0, 1.92);
  intakeRing.rotation.z = -Math.PI * 0.61;
  reg(intakeRing, new THREE.Vector3(0, 0.55, 2.35), 'primary', 'ACOUSTIC_INTAKE_LIP', 'Al-2024-T3 Clad', 82);

  const nacelleGeo = new THREE.CylinderGeometry(1.78, 1.68, 2.55, 44, 1, true, 5.65, Math.PI * 1.22);
  nacelleGeo.rotateX(Math.PI / 2);
  const nacelle = createPartMesh(nacelleGeo, -0.1);
  nacelle.position.set(0, 0, 0.72);
  (nacelle.material as THREE.MeshStandardMaterial).side = THREE.DoubleSide;
  reg(nacelle, new THREE.Vector3(-0.85, 0.8, 0.45), 'primary', 'BYPASS_NACELLE_CUTAWAY', 'Honeycomb CFRP', 94);

  // Outer Mounting Pylon & Ribbed Thrust Linkage
  const pylonGeo = createExtrudedChamferBox(0.32, 0.96, 2.15, 0.04);
  const pylon = createPartMesh(pylonGeo, 0.14);
  pylon.position.set(0, 2.08, 0.2);
  reg(pylon, new THREE.Vector3(0, 1.6, 0.2), 'dark', 'WING_PYLON_CARRIAGE', 'Ti-6Al-4V Box Beam', 162);

  // 5 High-Pressure Compressor Stages
  const compSpinners: THREE.Group[] = [];
  for (let s = 0; s < 5; s++) {
    const zPos = 0.92 - s * 0.28;
    const rHub = 0.45 - s * 0.025;
    const diskGeo = new THREE.CylinderGeometry(rHub, rHub, 0.16, 30);
    diskGeo.rotateX(Math.PI / 2);
    const disk = createPartMesh(diskGeo, 0.22 + s * 0.04);
    disk.position.set(0, 0, zPos);
    reg(disk, new THREE.Vector3(0, 0, 0.9 - s * 0.42), 'steel', `HPC_DISK_STAGE_0${s + 1}`, 'Inconel 718', 228 + s * 8);

    const bladeRing = new THREE.Group();
    bladeRing.position.set(0, 0, zPos);
    const count = 20 - s * 2;
    const bGeo = new THREE.BoxGeometry(0.045, 0.34 - s * 0.025, 0.12);
    for (let b = 0; b < count; b++) {
      const ang = (b / count) * Math.PI * 2;
      const piv = new THREE.Group();
      const m = createPartMesh(bGeo.clone(), 0.28);
      m.position.y = rHub + 0.15;
      m.rotation.y = 0.44;
      piv.add(m);
      piv.rotation.z = ang;
      bladeRing.add(piv);
    }
    compSpinners.push(bladeRing);
    reg(
      bladeRing,
      new THREE.Vector3(0, 0, 0.9 - s * 0.42),
      s % 2 === 0 ? 'secondary' : 'accent',
      `HPC_BLADE_STAGE_0${s + 1}`,
      'Single-Crystal Ni Superalloy',
      245 + s * 6
    );
  }

  // Braided External Hydraulic & Fuel Conduits (TubeGeometry!)
  for (let c = 0; c < 3; c++) {
    const angleOff = (c - 1) * 0.55;
    const pts = [
      new THREE.Vector3(Math.sin(angleOff) * 0.92, -Math.cos(angleOff) * 0.92, 0.95),
      new THREE.Vector3(Math.sin(angleOff + 0.3) * 1.06, -Math.cos(angleOff + 0.3) * 1.06, 0.2),
      new THREE.Vector3(Math.sin(angleOff + 0.6) * 0.98, -Math.cos(angleOff + 0.6) * 0.98, -0.55),
    ];
    const conduit = createPartMesh(createTubeConduit(pts, 0.032), 0.15);
    reg(conduit, new THREE.Vector3(Math.sin(angleOff) * 0.9, -0.95, 0), 'gold', `FUEL_HYD_CONDUIT_0${c + 1}`, 'Braided Inconel Line', 118);
  }

  // Annular Combustor + Thermal Glow Ring + Fuel Manifold + 12 Fuel Injector Nozzles
  const combGeo = new THREE.CylinderGeometry(0.84, 0.84, 0.72, 34);
  combGeo.rotateX(Math.PI / 2);
  const combustor = createPartMesh(combGeo, 0.38);
  combustor.position.set(0, 0, -0.62);
  reg(combustor, new THREE.Vector3(0, 0, -0.68), 'gold', 'ANNULAR_COMBUSTOR_CORE', 'Ceramic Matrix Composite', 284);

  const emberMat = new THREE.MeshStandardMaterial({
    color: 0xf97316,
    emissive: 0xea580c,
    emissiveIntensity: 1.5,
    roughness: 0.3,
  });
  const emberRing = new THREE.Mesh(new THREE.TorusGeometry(0.76, 0.048, 12, 36), emberMat);
  emberRing.position.set(0, 0, -0.94);
  emberRing.userData.__preserveMat = true;
  reg(emberRing, new THREE.Vector3(0, 0, -1.05), 'gold', 'COMBUSTOR_THERMAL_CHAMBER', 'Thermal Plasma Core', 295);

  const manifoldGeo = new THREE.TorusGeometry(0.95, 0.048, 14, 40);
  const manifold = createPartMesh(manifoldGeo, 0.22);
  manifold.position.set(0, 0, -0.38);
  reg(manifold, new THREE.Vector3(0, 0.75, -0.38), 'steel', 'PRIMARY_FUEL_MANIFOLD', '316L Stainless Steel', 132);

  for (let i = 0; i < 12; i++) {
    const ang = (i / 12) * Math.PI * 2;
    const injGeo = new THREE.CylinderGeometry(0.036, 0.036, 0.28, 12);
    const inj = createPartMesh(injGeo, 0.35);
    inj.position.set(Math.cos(ang) * 0.9, Math.sin(ang) * 0.9, -0.48);
    inj.rotation.z = ang - Math.PI / 2;
    reg(
      inj,
      new THREE.Vector3(Math.cos(ang) * 0.7, Math.sin(ang) * 0.7, -0.5),
      'accent',
      `FUEL_INJECTOR_${String(i + 1).padStart(2, '0')}`,
      'Haynes 230 Alloy',
      258
    );
  }

  // 2 Turbine Rotor Stages
  const turbSpinners: THREE.Group[] = [];
  for (let t = 0; t < 2; t++) {
    const zPos = -1.24 - t * 0.36;
    const tHubGeo = new THREE.CylinderGeometry(0.44 + t * 0.06, 0.44 + t * 0.06, 0.2, 30);
    tHubGeo.rotateX(Math.PI / 2);
    const tHub = createPartMesh(tHubGeo, 0.36);
    tHub.position.set(0, 0, zPos);
    reg(tHub, new THREE.Vector3(0, 0, -1.25 - t * 0.55), 'steel', `LPT_TURBINE_DISK_0${t + 1}`, 'Rene 88DT Superalloy', 276);

    const tRing = new THREE.Group();
    tRing.position.set(0, 0, zPos);
    const tbGeo = new THREE.BoxGeometry(0.06, 0.48 + t * 0.08, 0.16);
    for (let b = 0; b < 22; b++) {
      const ang = (b / 22) * Math.PI * 2;
      const piv = new THREE.Group();
      const bm = createPartMesh(tbGeo.clone(), 0.4);
      bm.position.y = 0.65 + t * 0.06;
      bm.rotation.y = -0.46;
      piv.add(bm);
      piv.rotation.z = ang;
      tRing.add(piv);
    }
    turbSpinners.push(tRing);
    reg(tRing, new THREE.Vector3(0, 0, -1.25 - t * 0.55), 'gold', `LPT_ROTOR_STAGE_0${t + 1}`, 'CMSX-4 Single Crystal', 292);
  }

  // Chevron Exhaust Nozzle + Tailcone Plug
  const nozzleGeo = new THREE.CylinderGeometry(0.98, 0.72, 0.88, 28, 1, true);
  nozzleGeo.rotateX(Math.PI / 2);
  const nozzle = createPartMesh(nozzleGeo, 0.24);
  nozzle.position.set(0, 0, -1.96);
  (nozzle.material as THREE.MeshStandardMaterial).side = THREE.DoubleSide;
  reg(nozzle, new THREE.Vector3(0, 0, -2.15), 'dark', 'CHEVRON_EXHAUST_NOZZLE', 'Ti-Aluminide Acoustic', 194);

  const tailConeGeo = new THREE.ConeGeometry(0.42, 1.2, 32);
  tailConeGeo.rotateX(-Math.PI / 2);
  const tailCone = createPartMesh(tailConeGeo, 0.26);
  tailCone.position.set(0, 0, -2.12);
  reg(tailCone, new THREE.Vector3(0, 0, -2.75), 'steel', 'EXHAUST_TAILCONE_PLUG', 'Inconel 625', 175);

  // LIVE 3D CFD AIRFLOW PARTICLE STREAMLINES
  const cfdCount = 220;
  const cfdPositions = new Float32Array(cfdCount * 3);
  const cfdColors = new Float32Array(cfdCount * 3);
  const cfdMeta: { r: number; ang: number; z: number; speed: number }[] = [];
  for (let i = 0; i < cfdCount; i++) {
    const r = 0.62 + Math.random() * 1.05;
    const ang = Math.random() * Math.PI * 2;
    const z = -3.4 + Math.random() * 6.8;
    cfdMeta.push({ r, ang, z, speed: 2.2 + Math.random() * 1.6 });
    cfdPositions[i * 3] = Math.cos(ang) * r;
    cfdPositions[i * 3 + 1] = Math.sin(ang) * r;
    cfdPositions[i * 3 + 2] = z;
  }
  const cfdGeo = new THREE.BufferGeometry();
  cfdGeo.setAttribute('position', new THREE.BufferAttribute(cfdPositions, 3));
  cfdGeo.setAttribute('color', new THREE.BufferAttribute(cfdColors, 3));
  const cfdMat = new THREE.PointsMaterial({
    size: 0.085,
    vertexColors: true,
    transparent: true,
    opacity: 0.85,
  });
  const cfdPoints = new THREE.Points(cfdGeo, cfdMat);
  simGroup.add(cfdPoints);
  group.add(simGroup);

  group.rotation.y = 0.58;
  group.rotation.x = -0.14;
  group.scale.setScalar(0.74);

  return {
    id: 'turbofan',
    label: 'Aerospace Turbofan',
    domain: 'AEROSPACE CFD',
    code: 'ASM-TF-900X',
    material: 'TI-6AL-4V / INCONEL-718 / CFRP',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (elapsed: number, _explode: number, simEnabled: boolean) => {
      simGroup.visible = simEnabled;
      const lpSpin = elapsed * 4.2;
      const hpSpin = -elapsed * 6.8;
      emberMat.emissiveIntensity = 1.25 + Math.sin(elapsed * 6.5) * 0.4;
      spinner.rotation.z = lpSpin;
      fanHub.rotation.z = lpSpin;
      fanGroup.rotation.z = lpSpin;
      compSpinners.forEach((c, idx) => {
        c.rotation.z = idx % 2 === 0 ? hpSpin : lpSpin * 1.25;
      });
      turbSpinners.forEach((t) => {
        t.rotation.z = lpSpin;
      });

      if (simEnabled) {
        const posArr = cfdGeo.attributes.position.array as Float32Array;
        const colArr = cfdGeo.attributes.color.array as Float32Array;
        const c = new THREE.Color();
        for (let i = 0; i < cfdCount; i++) {
          const m = cfdMeta[i];
          m.z -= 0.045 * m.speed;
          if (m.z < -3.5) m.z = 3.4;
          const swirl = m.z < 1.5 ? m.ang + (1.5 - m.z) * 0.45 : m.ang;
          const radius = m.z < -1.0 ? m.r * 0.72 : m.r;
          posArr[i * 3] = Math.cos(swirl) * radius;
          posArr[i * 3 + 1] = Math.sin(swirl) * radius;
          posArr[i * 3 + 2] = m.z;

          // Cool blue intake -> hot amber exhaust
          if (m.z > 0.2) c.setHex(0x0284c7);
          else if (m.z > -0.8) c.setHex(0x38bdf8);
          else c.setHex(0xf59e0b);
          colArr[i * 3] = c.r;
          colArr[i * 3 + 1] = c.g;
          colArr[i * 3 + 2] = c.b;
        }
        cfdGeo.attributes.position.needsUpdate = true;
        cfdGeo.attributes.color.needsUpdate = true;
      }
    },
  };
}

/**
 * 2. QUADRUPED ROBOT DOG + RADIATOR FINS + UMBILICAL CABLES + LIVE 360° LIDAR SCANNER
 */
function buildRobotDog(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((450 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // Sculpted Monocoque Chassis Core
  const chassisGeo = createExtrudedChamferBox(1.12, 0.5, 2.5, 0.09);
  const chassis = createPartMesh(chassisGeo, 0.14);
  reg(chassis, new THREE.Vector3(0, 0, 0), 'primary', 'MONOCOQUE_CHASSIS', 'Al-7075-T6 CNC', 112);

  // Top Payload Deck + Extruded Cooling Heatsink Fin Array
  const topDeck = new THREE.Group();
  topDeck.position.set(0, 0.3, 0);
  const deckPlate = createPartMesh(createExtrudedChamferBox(0.92, 0.08, 2.1, 0.03), 0.06);
  topDeck.add(deckPlate);
  for (let f = -3; f <= 3; f++) {
    const fin = createPartMesh(new THREE.BoxGeometry(0.03, 0.08, 1.35), 0.1);
    fin.position.set(f * 0.1, 0.06, -0.2);
    topDeck.add(fin);
  }
  reg(topDeck, new THREE.Vector3(0, 1.25, 0), 'secondary', 'HEATSINK_PAYLOAD_DECK', 'Anodized Al-6061', 64);

  // Side Armor Plates + Structural Rib Stiffeners
  [-1, 1].forEach((side) => {
    const panel = createPartMesh(createExtrudedChamferBox(0.08, 0.36, 1.92, 0.025), 0.1);
    panel.position.set(side * 0.6, 0.02, 0);
    reg(panel, new THREE.Vector3(side * 1.1, 0.1, 0), 'gold', `SIDE_CHASSIS_ARMOR_${side < 0 ? 'L' : 'R'}`, 'Ti-Nitrided Alloy', 78);
  });

  // Bottom 48V Smart Battery Module
  const battery = createPartMesh(createExtrudedChamferBox(0.84, 0.16, 1.65, 0.03), 0.18);
  battery.position.set(0, -0.32, 0);
  reg(battery, new THREE.Vector3(0, -1.15, 0), 'dark', 'SMART_BATTERY_48V', 'CFRP Enclosure', 54);

  // 360° LiDAR Turret + Laser Ring
  const lidarBase = createPartMesh(new THREE.CylinderGeometry(0.24, 0.28, 0.14, 24), 0.1);
  lidarBase.position.set(0, 0.44, 0.68);
  reg(lidarBase, new THREE.Vector3(0, 1.75, 0.8), 'steel', 'LIDAR_GIMBAL_MOUNT', 'Stainless 304', 48);

  const lidarDome = createPartMesh(new THREE.CylinderGeometry(0.21, 0.21, 0.19, 28), 0.22);
  lidarDome.position.set(0, 0.59, 0.68);
  reg(lidarDome, new THREE.Vector3(0, 2.2, 0.8), 'dark', 'SOLID_STATE_LIDAR_360', 'Optic Quartz / Al', 42);

  // Front Stereo Depth Camera Visor & Cursor-Tracking Head Pivot
  const headPivot = new THREE.Group();
  headPivot.position.set(0, 0.04, 1.31);

  const visor = createPartMesh(createExtrudedChamferBox(0.74, 0.22, 0.18, 0.04), 0.15);
  headPivot.add(visor);

  const eyeMeshes: THREE.Mesh[] = [];
  [-0.19, 0.19].forEach((lx) => {
    const lensGeo = new THREE.CylinderGeometry(0.068, 0.068, 0.12, 22);
    lensGeo.rotateX(Math.PI / 2);
    const lens = createPartMesh(lensGeo, 0.26);
    lens.position.set(lx, 0, 0.09);
    headPivot.add(lens);
    eyeMeshes.push(lens);
  });
  reg(headPivot, new THREE.Vector3(0, 0.2, 1.45), 'dark', 'STEREO_DEPTH_HEAD', 'Magnesium Alloy', 62);

  // Expressive Tail Telemetry Whip at rear (-Z)
  const tailPivot = new THREE.Group();
  tailPivot.position.set(0, 0.22, -1.22);
  const tailStem = createPartMesh(new THREE.CylinderGeometry(0.025, 0.04, 0.48, 12), 0.12);
  tailStem.position.set(0, 0.2, -0.14);
  tailStem.rotation.x = -0.65;
  tailPivot.add(tailStem);
  const tailTip = createPartMesh(new THREE.SphereGeometry(0.055, 14, 14), 0.25);
  tailTip.position.set(0, 0.38, -0.28);
  tailPivot.add(tailTip);
  reg(tailPivot, new THREE.Vector3(0, 0.55, -1.5), 'accent', 'TAIL_ANTENNA_WHIP', 'Flexible Ti-Ni', 32);

  // Mood LED Status Strip across upper chassis brow
  const ledStripGeo = new THREE.BoxGeometry(0.68, 0.045, 0.06);
  const ledStripMat = new THREE.MeshStandardMaterial({
    color: 0x38bdf8,
    emissive: 0x38bdf8,
    emissiveIntensity: 0.9,
    roughness: 0.2,
  });
  const ledStrip = new THREE.Mesh(ledStripGeo, ledStripMat);
  ledStrip.position.set(0, 0.17, 0.12);
  headPivot.add(ledStrip);
  // Braided Power/CAN-Bus Cables routing from Chassis into Hip Servos
  [-1, 1].forEach((side) => {
    [0.9, -0.9].forEach((zOff, idx) => {
      const pts = [
        new THREE.Vector3(side * 0.45, 0.12, zOff * 0.72),
        new THREE.Vector3(side * 0.72, 0.22, zOff * 0.85),
        new THREE.Vector3(side * 0.68, 0.04, zOff),
      ];
      const cable = createPartMesh(createTubeConduit(pts, 0.025), 0.1);
      reg(cable, new THREE.Vector3(side * 0.85, 0.35, zOff * 0.2), 'dark', `CAN_HARNESS_${side < 0 ? 'L' : 'R'}${idx}`, 'Shielded PTFE', 28);
    });
  });

  // 4 Articulated 3-DOF Legs with Damper Cylinders & Bolt Rings
  interface LegRefs {
    name: 'FL' | 'FR' | 'RL' | 'RR';
    hipGroup: THREE.Group;
    thighGroup: THREE.Group;
    shinGroup: THREE.Group;
    side: number;
    phase: number;
  }
  const legs: LegRefs[] = [];
  const legConfigs: {
    name: 'FL' | 'FR' | 'RL' | 'RR';
    x: number;
    z: number;
    side: number;
    front: number;
    phase: number;
  }[] = [
    { name: 'FL', x: 0.66, z: 0.9, side: 1, front: 1, phase: 0 },
    { name: 'FR', x: -0.66, z: 0.9, side: -1, front: 1, phase: Math.PI },
    { name: 'RL', x: 0.66, z: -0.9, side: 1, front: -1, phase: Math.PI },
    { name: 'RR', x: -0.66, z: -0.9, side: -1, front: -1, phase: 0 },
  ];

  legConfigs.forEach((cfg) => {
    const hipServoGeo = new THREE.CylinderGeometry(0.19, 0.19, 0.34, 24);
    hipServoGeo.rotateZ(Math.PI / 2);
    const hipServo = createPartMesh(hipServoGeo, 0.25);
    hipServo.position.set(cfg.x, -0.02, cfg.z);
    reg(hipServo, new THREE.Vector3(cfg.side * 0.95, 0, cfg.front * 0.3), 'accent', `BLDC_HIP_ACTUATOR_${cfg.name}`, '48V Cycloidal Drive', 168);

    const hipGroup = new THREE.Group();
    hipGroup.position.set(cfg.x + cfg.side * 0.22, -0.02, cfg.z);

    const thighJointGeo = new THREE.CylinderGeometry(0.16, 0.16, 0.22, 22);
    thighJointGeo.rotateZ(Math.PI / 2);
    hipGroup.add(createPartMesh(thighJointGeo, 0.28));

    const thighGroup = new THREE.Group();
    const thighMesh = createPartMesh(createExtrudedChamferBox(0.15, 0.84, 0.22, 0.025), 0.22);
    thighMesh.position.y = -0.4;
    thighGroup.add(thighMesh);

    // Parallel Hydraulic/Spring Damper Rod beside thigh
    const damper = createPartMesh(new THREE.CylinderGeometry(0.038, 0.038, 0.72, 12), 0.3);
    damper.position.set(cfg.side * 0.09, -0.38, -0.08);
    thighGroup.add(damper);

    const kneeGeo = new THREE.CylinderGeometry(0.12, 0.12, 0.2, 20);
    kneeGeo.rotateZ(Math.PI / 2);
    const kneeMesh = createPartMesh(kneeGeo, 0.34);
    kneeMesh.position.y = -0.82;
    thighGroup.add(kneeMesh);

    const shinGroup = new THREE.Group();
    shinGroup.position.y = -0.82;
    const shinMesh = createPartMesh(new THREE.CylinderGeometry(0.064, 0.046, 0.86, 16), 0.26);
    shinMesh.position.y = -0.43;
    shinGroup.add(shinMesh);

    const footMesh = createPartMesh(new THREE.SphereGeometry(0.095, 16, 16), 0.36);
    footMesh.position.y = -0.88;
    shinGroup.add(footMesh);

    // Mechanical Toe Claw Pad for realistic edge grip during push/pull
    const toeMesh = createPartMesh(createExtrudedChamferBox(0.11, 0.05, 0.14, 0.015), 0.3);
    toeMesh.position.set(0, -0.92, 0.05);
    shinGroup.add(toeMesh);

    thighGroup.add(shinGroup);
    hipGroup.add(thighGroup);

    reg(
      hipGroup,
      new THREE.Vector3(cfg.side * 1.5, -0.35, cfg.front * 0.45),
      'secondary',
      `LEG_TRUSS_LINKAGE_${cfg.name}`,
      'Al-7075 / CFRP Strut',
      186
    );
    legs.push({
      name: cfg.name,
      hipGroup,
      thighGroup,
      shinGroup,
      side: cfg.side,
      phase: cfg.phase,
    });
  });

  // LIVE 360° LIDAR LASER SCAN FAN + POINT CLOUD RING
  const scanFanGeo = new THREE.ConeGeometry(2.6, 0.55, 28, 1, true, 0, 0.65);
  scanFanGeo.rotateX(Math.PI);
  const scanFanMat = new THREE.MeshBasicMaterial({
    color: 0x0a58ca,
    transparent: true,
    opacity: 0.22,
    side: THREE.DoubleSide,
    depthWrite: false,
  });
  const scanFan = new THREE.Mesh(scanFanGeo, scanFanMat);
  scanFan.position.set(0, 0.6, 0.68);
  simGroup.add(scanFan);

  const cloudPts = new Float32Array(120 * 3);
  for (let i = 0; i < 120; i++) {
    const ang = (i / 120) * Math.PI * 2;
    const rad = 1.6 + Math.sin(ang * 5) * 0.45 + Math.random() * 0.25;
    cloudPts[i * 3] = Math.cos(ang) * rad;
    cloudPts[i * 3 + 1] = -1.72;
    cloudPts[i * 3 + 2] = Math.sin(ang) * rad + 0.3;
  }
  const cloudGeo = new THREE.BufferGeometry();
  cloudGeo.setAttribute('position', new THREE.BufferAttribute(cloudPts, 3));
  const cloud = new THREE.Points(
    cloudGeo,
    new THREE.PointsMaterial({ color: 0x0284c7, size: 0.065, transparent: true, opacity: 0.78 })
  );
  simGroup.add(cloud);
  group.add(simGroup);

  // Soft Ground Contact Shadow + Landing Shockwave Ring beneath Robot Dog
  const shadowGeo = new THREE.CircleGeometry(1.45, 36);
  shadowGeo.rotateX(-Math.PI / 2);
  const shadowMat = new THREE.MeshBasicMaterial({
    color: 0x0f172a,
    transparent: true,
    opacity: 0.1,
    depthWrite: false,
  });
  const contactShadow = new THREE.Mesh(shadowGeo, shadowMat);
  contactShadow.position.set(0, -1.73, 0);
  simGroup.add(contactShadow);

  const shockRingGeo = new THREE.RingGeometry(0.85, 0.98, 48);
  shockRingGeo.rotateX(-Math.PI / 2);
  const shockRingMat = new THREE.MeshBasicMaterial({
    color: 0x0a58ca,
    transparent: true,
    opacity: 0,
    side: THREE.DoubleSide,
    depthWrite: false,
  });
  const shockRing = new THREE.Mesh(shockRingGeo, shockRingMat);
  shockRing.position.set(0, -1.72, 0);
  simGroup.add(shockRing);

  // Kinetic Footstep / Effort Micro-Particles during Push, Pull, Pushups & Landing
  const dustCount = 36;
  const dustPos = new Float32Array(dustCount * 3);
  const dustVel: { vx: number; vy: number; vz: number; life: number }[] = [];
  for (let i = 0; i < dustCount; i++) {
    const ang = (i / dustCount) * Math.PI * 2;
    dustVel.push({
      vx: Math.cos(ang) * (0.4 + Math.random() * 0.6),
      vy: 0.15 + Math.random() * 0.35,
      vz: Math.sin(ang) * (0.4 + Math.random() * 0.6),
      life: Math.random(),
    });
    dustPos[i * 3] = 0;
    dustPos[i * 3 + 1] = -1.7;
    dustPos[i * 3 + 2] = 0;
  }
  const dustGeo = new THREE.BufferGeometry();
  dustGeo.setAttribute('position', new THREE.BufferAttribute(dustPos, 3));
  const dustMat = new THREE.PointsMaterial({
    color: 0x0a58ca,
    size: 0.06,
    transparent: true,
    opacity: 0,
    depthWrite: false,
  });
  const dustPoints = new THREE.Points(dustGeo, dustMat);
  simGroup.add(dustPoints);

  group.rotation.y = 0;
  group.position.y = 0;
  group.scale.setScalar(0.88);

  return {
    id: 'robotdog',
    label: 'Quadruped Robot Dog',
    domain: 'AUTONOMOUS ROBOTICS',
    code: 'ASM-QD-12DOF',
    material: 'AL-7075-T6 / CFRP / TITANIUM',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (
      elapsed: number,
      explode: number,
      simEnabled: boolean,
      actionMode: DogActionMode = 'trot',
      actionProgress = 0,
      lookAt?: { x: number; y: number }
    ) => {
      simGroup.visible = simEnabled;
      lidarDome.rotation.y = elapsed * 5.2;
      scanFan.rotation.y = elapsed * 5.2;

      // Expressive Head Tracking & Optical Eye Pulse
      const targetHeadYaw = lookAt ? THREE.MathUtils.clamp(lookAt.x * 0.35, -0.45, 0.45) : 0;
      const targetHeadPitch = lookAt ? THREE.MathUtils.clamp(-lookAt.y * 0.25, -0.25, 0.25) : 0;
      headPivot.rotation.y = THREE.MathUtils.lerp(headPivot.rotation.y, targetHeadYaw, 0.12);
      headPivot.rotation.x = THREE.MathUtils.lerp(headPivot.rotation.x, targetHeadPitch, 0.12);

      const eyeBoost =
        actionMode === 'wave' || actionMode === 'sim_squat' || actionMode === 'inspect' ? 0.78 : 0.25;
      const moodColor =
        actionMode === 'push' || actionMode === 'pull' || actionMode === 'pushup'
          ? 0xf59e0b
          : actionMode === 'flip' || actionMode === 'bow' || actionMode === 'play_spin'
            ? 0xdb2777
            : 0x38bdf8;

      eyeMeshes.forEach((em) => {
        const m = em.material as THREE.MeshStandardMaterial;
        m.emissive.setHex(moodColor);
        m.emissiveIntensity = eyeBoost + Math.sin(elapsed * 4) * 0.12;
      });
      ledStripMat.color.setHex(moodColor);
      ledStripMat.emissive.setHex(moodColor);
      ledStripMat.emissiveIntensity = 0.75 + Math.sin(elapsed * 5) * 0.2;

      // Expressive Wagging Tail Telemetry Whip
      const wagSpeed =
        actionMode === 'wave' || actionMode === 'play_spin'
          ? 14
          : actionMode === 'trot'
            ? 7
            : 3;
      const wagAmp =
        actionMode === 'wave' || actionMode === 'play_spin'
          ? 0.48
          : actionMode === 'push' || actionMode === 'pull'
            ? 0.08
            : 0.22;
      tailPivot.rotation.z = Math.sin(elapsed * wagSpeed) * wagAmp;
      tailPivot.rotation.x = actionMode === 'push' || actionMode === 'pull' ? -0.25 : 0.12;

      shockRingMat.color.setHex(actionMode === 'flip' ? 0xdb2777 : 0x0a58ca);
      scanFanMat.color.setHex(
        actionMode === 'inspect' || actionMode === 'sim_squat' ? 0xdb2777 : 0x0a58ca
      );

      const lerpRate = 0.14;
      let targetGroupRx = 0;
      let targetGroupRy = 0;
      let targetGroupRz = 0;
      let targetGroupPosY = 0;

      // Default shockwave hidden unless landing from flip
      let shockScale = 1;
      let shockOpacity = 0;

      if (actionMode === 'wave') {
        // Sit back on rear legs, tilt nose up, lift Front-Right paw and wave "Hii!"
        targetGroupRx = -0.34;
        targetGroupPosY = -0.18;
        legs.forEach((leg) => {
          if (leg.name === 'FR') {
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(
              leg.hipGroup.rotation.z,
              -0.25 + Math.sin(elapsed * 9.5) * 0.28,
              0.25
            );
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -1.42, lerpRate);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(
              leg.shinGroup.rotation.x,
              -0.45 + Math.sin(elapsed * 9.5) * 0.35,
              0.25
            );
          } else if (leg.name === 'FL') {
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, 0.08, lerpRate);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, 0.25, lerpRate);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.12, lerpRate);
          } else {
            // Hind legs folded into realistic quadruped sit
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.1, lerpRate);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -0.78, lerpRate);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 1.72, lerpRate);
          }
        });
      } else if (actionMode === 'push') {
        // Lean forward aggressively & press Front-Right leg straight against poster corner
        targetGroupRx = 0.16;
        targetGroupPosY = -0.14 + Math.sin(elapsed * 11) * 0.02;
        legs.forEach((leg) => {
          if (leg.name === 'FR') {
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, -0.08, 0.28);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -1.52, 0.28);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.08, 0.28);
          } else if (leg.name === 'FL') {
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, 0.16, 0.22);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -0.32, 0.22);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.42, 0.22);
          } else {
            const step = Math.sin(elapsed * 8.5 + leg.phase) * 0.24;
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.1, 0.22);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, 0.36 + step, 0.25);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, -0.54, 0.25);
          }
        });
      } else if (actionMode === 'pull') {
        // Lean BACKWARD, hook front paws onto poster edge, and step backward with rear legs to pull!
        targetGroupRx = -0.22;
        targetGroupPosY = -0.18 + Math.sin(elapsed * 10) * 0.025;
        legs.forEach((leg) => {
          if (leg.name === 'FR' || leg.name === 'FL') {
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.06, 0.25);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -1.36, 0.25);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.48, 0.25);
          } else {
            const step = Math.sin(elapsed * 8.5 + leg.phase) * 0.28;
            leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.12, 0.22);
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -0.32 + step, 0.25);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.58, 0.25);
          }
        });
      } else if (actionMode === 'inspect') {
        // Curious lean-in + head tilt scanning event details with LiDAR
        targetGroupRx = 0.14;
        targetGroupPosY = -0.06 + Math.sin(elapsed * 3) * 0.03;
        headPivot.rotation.z = Math.sin(elapsed * 2.8) * 0.22;
        legs.forEach((leg) => {
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.08, 0.18);
          leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -0.15, 0.18);
          leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.28, 0.18);
        });
      } else if (actionMode === 'pushup') {
        // Athletic 4-leg robotic pushups!
        const rep = 0.5 - 0.5 * Math.cos(elapsed * 5.2);
        targetGroupPosY = -0.52 * rep;
        targetGroupRx = 0.04 * rep;
        legs.forEach((leg) => {
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(
            leg.hipGroup.rotation.z,
            leg.side * (0.22 + rep * 0.25),
            0.25
          );
          leg.thighGroup.rotation.x = THREE.MathUtils.lerp(
            leg.thighGroup.rotation.x,
            -0.25 - rep * 0.72,
            0.25
          );
          leg.shinGroup.rotation.x = THREE.MathUtils.lerp(
            leg.shinGroup.rotation.x,
            0.48 + rep * 1.15,
            0.25
          );
        });
      } else if (actionMode === 'play_spin') {
        // Joyful playful spin & head bob
        targetGroupRy = elapsed * 5.5;
        targetGroupRx = -0.12 + Math.sin(elapsed * 8) * 0.08;
        targetGroupPosY = Math.abs(Math.sin(elapsed * 6)) * 0.18;
        legs.forEach((leg) => {
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.12, 0.2);
          leg.thighGroup.rotation.x = THREE.MathUtils.lerp(
            leg.thighGroup.rotation.x,
            Math.sin(elapsed * 9 + leg.phase) * 0.35,
            0.25
          );
          leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, -0.35, 0.25);
        });
      } else if (actionMode === 'bow') {
        // Playful agile front-bow pose before stunt
        targetGroupRx = 0.32;
        targetGroupPosY = -0.22;
        legs.forEach((leg) => {
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, leg.side * 0.12, lerpRate);
          if (leg.name === 'FL' || leg.name === 'FR') {
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -0.95, lerpRate);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 0.75, lerpRate);
          } else {
            leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, 0.28, lerpRate);
            leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, -0.35, lerpRate);
          }
        });
      } else if (actionMode === 'flip') {
        // Full 360° aerial backflip / barrel stunt!
        const jumpArc = Math.sin(actionProgress * Math.PI);
        targetGroupPosY = jumpArc * 1.45;
        targetGroupRx = -actionProgress * Math.PI * 2;
        targetGroupRy = Math.sin(actionProgress * Math.PI) * 0.45;
        legs.forEach((leg) => {
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, 0, 0.25);
          leg.thighGroup.rotation.x = THREE.MathUtils.lerp(leg.thighGroup.rotation.x, -0.65, 0.25);
          leg.shinGroup.rotation.x = THREE.MathUtils.lerp(leg.shinGroup.rotation.x, 1.35, 0.25);
        });
      } else if (actionMode === 'sim_squat') {
        // Dynamic suspension & body-stabilized simulation squat dance
        const squat = 0.5 + 0.5 * Math.sin(elapsed * 4.2);
        targetGroupPosY = -0.38 * squat;
        targetGroupRx = Math.sin(elapsed * 2.1) * 0.12;
        targetGroupRy = Math.cos(elapsed * 2.1) * 0.22;
        legs.forEach((leg) => {
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(
            leg.hipGroup.rotation.z,
            leg.side * (0.14 * squat),
            0.2
          );
          leg.thighGroup.rotation.x = THREE.MathUtils.lerp(
            leg.thighGroup.rotation.x,
            -0.35 - squat * 0.55,
            0.2
          );
          leg.shinGroup.rotation.x = THREE.MathUtils.lerp(
            leg.shinGroup.rotation.x,
            0.7 + squat * 0.85,
            0.2
          );
        });
      } else {
        // Natural athletic trotting gait
        const walkSpeed = 5.0;
        const gaitBlend = 1 - explode * 0.85;
        targetGroupPosY = Math.sin(elapsed * walkSpeed * 2) * 0.04 * gaitBlend;
        legs.forEach((leg) => {
          const s = Math.sin(elapsed * walkSpeed + leg.phase);
          const c = Math.cos(elapsed * walkSpeed + leg.phase);
          leg.hipGroup.rotation.z = THREE.MathUtils.lerp(leg.hipGroup.rotation.z, 0, 0.18);
          leg.thighGroup.rotation.x = THREE.MathUtils.lerp(
            leg.thighGroup.rotation.x,
            (0.18 + s * 0.42) * gaitBlend,
            0.28
          );
          leg.shinGroup.rotation.x = THREE.MathUtils.lerp(
            leg.shinGroup.rotation.x,
            (-0.52 + Math.max(0, c) * 0.55) * gaitBlend,
            0.28
          );
        });
      }

      if (actionMode !== 'inspect') {
        headPivot.rotation.z = THREE.MathUtils.lerp(headPivot.rotation.z, 0, 0.16);
      }
      if (actionMode === 'flip') {
        group.rotation.x = targetGroupRx;
        if (actionProgress > 0.78) {
          const landP = (actionProgress - 0.78) / 0.22;
          shockScale = 1 + landP * 2.4;
          shockOpacity = (1 - landP) * 0.65;
        }
      } else {
        group.rotation.x = THREE.MathUtils.lerp(group.rotation.x, targetGroupRx, 0.14);
      }
      if (actionMode === 'play_spin') {
        group.rotation.y = targetGroupRy;
      } else {
        group.rotation.y = THREE.MathUtils.lerp(group.rotation.y, targetGroupRy, 0.14);
      }
      group.rotation.z = THREE.MathUtils.lerp(group.rotation.z, targetGroupRz, 0.16);
      group.position.y = THREE.MathUtils.lerp(group.position.y, targetGroupPosY, 0.18);

      // Keep ground shadow anchored below jumping body & scale naturally with height
      const jumpHeight = Math.max(0, group.position.y);
      contactShadow.position.y = -1.73 - group.position.y;
      contactShadow.scale.setScalar(Math.max(0.45, 1 - jumpHeight * 0.32));
      shadowMat.opacity = Math.max(0.03, 0.11 - jumpHeight * 0.05);

      shockRing.position.y = -1.72 - group.position.y;
      shockRing.scale.setScalar(shockScale);
      shockRingMat.opacity = shockOpacity;

      // Kinetic effort/footstep particles during push, pull, pushups, and play spin
      const emitKinetic =
        actionMode === 'push' ||
        actionMode === 'pull' ||
        actionMode === 'pushup' ||
        actionMode === 'play_spin';
      dustMat.opacity = THREE.MathUtils.lerp(dustMat.opacity, emitKinetic ? 0.52 : 0, 0.12);
      if (dustMat.opacity > 0.02) {
        const arr = dustGeo.attributes.position.array as Float32Array;
        for (let i = 0; i < dustCount; i++) {
          const dv = dustVel[i];
          dv.life += 0.028;
          if (dv.life > 1) dv.life = 0;
          arr[i * 3] = dv.vx * dv.life * 1.4;
          arr[i * 3 + 1] = -1.72 - group.position.y + dv.vy * dv.life * 0.65;
          arr[i * 3 + 2] = -0.35 + dv.vz * dv.life * 1.4;
        }
        dustGeo.attributes.position.needsUpdate = true;
        dustMat.color.setHex(actionMode === 'play_spin' ? 0xdb2777 : 0x0a58ca);
      }
    },
  };
}

/**
 * 3. BIPEDAL HUMANOID ROBOT + KINEMATIC VECTOR RINGS
 */
function buildHumanoidRobot(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((440 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // Pelvis Core
  const pelvis = createPartMesh(createExtrudedChamferBox(0.76, 0.3, 0.44, 0.04), 0.16);
  pelvis.position.set(0, -0.15, 0);
  reg(pelvis, new THREE.Vector3(0, -0.25, 0), 'steel', 'PELVIS_GIMBAL_BLOCK', 'Ti-6Al-4V Machined', 148);

  // Spine Vertebrae Stack + Dual Hydraulic Spine Pistons
  for (let i = 0; i < 3; i++) {
    const sp = createPartMesh(new THREE.CylinderGeometry(0.18, 0.2, 0.14, 22), 0.22);
    sp.position.set(0, 0.08 + i * 0.15, 0);
    reg(sp, new THREE.Vector3(0, 0.15 + i * 0.2, -0.35), 'dark', `SPINE_ACTUATOR_0${i + 1}`, 'Hardened Steel / CFRP', 174);
  }

  // Sculpted Torso Armor + Radial Core Reactor Turbine
  const chest = createPartMesh(createExtrudedChamferBox(0.98, 0.78, 0.56, 0.07), 0.12);
  chest.position.set(0, 0.78, 0);
  reg(chest, new THREE.Vector3(0, 0.65, 0), 'primary', 'TORSO_CHASSIS_UPPER', 'Al-7075 Monocoque', 124);

  const coreRing = createPartMesh(new THREE.TorusGeometry(0.19, 0.045, 16, 30), 0.35);
  coreRing.position.set(0, 0.82, 0.29);
  reg(coreRing, new THREE.Vector3(0, 0.7, 1.05), 'accent', 'CORE_COOLING_RING', 'Cu-Cr-Zr Alloy', 96);

  const pack = createPartMesh(createExtrudedChamferBox(0.68, 0.68, 0.28, 0.04), 0.15);
  pack.position.set(0, 0.78, -0.38);
  reg(pack, new THREE.Vector3(0, 0.65, -1.3), 'secondary', 'LI_ION_POWER_PACK', 'Anodized Al-6061', 68);

  // Neck + Sensor Head
  const neck = createPartMesh(new THREE.CylinderGeometry(0.12, 0.14, 0.24, 18), 0.18);
  neck.position.set(0, 1.28, 0);
  reg(neck, new THREE.Vector3(0, 1.3, 0), 'steel', 'NECK_2DOF_GIMBAL', 'Ti-Alloy', 84);

  const headGroup = new THREE.Group();
  headGroup.position.set(0, 1.56, 0.02);
  headGroup.add(createPartMesh(createExtrudedChamferBox(0.46, 0.42, 0.48, 0.08), 0.08));
  const visor = createPartMesh(createExtrudedChamferBox(0.4, 0.16, 0.08, 0.02), 0.22);
  visor.position.set(0, 0.02, 0.24);
  headGroup.add(visor);
  reg(headGroup, new THREE.Vector3(0, 1.9, 0.35), 'dark', 'VISION_SENSOR_HEAD', 'CFRP / Polycarbonate', 44);

  // Arms
  const armPivots: { shoulder: THREE.Group; elbow: THREE.Group; side: number }[] = [];
  [-1, 1].forEach((side) => {
    const shHousing = createPartMesh(new THREE.SphereGeometry(0.18, 20, 20), 0.24);
    shHousing.position.set(side * 0.62, 1.05, 0);
    reg(shHousing, new THREE.Vector3(side * 0.95, 0.85, 0), 'accent', `SHOULDER_HARMONIC_${side < 0 ? 'L' : 'R'}`, 'Harmonic Drive', 164);

    const shoulderGroup = new THREE.Group();
    shoulderGroup.position.set(side * 0.68, 1.05, 0);
    const upperArm = createPartMesh(createExtrudedChamferBox(0.18, 0.66, 0.18, 0.03), 0.18);
    upperArm.position.y = -0.34;
    shoulderGroup.add(upperArm);

    const elbowGroup = new THREE.Group();
    elbowGroup.position.y = -0.7;
    const elbowDrumGeo = new THREE.CylinderGeometry(0.11, 0.11, 0.22, 18);
    elbowDrumGeo.rotateZ(Math.PI / 2);
    elbowGroup.add(createPartMesh(elbowDrumGeo, 0.28));

    const forearm = createPartMesh(createExtrudedChamferBox(0.15, 0.6, 0.16, 0.025), 0.2);
    forearm.position.y = -0.32;
    elbowGroup.add(forearm);

    const hand = createPartMesh(createExtrudedChamferBox(0.12, 0.2, 0.16, 0.02), 0.25);
    hand.position.y = -0.72;
    elbowGroup.add(hand);

    shoulderGroup.add(elbowGroup);
    reg(shoulderGroup, new THREE.Vector3(side * 1.5, 0.65, 0.2), 'primary', `MANIPULATOR_ARM_${side < 0 ? 'L' : 'R'}`, 'Al-7075-T6', 136);
    armPivots.push({ shoulder: shoulderGroup, elbow: elbowGroup, side });
  });

  // Bipedal Legs
  const legPivots: { hip: THREE.Group; knee: THREE.Group; side: number }[] = [];
  [-1, 1].forEach((side) => {
    const hipDrum = createPartMesh(new THREE.SphereGeometry(0.16, 18, 18), 0.22);
    hipDrum.position.set(side * 0.25, -0.32, 0);
    reg(hipDrum, new THREE.Vector3(side * 0.55, -0.5, 0), 'accent', `HIP_ACTUATOR_${side < 0 ? 'L' : 'R'}`, 'High-Torque BLDC', 194);

    const hipGroup = new THREE.Group();
    hipGroup.position.set(side * 0.25, -0.32, 0);

    const thigh = createPartMesh(createExtrudedChamferBox(0.24, 0.78, 0.26, 0.035), 0.24);
    thigh.position.y = -0.4;
    hipGroup.add(thigh);

    const kneeGroup = new THREE.Group();
    kneeGroup.position.y = -0.82;
    const kneeDrumGeo = new THREE.CylinderGeometry(0.13, 0.13, 0.26, 18);
    kneeDrumGeo.rotateZ(Math.PI / 2);
    kneeGroup.add(createPartMesh(kneeDrumGeo, 0.32));

    const shin = createPartMesh(createExtrudedChamferBox(0.2, 0.76, 0.22, 0.03), 0.22);
    shin.position.y = -0.4;
    kneeGroup.add(shin);

    const foot = createPartMesh(createExtrudedChamferBox(0.24, 0.12, 0.46, 0.025), 0.28);
    foot.position.set(0, -0.84, 0.1);
    kneeGroup.add(foot);

    hipGroup.add(kneeGroup);
    reg(hipGroup, new THREE.Vector3(side * 0.7, -1.05, 0), 'secondary', `BIPED_ACTUATOR_LEG_${side < 0 ? 'L' : 'R'}`, 'Al-7075 / Ti Strut', 212);
    legPivots.push({ hip: hipGroup, knee: kneeGroup, side });
  });

  // Kinematic Joint Tracking Rings
  const kinRingGeo = new THREE.TorusGeometry(1.45, 0.015, 8, 64);
  kinRingGeo.rotateX(Math.PI / 2);
  const kinRing = new THREE.Mesh(
    kinRingGeo,
    new THREE.MeshBasicMaterial({ color: 0x38bdf8, transparent: true, opacity: 0.45 })
  );
  kinRing.position.y = -1.95;
  simGroup.add(kinRing);
  group.add(simGroup);

  group.rotation.y = 0.42;
  group.position.y = 0.2;
  group.scale.setScalar(0.88);

  return {
    id: 'humanoid',
    label: 'Humanoid Robot',
    domain: 'BIPEDAL MECHATRONICS',
    code: 'ASM-HM-28DOF',
    material: 'TI-ALLOY / AL-7075 / CARBON',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (elapsed: number, explode: number, simEnabled: boolean) => {
      simGroup.visible = simEnabled;
      kinRing.rotation.z = elapsed * 0.8;
      const blend = 1 - explode * 0.8;
      headGroup.rotation.y = Math.sin(elapsed * 0.9) * 0.26 * blend;
      headGroup.rotation.x = Math.sin(elapsed * 0.6) * 0.08 * blend;
      armPivots.forEach((a) => {
        a.shoulder.rotation.z = a.side * (0.14 + Math.sin(elapsed * 1.4) * 0.06) * blend;
        a.shoulder.rotation.x = Math.sin(elapsed * 1.3 + a.side) * 0.24 * blend;
        a.elbow.rotation.x = (-0.52 + Math.cos(elapsed * 1.3 + a.side) * 0.18) * blend;
      });
      legPivots.forEach((l) => {
        l.hip.rotation.x = Math.sin(elapsed * 1.3 - l.side) * 0.12 * blend;
        l.knee.rotation.x = (0.18 + Math.max(0, -Math.sin(elapsed * 1.3 - l.side)) * 0.2) * blend;
      });
    },
  };
}

/**
 * 4. ORBITAL SATELLITE + ION THRUSTER PLASMA PLUME
 */
function buildOrbitalSatellite(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((400 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  const bus = createPartMesh(new THREE.CylinderGeometry(0.85, 0.85, 1.45, 8), 0.14);
  reg(bus, new THREE.Vector3(0, 0, 0), 'gold', 'AVIONICS_BUS_MLI', 'Kapton MLI / Al-Honeycomb', 86);

  [-0.76, 0.76].forEach((yPos, i) => {
    const ring = createPartMesh(new THREE.CylinderGeometry(0.88, 0.88, 0.12, 24), 0.1);
    ring.position.set(0, yPos, 0);
    reg(ring, new THREE.Vector3(0, yPos * 1.3, 0), 'primary', `PAYLOAD_ADAPTER_RING_0${i + 1}`, 'Al-2024-T3', 112);
  });

  const dishPts = [
    new THREE.Vector2(0.01, 0),
    new THREE.Vector2(0.3, 0.06),
    new THREE.Vector2(0.6, 0.22),
    new THREE.Vector2(0.84, 0.44),
  ];
  const dish = createPartMesh(new THREE.LatheGeometry(dishPts, 34), 0.18);
  (dish.material as THREE.MeshStandardMaterial).side = THREE.DoubleSide;
  dish.position.set(0, 1.05, 0.25);
  dish.rotation.x = 0.42;
  reg(dish, new THREE.Vector3(0, 1.65, 0.65), 'primary', 'HIGH_GAIN_PARABOLIC_DISH', 'CFRP RF Mesh', 64);

  const feed = createPartMesh(new THREE.CylinderGeometry(0.06, 0.09, 0.48, 16), 0.28);
  feed.position.set(0, 1.35, 0.42);
  feed.rotation.x = 0.42;
  reg(feed, new THREE.Vector3(0, 2.25, 0.9), 'accent', 'KA_BAND_FEED_HORN', 'Beryllium Copper', 52);

  const wingGroups: THREE.Group[] = [];
  [-1, 1].forEach((side) => {
    const wing = new THREE.Group();
    wing.position.set(side * 0.9, 0, 0);
    const boomGeo = new THREE.CylinderGeometry(0.05, 0.05, 0.55, 12);
    boomGeo.rotateZ(Math.PI / 2);
    const boom = createPartMesh(boomGeo, 0.16);
    boom.position.x = side * 0.25;
    wing.add(boom);

    for (let s = 0; s < 3; s++) {
      const panel = createPartMesh(createExtrudedChamferBox(0.76, 1.15, 0.05, 0.015), 0.08 + s * 0.06);
      panel.position.x = side * (0.92 + s * 0.82);
      wing.add(panel);
    }
    wingGroups.push(wing);
    reg(wing, new THREE.Vector3(side * 1.4, 0, 0), 'secondary', `SOLAR_ARRAY_WING_${side < 0 ? 'PORT' : 'STBD'}`, 'Triple-Junction GaAs', 74);
  });

  const thruster = createPartMesh(new THREE.CylinderGeometry(0.28, 0.44, 0.48, 24, 1, true), 0.35);
  (thruster.material as THREE.MeshStandardMaterial).side = THREE.DoubleSide;
  thruster.position.set(0, -1.04, 0);
  reg(thruster, new THREE.Vector3(0, -1.65, 0), 'steel', 'HALL_ION_THRUSTER', 'Boron Nitride / Mo', 194);

  // Ion Plasma Plume Particles
  const ionCount = 90;
  const ionPos = new Float32Array(ionCount * 3);
  const ionMeta: { x: number; z: number; y: number; speed: number }[] = [];
  for (let i = 0; i < ionCount; i++) {
    const y = -1.25 - Math.random() * 1.9;
    const spread = (-y - 1.2) * 0.22;
    const x = (Math.random() - 0.5) * spread;
    const z = (Math.random() - 0.5) * spread;
    ionMeta.push({ x, y, z, speed: 1.5 + Math.random() * 1.5 });
    ionPos[i * 3] = x;
    ionPos[i * 3 + 1] = y;
    ionPos[i * 3 + 2] = z;
  }
  const ionGeo = new THREE.BufferGeometry();
  ionGeo.setAttribute('position', new THREE.BufferAttribute(ionPos, 3));
  const ionPoints = new THREE.Points(
    ionGeo,
    new THREE.PointsMaterial({ color: 0x38bdf8, size: 0.08, transparent: true, opacity: 0.85 })
  );
  simGroup.add(ionPoints);
  group.add(simGroup);

  group.rotation.x = 0.28;
  group.rotation.y = -0.5;
  group.scale.setScalar(0.84);

  return {
    id: 'satellite',
    label: 'Orbital Satellite',
    domain: 'SPACECRAFT SYSTEMS',
    code: 'ASM-SAT-LEO4',
    material: 'CFRP / AL-HONEYCOMB / KAPTON',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (elapsed: number, explode: number, simEnabled: boolean) => {
      simGroup.visible = simEnabled;
      const blend = 1 - explode * 0.7;
      wingGroups.forEach((w) => {
        w.rotation.x = Math.sin(elapsed * 0.8) * 0.35 * blend;
      });
      group.rotation.y = -0.5 + elapsed * 0.22;
      if (simEnabled) {
        const arr = ionGeo.attributes.position.array as Float32Array;
        for (let i = 0; i < ionCount; i++) {
          const m = ionMeta[i];
          m.y -= 0.04 * m.speed;
          if (m.y < -3.2) m.y = -1.25;
          const spread = (-m.y - 1.2) * 0.22;
          arr[i * 3] = m.x * (0.6 + spread);
          arr[i * 3 + 1] = m.y;
          arr[i * 3 + 2] = m.z * (0.6 + spread);
        }
        ionGeo.attributes.position.needsUpdate = true;
      }
    },
  };
}

/**
 * 5. FORMULA 1 AERODYNAMIC CAD RACE CAR + SCULPTED SIDEPODS, BRAKES & CFD WAKE
 */
function buildF1Car(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((480 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // 1. Sculpted Ground-Effect Carbon Floor Planform (tapered T-tray -> wide barge -> coke-bottle rear)
  const floorShape = new THREE.Shape();
  floorShape.moveTo(-0.24, 1.15);
  floorShape.lineTo(0.24, 1.15);
  floorShape.quadraticCurveTo(0.84, 0.95, 0.84, 0.45);
  floorShape.lineTo(0.82, -1.25);
  floorShape.quadraticCurveTo(0.75, -1.85, 0.46, -2.08);
  floorShape.lineTo(-0.46, -2.08);
  floorShape.quadraticCurveTo(-0.75, -1.85, -0.82, -1.25);
  floorShape.lineTo(-0.84, 0.45);
  floorShape.quadraticCurveTo(-0.84, 0.95, -0.24, 1.15);
  const floorGeo = new THREE.ExtrudeGeometry(floorShape, {
    depth: 0.045,
    bevelEnabled: true,
    bevelThickness: 0.015,
    bevelSize: 0.015,
    bevelSegments: 2,
  });
  floorGeo.rotateX(Math.PI / 2);
  floorGeo.translate(0, 0.025, 0);
  const floor = createPartMesh(floorGeo, 0.14);
  floor.position.set(0, -0.24, 0);
  reg(floor, new THREE.Vector3(0, -0.85, 0), 'dark', 'VENTURI_FLOOR_PLANK', 'High-Modulus CFRP', 128);

  // Rear Multi-Strake Venturi Diffuser
  for (let d = -1.5; d <= 1.5; d += 1) {
    const strake = createPartMesh(new THREE.BoxGeometry(0.025, 0.16, 0.45), 0.22);
    strake.position.set(d * 0.2, -0.15, -1.96);
    strake.rotation.x = 0.28;
    reg(strake, new THREE.Vector3(0, -0.45, -1.6), 'dark', `DIFFUSER_STRAKE_${Math.round(d + 2)}`, 'CFRP Tunnel', 142);
  }

  // 2. Sculpted Side-Silhouette Monocoque + Airbox + Shark Fin (extruded smoothly along X!)
  const bodyProfile = new THREE.Shape();
  bodyProfile.moveTo(2.45, -0.12); // Nose tip
  bodyProfile.quadraticCurveTo(1.65, -0.01, 0.92, 0.14); // Sloped nose bridge
  bodyProfile.lineTo(0.55, 0.14); // Cockpit opening dip
  bodyProfile.lineTo(0.22, 0.12);
  bodyProfile.quadraticCurveTo(0.08, 0.48, -0.18, 0.54); // Roll hoop & airbox scoop
  bodyProfile.lineTo(-0.92, 0.52); // Shark fin top edge
  bodyProfile.quadraticCurveTo(-1.35, 0.38, -1.78, 0.08); // Tapered engine cover
  bodyProfile.lineTo(-1.95, -0.12); // Gearbox tail
  bodyProfile.lineTo(2.45, -0.12);
  const monoGeo = new THREE.ExtrudeGeometry(bodyProfile, {
    depth: 0.44,
    bevelEnabled: true,
    bevelThickness: 0.08,
    bevelSize: 0.06,
    bevelSegments: 3,
    curveSegments: 24,
  });
  monoGeo.rotateY(-Math.PI / 2);
  monoGeo.translate(0.22, 0.04, 0);
  const mono = createPartMesh(monoGeo, 0.18);
  reg(mono, new THREE.Vector3(0, 0.45, 0), 'secondary', 'MONOCOQUE_SPINE_CELL', 'T1000G Carbon Monocoque', 194);

  // Airbox Intake Scoop Cavity & Nose Telemetry Camera Pods
  const airboxScoop = createPartMesh(createExtrudedChamferBox(0.18, 0.13, 0.08, 0.01), 0.16);
  airboxScoop.position.set(0, 0.52, -0.02);
  reg(airboxScoop, new THREE.Vector3(0, 0.85, 0.05), 'dark', 'AIRBOX_INTAKE_SCOOP', 'CFRP Plenum', 68);

  const nosePylon = createPartMesh(createExtrudedChamferBox(0.12, 0.12, 0.24, 0.01), 0.16);
  nosePylon.position.set(0, -0.12, 2.28);
  reg(nosePylon, new THREE.Vector3(0, -0.05, 2.3), 'dark', 'NOSE_WING_PYLON', 'High-Modulus CFRP', 162);

  // Dorsal Shark Fin Blade & T-Cam Pod
  const finShape = new THREE.Shape();
  finShape.moveTo(-0.22, 0.52);
  finShape.lineTo(-1.42, 0.5);
  finShape.lineTo(-1.68, 0.18);
  finShape.lineTo(-0.22, 0.25);
  finShape.closePath();
  const finGeo = new THREE.ExtrudeGeometry(finShape, {
    depth: 0.025,
    bevelEnabled: true,
    bevelThickness: 0.008,
    bevelSize: 0.008,
    bevelSegments: 1,
  });
  finGeo.rotateY(-Math.PI / 2);
  finGeo.translate(0.0125, 0.02, 0);
  const sharkFin = createPartMesh(finGeo, 0.16);
  reg(sharkFin, new THREE.Vector3(0, 1.05, -0.5), 'dark', 'ENGINE_COVER_SHARKFIN', 'Pre-Preg CFRP', 78);

  const tCamBar = createPartMesh(createExtrudedChamferBox(0.36, 0.04, 0.08, 0.01), 0.1);
  tCamBar.position.set(0, 0.65, -0.18);
  reg(tCamBar, new THREE.Vector3(0, 1.25, -0.1), 'gold', 'FIA_ONBOARD_TCAM', 'CFRP / Optical', 32);

  // 3. Organic Teardrop Coke-Bottle Undercut Sidepods (Left & Right)
  [-1, 1].forEach((side) => {
    const podShape = new THREE.Shape();
    podShape.moveTo(0, 0.68);
    podShape.quadraticCurveTo(side * 0.46, 0.64, side * 0.48, 0.15);
    podShape.quadraticCurveTo(side * 0.44, -0.65, side * 0.16, -1.45);
    podShape.lineTo(0, -1.55);
    podShape.closePath();

    const podGeo = new THREE.ExtrudeGeometry(podShape, {
      depth: 0.24,
      bevelEnabled: true,
      bevelThickness: 0.075,
      bevelSize: 0.055,
      bevelSegments: 3,
      curveSegments: 24,
    });
    podGeo.rotateX(Math.PI / 2);
    podGeo.translate(0, 0.14, 0);
    const pod = createPartMesh(podGeo, 0.18);
    pod.position.set(side * 0.22, -0.06, 0);
    reg(pod, new THREE.Vector3(side * 0.95, 0.18, 0), 'primary', `SIDEPOD_UNDERCUT_${side < 0 ? 'L' : 'R'}`, 'CFRP Cooling Cowling', 102);

    // Sidepod Radiator Intake Cavity Lip & Aero Mirror Stalk
    const intake = createPartMesh(createExtrudedChamferBox(0.32, 0.14, 0.08, 0.01), 0.15);
    intake.position.set(side * 0.44, 0.04, 0.68);
    intake.rotation.y = side * -0.14;
    reg(intake, new THREE.Vector3(side * 0.9, 0.18, 0.55), 'dark', `RADIATOR_INTAKE_${side < 0 ? 'L' : 'R'}`, 'Heat Exchanger Duct', 64);

    const mirror = createPartMesh(createExtrudedChamferBox(0.16, 0.06, 0.1, 0.015), 0.12);
    mirror.position.set(side * 0.48, 0.26, 0.65);
    reg(mirror, new THREE.Vector3(side * 0.85, 0.45, 0.4), 'gold', `AERO_WING_MIRROR_${side < 0 ? 'L' : 'R'}`, 'CFRP Shell', 36);
  });

  // 4. Swept Delta Arrow Multi-Element Front Wing + Curved Endplates
  const fwShape = new THREE.Shape();
  fwShape.moveTo(-1.05, -0.26);
  fwShape.lineTo(0, 0.2); // Swept forward arrow nose center
  fwShape.lineTo(1.05, -0.26);
  fwShape.lineTo(1.02, -0.58);
  fwShape.lineTo(0, -0.22);
  fwShape.lineTo(-1.02, -0.58);
  fwShape.closePath();

  const fwGeo = new THREE.ExtrudeGeometry(fwShape, {
    depth: 0.04,
    bevelEnabled: true,
    bevelThickness: 0.012,
    bevelSize: 0.012,
    bevelSegments: 2,
  });
  fwGeo.rotateX(Math.PI / 2);
  const fwMain = createPartMesh(fwGeo, 0.22);
  fwMain.position.set(0, -0.18, 2.46);
  reg(fwMain, new THREE.Vector3(0, -0.2, 2.25), 'dark', 'DELTA_FRONT_WING_MAIN', 'High-Load CFRP', 154);

  // Upper Front Wing Cascade Flaps (Split L/R angled downforce elements)
  [-1, 1].forEach((side) => {
    const flap = createPartMesh(createExtrudedChamferBox(0.88, 0.032, 0.22, 0.008), 0.26);
    flap.position.set(side * 0.54, -0.14, 2.12);
    flap.rotation.x = 0.34;
    flap.rotation.y = side * -0.22;
    reg(flap, new THREE.Vector3(side * 0.35, 0.2, 2.25), 'accent', `FW_CASCADE_FLAP_${side < 0 ? 'L' : 'R'}`, 'Aero CFRP', 142);

    const epShape = new THREE.Shape();
    epShape.moveTo(0.28, -0.02);
    epShape.quadraticCurveTo(0.18, 0.26, -0.28, 0.22);
    epShape.lineTo(-0.34, -0.02);
    epShape.closePath();
    const epGeo = new THREE.ExtrudeGeometry(epShape, {
      depth: 0.035,
      bevelEnabled: true,
      bevelThickness: 0.008,
      bevelSize: 0.008,
      bevelSegments: 2,
    });
    epGeo.rotateY(-Math.PI / 2);
    const ep = createPartMesh(epGeo, 0.16);
    ep.position.set(side * 1.05, -0.18, 2.12);
    reg(ep, new THREE.Vector3(side * 0.65, 0.1, 2.25), 'gold', `FW_ENDPLATE_${side < 0 ? 'L' : 'R'}`, 'Sculpted CFRP', 88);
  });

  // 5. Cockpit Titanium Halo, F1 Butterfly Steering Wheel & Driver Helmet
  const haloCurve = new THREE.CatmullRomCurve3([
    new THREE.Vector3(-0.27, 0.21, 0.16),
    new THREE.Vector3(-0.24, 0.42, 0.54),
    new THREE.Vector3(0, 0.46, 0.88),
    new THREE.Vector3(0.24, 0.42, 0.54),
    new THREE.Vector3(0.27, 0.21, 0.16),
  ]);
  const halo = createPartMesh(new THREE.TubeGeometry(haloCurve, 32, 0.034, 14, false), 0.28);
  reg(halo, new THREE.Vector3(0, 0.95, 0.2), 'dark', 'TI_HALO_SAFETY_HOOP', 'Grade-5 Ti-6Al-4V', 265);

  const haloPillar = createPartMesh(new THREE.CylinderGeometry(0.024, 0.03, 0.34, 12), 0.24);
  haloPillar.position.set(0, 0.31, 0.94);
  haloPillar.rotation.x = -0.58;
  reg(haloPillar, new THREE.Vector3(0, 0.85, 0.4), 'dark', 'HALO_FRONT_PYLON', 'Ti-6Al-4V', 210);

  const helmet = createPartMesh(new THREE.SphereGeometry(0.15, 24, 24), 0.18);
  helmet.position.set(0, 0.26, 0.32);
  reg(helmet, new THREE.Vector3(0, 0.78, 0), 'gold', 'DRIVER_HELMET_AERO', 'Carbon / Kevlar', 45);

  const visor = createPartMesh(new THREE.CylinderGeometry(0.153, 0.153, 0.055, 20, 1, false, -0.75, 1.5), 0.08);
  visor.position.set(0, 0.28, 0.32);
  reg(visor, new THREE.Vector3(0, 0.82, 0.05), 'dark', 'HELMET_IRIDIUM_VISOR', 'Polycarbonate Shield', 18);

  const steeringWheel = createPartMesh(createExtrudedChamferBox(0.22, 0.12, 0.04, 0.01), 0.15);
  steeringWheel.position.set(0, 0.22, 0.62);
  steeringWheel.rotation.x = -0.35;
  reg(steeringWheel, new THREE.Vector3(0, 0.65, 0.35), 'dark', 'F1_BUTTERFLY_WHEEL', 'CFRP / Telemetry', 28);

  // 6. Sculpted Rear DRS Wing + Beam Wing + Swan-Neck Pylons + Inconel Exhaust + FIA Rain Light
  const beamWing = createPartMesh(createExtrudedChamferBox(1.12, 0.045, 0.22, 0.01), 0.22);
  beamWing.position.set(0, 0.12, -1.96);
  beamWing.rotation.x = 0.25;
  reg(beamWing, new THREE.Vector3(0, 0.45, -1.7), 'dark', 'REAR_BEAM_WING', 'Aero CFRP', 164);

  [-0.14, 0.14].forEach((px, pIdx) => {
    const rwPylon = createPartMesh(createExtrudedChamferBox(0.03, 0.52, 0.18, 0.008), 0.18);
    rwPylon.position.set(px, 0.35, -1.92);
    rwPylon.rotation.x = -0.18;
    reg(rwPylon, new THREE.Vector3(px * 0.4, 0.85, -1.65), 'dark', `SWAN_NECK_PYLON_${pIdx + 1}`, 'T1000G CFRP', 188);
  });

  const rearWingMain = createPartMesh(createExtrudedChamferBox(1.48, 0.055, 0.34, 0.015), 0.26);
  rearWingMain.position.set(0, 0.56, -1.96);
  rearWingMain.rotation.x = 0.2;
  reg(rearWingMain, new THREE.Vector3(0, 1.0, -1.65), 'dark', 'REAR_WING_MAINPLANE', 'High-Load CFRP', 214);

  const drsFlap = createPartMesh(createExtrudedChamferBox(1.44, 0.045, 0.22, 0.01), 0.3);
  drsFlap.position.set(0, 0.7, -2.08);
  drsFlap.rotation.x = 0.4;
  reg(drsFlap, new THREE.Vector3(0, 1.28, -1.8), 'accent', 'DRS_ACTIVE_FLAP', 'Carbon Actuator', 196);

  [-0.75, 0.75].forEach((rx, i) => {
    const rep = createPartMesh(createExtrudedChamferBox(0.04, 0.56, 0.48, 0.01), 0.2);
    rep.position.set(rx, 0.44, -1.98);
    reg(rep, new THREE.Vector3(rx * 0.5, 0.9, -1.65), 'secondary', `RW_ENDPLATE_${i === 0 ? 'L' : 'R'}`, 'CFRP', 124);
  });

  const exhaust = createPartMesh(new THREE.CylinderGeometry(0.065, 0.075, 0.32, 18), 0.32);
  exhaust.rotation.x = Math.PI / 2;
  exhaust.position.set(0, 0.02, -1.96);
  reg(exhaust, new THREE.Vector3(0, 0.1, -1.9), 'steel', 'INCONEL_EXHAUST_PIPE', 'Inconel 625', 240);

  const rainLightMat = new THREE.MeshStandardMaterial({
    color: 0xef4444,
    emissive: 0xef4444,
    emissiveIntensity: 1.2,
  });
  const rainLight = new THREE.Mesh(new THREE.BoxGeometry(0.11, 0.11, 0.08), rainLightMat);
  rainLight.position.set(0, -0.1, -2.04);
  reg(rainLight, new THREE.Vector3(0, 0, -1.9), 'dark', 'FIA_RAIN_ERS_LIGHT', 'LED Array', 20);

  // 7. Rounded 18-Inch Pirelli Slicks + Brake Calipers + Over-Wheel Deflectors + V-Wishbones
  const wheelSpinners: THREE.Group[] = [];
  const frontSteerPivots: THREE.Group[] = [];

  const wheelDefs = [
    { name: 'FL', x: 0.98, z: 1.56, front: true, width: 0.38, radius: 0.38 },
    { name: 'FR', x: -0.98, z: 1.56, front: true, width: 0.38, radius: 0.38 },
    { name: 'RL', x: 1.04, z: -1.46, front: false, width: 0.46, radius: 0.41 },
    { name: 'RR', x: -1.04, z: -1.46, front: false, width: 0.46, radius: 0.41 },
  ];

  wheelDefs.forEach((wd) => {
    const steerPivot = new THREE.Group();
    steerPivot.position.set(wd.x, -0.02, wd.z);

    const spinGroup = new THREE.Group();

    // Sculpted Lathe Tire Profile with rounded shoulders (far more realistic than flat cylinder!)
    const hw = wd.width * 0.5;
    const r = wd.radius;
    const tirePts = [
      new THREE.Vector2(r * 0.58, -hw * 0.92),
      new THREE.Vector2(r * 0.92, -hw),
      new THREE.Vector2(r, -hw * 0.72),
      new THREE.Vector2(r, hw * 0.72),
      new THREE.Vector2(r * 0.92, hw),
      new THREE.Vector2(r * 0.58, hw * 0.92),
    ];
    const tireGeo = new THREE.LatheGeometry(tirePts, 32);
    tireGeo.rotateZ(Math.PI / 2);
    const tire = createPartMesh(tireGeo, 0.16);
    spinGroup.add(tire);

    // Forged Alloy Rim Drum + 5-Spoke Star
    const rimGeo = new THREE.CylinderGeometry(r * 0.6, r * 0.6, wd.width * 0.85, 22);
    rimGeo.rotateZ(Math.PI / 2);
    spinGroup.add(createPartMesh(rimGeo, 0.22));

    for (let sp = 0; sp < 5; sp++) {
      const spAng = (sp / 5) * Math.PI * 2;
      const spoke = createPartMesh(new THREE.BoxGeometry(0.04, r * 1.12, 0.045), 0.25);
      spoke.position.x = wd.x > 0 ? hw * 0.76 : -hw * 0.76;
      spoke.rotation.x = spAng;
      spinGroup.add(spoke);
    }

    // Pirelli Soft-Compound Red Sidewall Ring
    const stripeGeo = new THREE.TorusGeometry(r * 0.78, 0.016, 8, 32);
    stripeGeo.rotateY(Math.PI / 2);
    const stripeMat = new THREE.MeshStandardMaterial({
      color: 0xdc2626,
      emissive: 0xdc2626,
      emissiveIntensity: 0.25,
      roughness: 0.35,
    });
    const stripe = new THREE.Mesh(stripeGeo, stripeMat);
    stripe.position.x = wd.x > 0 ? hw * 0.94 : -hw * 0.94;
    spinGroup.add(stripe);

    // Glowing Carbon-Ceramic Brake Rotor inside wheel hub!
    const rotorGeo = new THREE.CylinderGeometry(r * 0.48, r * 0.48, 0.05, 24);
    rotorGeo.rotateZ(Math.PI / 2);
    const rotorMat = new THREE.MeshStandardMaterial({
      color: 0xf97316,
      emissive: 0xea580c,
      emissiveIntensity: 0.45,
      metalness: 0.6,
      roughness: 0.3,
    });
    const rotor = new THREE.Mesh(rotorGeo, rotorMat);
    spinGroup.add(rotor);

    steerPivot.add(spinGroup);
    wheelSpinners.push(spinGroup);

    // Over-Wheel Aero Wake Deflector Winglet on Front Tires (Iconic 2026 F1 detail!)
    if (wd.front) {
      frontSteerPivots.push(steerPivot);
      const deflector = createPartMesh(createExtrudedChamferBox(0.04, 0.24, 0.42, 0.008), 0.18);
      deflector.position.set(wd.x > 0 ? -0.24 : 0.24, 0.24, -0.06);
      deflector.rotation.z = wd.x > 0 ? 0.35 : -0.35;
      steerPivot.add(deflector);
    }

    reg(
      steerPivot,
      new THREE.Vector3(Math.sign(wd.x) * 1.15, 0, wd.front ? 0.5 : -0.5),
      'dark',
      `WHEEL_ASSEMBLY_${wd.name}`,
      '18" Forged Mg / Carbon Rotor',
      178
    );

    // V-Shaped Upper & Lower Double Wishbone Suspension + Pushrod
    [-0.16, 0.16].forEach((zArm, aIdx) => {
      const arm = createPartMesh(new THREE.CylinderGeometry(0.02, 0.02, 0.64, 8), 0.28);
      arm.rotation.z = Math.PI / 2;
      arm.rotation.y = aIdx === 0 ? 0.28 * Math.sign(wd.x) : -0.28 * Math.sign(wd.x);
      arm.position.set(wd.x * 0.58, 0.04, wd.z + zArm);
      reg(arm, new THREE.Vector3(Math.sign(wd.x) * 0.5, 0.22, 0), 'steel', `WISHBONE_${wd.name}_${aIdx + 1}`, 'Aero Carbon Strut', 224);
    });
  });

  // Ground Contact Shadow beneath F1 Car
  const f1Shadow = new THREE.Mesh(
    new THREE.PlaneGeometry(2.4, 4.9),
    new THREE.MeshBasicMaterial({
      color: 0x0f172a,
      transparent: true,
      opacity: 0.13,
      depthWrite: false,
    })
  );
  f1Shadow.rotation.x = -Math.PI / 2;
  f1Shadow.position.set(0, -0.44, 0.15);
  simGroup.add(f1Shadow);

  // Live 3D Aerodynamic CFD Downforce Ribbons & Wingtip Vortices
  const cfdCount = 140;
  const cfdPos = new Float32Array(cfdCount * 3);
  const cfdCol = new Float32Array(cfdCount * 3);
  const cfdMeta: { x: number; y: number; z: number; speed: number }[] = [];
  for (let i = 0; i < cfdCount; i++) {
    const x = (Math.random() - 0.5) * 1.95;
    const y = -0.15 + Math.random() * 0.95;
    const z = -3.6 + Math.random() * 6.6;
    cfdMeta.push({ x, y, z, speed: 2.8 + Math.random() * 2.2 });
    cfdPos[i * 3] = x;
    cfdPos[i * 3 + 1] = y;
    cfdPos[i * 3 + 2] = z;
  }
  const f1CfdGeo = new THREE.BufferGeometry();
  f1CfdGeo.setAttribute('position', new THREE.BufferAttribute(cfdPos, 3));
  f1CfdGeo.setAttribute('color', new THREE.BufferAttribute(cfdCol, 3));
  const f1CfdPoints = new THREE.Points(
    f1CfdGeo,
    new THREE.PointsMaterial({ size: 0.068, vertexColors: true, transparent: true, opacity: 0.85 })
  );
  simGroup.add(f1CfdPoints);
  group.add(simGroup);

  group.scale.setScalar(0.86);

  return {
    id: 'f1car',
    label: 'Formula 1 Aero Car',
    domain: 'MOTORSPORT AERO CAD',
    code: 'ASM-F1-2027',
    material: 'T1000G CFRP / TI-6AL-4V',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (
      elapsed: number,
      _explode: number,
      simEnabled: boolean,
      _actionMode?: DogActionMode,
      steerAngle = 0
    ) => {
      simGroup.visible = simEnabled;

      const wheelSpin = elapsed * 16.0;
      wheelSpinners.forEach((ws) => {
        ws.rotation.x = wheelSpin;
      });

      frontSteerPivots.forEach((sp) => {
        sp.rotation.y = THREE.MathUtils.lerp(sp.rotation.y, steerAngle, 0.22);
      });

      drsFlap.rotation.x = 0.36 + Math.sin(elapsed * 3.0) * 0.16;
      rainLightMat.emissiveIntensity = 0.6 + Math.max(0, Math.sin(elapsed * 9.0)) * 1.0;

      if (simEnabled) {
        const pArr = f1CfdGeo.attributes.position.array as Float32Array;
        const cArr = f1CfdGeo.attributes.color.array as Float32Array;
        const c = new THREE.Color();
        for (let i = 0; i < cfdCount; i++) {
          const m = cfdMeta[i];
          m.z -= 0.072 * m.speed;
          if (m.z < -4.0) m.z = 3.0;
          const archY =
            m.z > 1.2
              ? m.y * 0.7
              : m.z > -0.6
                ? m.y + 0.18 * Math.cos(m.z)
                : m.y + (-0.6 - m.z) * 0.18;
          pArr[i * 3] = m.x;
          pArr[i * 3 + 1] = archY;
          pArr[i * 3 + 2] = m.z;

          if (m.z > 0.4) c.setHex(0x0a58ca);
          else if (m.z > -1.4) c.setHex(0x38bdf8);
          else c.setHex(0xdb2777);
          cArr[i * 3] = c.r;
          cArr[i * 3 + 1] = c.g;
          cArr[i * 3 + 2] = c.b;
        }
        f1CfdGeo.attributes.position.needsUpdate = true;
        f1CfdGeo.attributes.color.needsUpdate = true;
      }
    },
  };
}

/**
 * 6. FUTURISTIC HUBLESS AERO SUPERBIKE + PLASMA CORE & ION WAKE
 */
function buildFuturisticSuperbike(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((520 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // 1. Sculpted Razor-Edge Futuristic Hyperbike Monocoque (Slender Spine + Tapered Side Cowlings!)
  const shellProfile = new THREE.Shape();
  shellProfile.moveTo(1.36, 0.14); // Razor shark-nose beak
  shellProfile.quadraticCurveTo(0.95, 0.48, 0.52, 0.62); // Front cowl sweep
  shellProfile.quadraticCurveTo(0.18, 0.68, -0.08, 0.56); // Sculpted tank crest
  shellProfile.quadraticCurveTo(-0.34, 0.4, -0.62, 0.44); // Rider saddle dip
  shellProfile.lineTo(-1.32, 0.68); // Floating cantilever tail spike
  shellProfile.lineTo(-1.14, 0.45);
  shellProfile.quadraticCurveTo(-0.74, 0.28, -0.45, 0.08);
  shellProfile.lineTo(0.45, -0.14); // Aero belly pan keel
  shellProfile.quadraticCurveTo(1.02, -0.06, 1.36, 0.14);
  shellProfile.closePath();

  const shellGeo = new THREE.ExtrudeGeometry(shellProfile, {
    depth: 0.14,
    bevelEnabled: true,
    bevelThickness: 0.055,
    bevelSize: 0.045,
    bevelSegments: 3,
    curveSegments: 24,
  });
  shellGeo.rotateY(-Math.PI / 2);
  shellGeo.translate(0.07, 0, 0);
  const shell = createPartMesh(shellGeo, 0.18);
  reg(shell, new THREE.Vector3(0, 0.5, 0), 'primary', 'MONOCOQUE_AERO_FAIRING', 'Pearl T1000G CFRP', 164);

  // Tapered Aero Shark-Nose Beak & Sculpted Tank-to-Fairing Cheek Panels (gives sleek diamond V-profile!)
  const noseConeGeo = new THREE.ConeGeometry(0.19, 0.86, 20);
  noseConeGeo.rotateX(Math.PI / 2);
  noseConeGeo.scale(0.85, 0.68, 1);
  const noseCone = createPartMesh(noseConeGeo, 0.16);
  noseCone.position.set(0, 0.28, 1.06);
  noseCone.rotation.x = 0.22;
  reg(noseCone, new THREE.Vector3(0, 0.35, 1.45), 'primary', 'SHARK_NOSE_AERO_CONES', 'CFRP Fairing', 142);

  [-1, 1].forEach((side) => {
    const flankGeo = new THREE.SphereGeometry(0.32, 20, 14);
    flankGeo.scale(0.36, 0.68, 1.95);
    const flank = createPartMesh(flankGeo, 0.16);
    flank.position.set(side * 0.14, 0.28, 0.34);
    flank.rotation.y = side * -0.16;
    flank.rotation.x = 0.12;
    reg(flank, new THREE.Vector3(side * 0.55, 0.25, 0.3), 'secondary', `AERO_FLANK_SHROUD_${side < 0 ? 'L' : 'R'}`, 'Pearl CFRP', 118);
  });

  // Lower Carbon Belly Keel & Subframe Spine
  const keelShape = new THREE.Shape();
  keelShape.moveTo(0.86, -0.02);
  keelShape.lineTo(0.48, -0.2);
  keelShape.lineTo(-0.42, -0.18);
  keelShape.lineTo(-0.55, 0.12);
  keelShape.lineTo(0.55, 0.18);
  keelShape.closePath();
  const keelGeo = new THREE.ExtrudeGeometry(keelShape, {
    depth: 0.18,
    bevelEnabled: true,
    bevelThickness: 0.035,
    bevelSize: 0.025,
    bevelSegments: 2,
  });
  keelGeo.rotateY(-Math.PI / 2);
  keelGeo.translate(0.09, 0, 0);
  const keel = createPartMesh(keelGeo, 0.16);
  reg(keel, new THREE.Vector3(0, -0.45, 0), 'dark', 'CARBON_CHASSIS_KEEL', 'Forged Carbon Trellis', 218);

  // Sculpted Alcantara Saddle Pad & Tank Grip
  const saddle = createPartMesh(createExtrudedChamferBox(0.22, 0.07, 0.56, 0.02), 0.18);
  saddle.position.set(0, 0.45, -0.46);
  saddle.rotation.x = 0.24;
  reg(saddle, new THREE.Vector3(0, 0.72, -0.4), 'dark', 'ERGONOMIC_RIDER_SADDLE', 'Alcantara Carbon', 42);

  // Smoked Iridescent Aero Windscreen Canopy
  const screenMat = new THREE.MeshStandardMaterial({
    color: 0x38bdf8,
    emissive: 0x0284c7,
    emissiveIntensity: 0.55,
    metalness: 0.85,
    roughness: 0.08,
    transparent: true,
    opacity: 0.68,
  });
  const screenGeo = new THREE.SphereGeometry(0.24, 20, 14, 0, Math.PI * 2, 0, Math.PI * 0.55);
  screenGeo.scale(0.82, 0.75, 1.85);
  const windscreen = new THREE.Mesh(screenGeo, screenMat);
  windscreen.position.set(0, 0.56, 0.58);
  windscreen.rotation.x = 0.48;
  windscreen.userData.__preserveMat = true;
  reg(windscreen, new THREE.Vector3(0, 1.05, 0.55), 'accent', 'AERO_HUD_CANOPY', 'AR Polycarbonate', 28);

  // Exposed Quantum-Plasma Hydrogen Core Reactor in Chassis Center
  const reactorMat = new THREE.MeshStandardMaterial({
    color: 0x38bdf8,
    emissive: 0x0ea5e9,
    emissiveIntensity: 1.85,
    roughness: 0.15,
    metalness: 0.35,
  });
  const reactorCore = new THREE.Mesh(new THREE.CylinderGeometry(0.14, 0.14, 0.34, 24), reactorMat);
  reactorCore.rotation.z = Math.PI / 2;
  reactorCore.position.set(0, 0.06, 0.06);
  reactorCore.userData.__preserveMat = true;
  reg(reactorCore, new THREE.Vector3(0, -0.1, 0), 'accent', 'QUANTUM_ION_CORE', 'Cryo-Plasma Cell', 195);

  [-0.18, 0.18].forEach((cx, cIdx) => {
    const ringCage = createPartMesh(new THREE.TorusGeometry(0.16, 0.022, 10, 28), 0.2);
    ringCage.rotation.y = Math.PI / 2;
    ringCage.position.set(cx, 0.06, 0.06);
    reg(ringCage, new THREE.Vector3(cx * 1.8, 0, 0), 'gold', `REACTOR_SHIELD_RING_${cIdx + 1}`, 'Ti-6Al-4V Coil', 152);
  });

  // 2. Predator Cyan LED Blade Headlights, Laser Taillight & Aero Winglets
  const bladeMat = new THREE.MeshStandardMaterial({
    color: 0xe0f2fe,
    emissive: 0x38bdf8,
    emissiveIntensity: 2.2,
  });
  [-1, 1].forEach((side) => {
    const headlight = new THREE.Mesh(new THREE.BoxGeometry(0.12, 0.028, 0.24), bladeMat);
    headlight.position.set(side * 0.11, 0.28, 1.24);
    headlight.rotation.y = side * -0.38;
    headlight.rotation.z = side * 0.24;
    headlight.userData.__preserveMat = true;
    reg(headlight, new THREE.Vector3(side * 0.35, 0.25, 1.35), 'accent', `BLADE_LED_${side < 0 ? 'L' : 'R'}`, 'Laser Optic', 16);

    // Swept Biplane MotoGP Carbon Aero Winglets
    const winglet = createPartMesh(createExtrudedChamferBox(0.32, 0.026, 0.22, 0.008), 0.2);
    winglet.position.set(side * 0.3, 0.31, 0.78);
    winglet.rotation.z = side * -0.2;
    winglet.rotation.y = side * -0.34;
    reg(winglet, new THREE.Vector3(side * 0.85, 0.4, 0.7), 'secondary', `AERO_WINGLET_UPPER_${side < 0 ? 'L' : 'R'}`, 'High-Load CFRP', 138);

    const wingletLower = createPartMesh(createExtrudedChamferBox(0.24, 0.022, 0.16, 0.006), 0.2);
    wingletLower.position.set(side * 0.26, 0.18, 0.72);
    wingletLower.rotation.z = side * -0.12;
    wingletLower.rotation.y = side * -0.28;
    reg(wingletLower, new THREE.Vector3(side * 0.75, 0.15, 0.65), 'dark', `AERO_WINGLET_LOWER_${side < 0 ? 'L' : 'R'}`, 'High-Load CFRP', 124);
  });

  const tailLaserMat = new THREE.MeshStandardMaterial({
    color: 0xf43f5e,
    emissive: 0xf43f5e,
    emissiveIntensity: 2.0,
  });
  const tailLaser = new THREE.Mesh(new THREE.BoxGeometry(0.18, 0.032, 0.14), tailLaserMat);
  tailLaser.position.set(0, 0.63, -1.26);
  tailLaser.rotation.x = 0.25;
  tailLaser.userData.__preserveMat = true;
  reg(tailLaser, new THREE.Vector3(0, 0.75, -1.35), 'dark', 'LASER_TAIL_STRIP', 'OLED Strip', 14);

  // Twin Ion Exhaust Thrusters under Tail Cowl
  [-0.1, 0.1].forEach((tx, tIdx) => {
    const thruster = createPartMesh(new THREE.CylinderGeometry(0.052, 0.068, 0.32, 18), 0.26);
    thruster.rotation.x = Math.PI / 2 + 0.18;
    thruster.position.set(tx, 0.36, -0.98);
    reg(thruster, new THREE.Vector3(tx * 1.5, 0.3, -1.2), 'steel', `ION_THRUSTER_POD_${tIdx + 1}`, 'Inconel 718', 228);
  });

  // 3. Correctly Raked Inverted USD Front Forks (Steering Head -> Front Hubless Axle!) & Clip-On Bars
  const frontSteerGroup = new THREE.Group();
  [-0.15, 0.15].forEach((fx, fIdx) => {
    const forkTube = createPartMesh(new THREE.CylinderGeometry(0.034, 0.026, 0.86, 16), 0.2);
    forkTube.position.set(fx, 0.2, 0.94);
    forkTube.rotation.x = -0.58;
    reg(forkTube, new THREE.Vector3(fx * 1.5, 0.45, 0.9), 'gold', `USD_FORK_LEG_${fIdx + 1}`, 'TiN Coated Alloy', 246);

    const clipOn = createPartMesh(new THREE.CylinderGeometry(0.02, 0.02, 0.3, 12), 0.15);
    clipOn.rotation.z = Math.PI / 2 - Math.sign(fx) * 0.18;
    clipOn.rotation.y = Math.sign(fx) * 0.32;
    clipOn.position.set(fx * 1.55, 0.56, 0.5);
    frontSteerGroup.add(clipOn);
  });
  reg(frontSteerGroup, new THREE.Vector3(0, 0.85, 0.55), 'dark', 'CLIPON_AERO_BARS', 'Billet Aluminum', 110);

  // Single-Sided Cantilever Swingarm & Rear Coil Shock
  const swingarm = createPartMesh(createExtrudedChamferBox(0.11, 0.15, 0.92, 0.02), 0.2);
  swingarm.position.set(-0.22, -0.05, -0.76);
  swingarm.rotation.x = -0.14;
  reg(swingarm, new THREE.Vector3(-0.45, -0.15, -0.8), 'steel', 'CANTILEVER_SWINGARM', 'Forged Mg Alloy', 262);

  // 4. Staggered Hubless Orbital Mag-Lev Wheels (See-Through Open Rim Center + Glowing Stator!)
  const wheelSpinners: THREE.Group[] = [];
  const wheelSpecs = [
    { name: 'FRONT', z: 1.18, radius: 0.46, width: 0.24 },
    { name: 'REAR', z: -1.17, radius: 0.49, width: 0.36 },
  ];

  wheelSpecs.forEach((ws) => {
    const wheelPivot = new THREE.Group();
    wheelPivot.position.set(0, -0.12, ws.z);

    const spinGroup = new THREE.Group();
    const hw = ws.width * 0.5;
    const r = ws.radius;

    // Hollow Open-Center Futuristic Tire Profile via LatheGeometry (Inner bore r * 0.68 -> True Hubless!)
    const tirePts = [
      new THREE.Vector2(r * 0.68, -hw * 0.84),
      new THREE.Vector2(r * 0.88, -hw),
      new THREE.Vector2(r, -hw * 0.65),
      new THREE.Vector2(r, hw * 0.65),
      new THREE.Vector2(r * 0.88, hw),
      new THREE.Vector2(r * 0.68, hw * 0.84),
      new THREE.Vector2(r * 0.68, -hw * 0.84),
    ];
    const tireGeo = new THREE.LatheGeometry(tirePts, 36);
    tireGeo.rotateZ(Math.PI / 2);
    spinGroup.add(createPartMesh(tireGeo, 0.15));

    // Glowing Futuristic Mag-Lev Sidewall Energy Rings (Both Sides!)
    [-hw * 0.9, hw * 0.9].forEach((sideX) => {
      const energyRingGeo = new THREE.TorusGeometry(r * 0.72, 0.024, 10, 36);
      energyRingGeo.rotateY(Math.PI / 2);
      const energyRing = new THREE.Mesh(energyRingGeo, bladeMat);
      energyRing.position.x = sideX;
      energyRing.userData.__preserveMat = true;
      spinGroup.add(energyRing);
    });

    // 6 Rotating Internal Turbine Fins inside the Hubless Stator Ring so spin is dramatic!
    for (let b = 0; b < 6; b++) {
      const ang = (b / 6) * Math.PI * 2;
      const fin = createPartMesh(new THREE.BoxGeometry(ws.width * 0.72, 0.032, 0.07), 0.25);
      fin.position.set(0, Math.sin(ang) * r * 0.71, Math.cos(ang) * r * 0.71);
      fin.rotation.x = ang;
      spinGroup.add(fin);
    }

    wheelPivot.add(spinGroup);
    wheelSpinners.push(spinGroup);

    // Fixed Orbital Outer Stator Mount + Caliper Bracket
    const statorBracket = createPartMesh(new THREE.TorusGeometry(r * 0.65, 0.02, 8, 28, Math.PI * 0.65), 0.22);
    statorBracket.rotation.y = Math.PI / 2;
    statorBracket.rotation.x = ws.z > 0 ? 0.45 : -2.4;
    wheelPivot.add(statorBracket);

    reg(
      wheelPivot,
      new THREE.Vector3(0, -0.22, ws.z > 0 ? 0.65 : -0.65),
      'dark',
      `HUBLESS_WHEEL_${ws.name}`,
      'Mag-Lev Orbital Slick',
      184
    );
  });

  // 5. Dual Holographic Telemetry Ground Rings & 160 High-Speed Ion Slipstream Particles
  const holoRing = new THREE.Mesh(
    new THREE.RingGeometry(0.75, 0.92, 48),
    new THREE.MeshBasicMaterial({
      color: 0x38bdf8,
      transparent: true,
      opacity: 0.38,
      side: THREE.DoubleSide,
      depthWrite: false,
    })
  );
  holoRing.rotation.x = -Math.PI / 2;
  holoRing.position.set(0, -0.59, 0);
  simGroup.add(holoRing);

  const innerHoloRing = new THREE.Mesh(
    new THREE.RingGeometry(0.42, 0.48, 48),
    new THREE.MeshBasicMaterial({
      color: 0x93c5fd,
      transparent: true,
      opacity: 0.28,
      side: THREE.DoubleSide,
      depthWrite: false,
    })
  );
  innerHoloRing.rotation.x = -Math.PI / 2;
  innerHoloRing.position.set(0, -0.585, 0);
  simGroup.add(innerHoloRing);

  const ionCount = 160;
  const ionPos = new Float32Array(ionCount * 3);
  const ionCol = new Float32Array(ionCount * 3);
  const ionMeta: { x: number; y: number; z: number; speed: number }[] = [];
  for (let i = 0; i < ionCount; i++) {
    const x = (Math.random() - 0.5) * 0.95;
    const y = -0.35 + Math.random() * 1.1;
    const z = -3.4 + Math.random() * 5.0;
    ionMeta.push({ x, y, z, speed: 3.0 + Math.random() * 2.5 });
    ionPos[i * 3] = x;
    ionPos[i * 3 + 1] = y;
    ionPos[i * 3 + 2] = z;
  }
  const ionGeo = new THREE.BufferGeometry();
  ionGeo.setAttribute('position', new THREE.BufferAttribute(ionPos, 3));
  ionGeo.setAttribute('color', new THREE.BufferAttribute(ionCol, 3));
  const ionPoints = new THREE.Points(
    ionGeo,
    new THREE.PointsMaterial({ size: 0.065, vertexColors: true, transparent: true, opacity: 0.88 })
  );
  simGroup.add(ionPoints);
  group.add(simGroup);

  group.scale.setScalar(1.02);

  return {
    id: 'superbike',
    label: 'Futuristic Hyperbike',
    domain: 'QUANTUM AERO MOBILITY',
    code: 'ASM-MOTO-2030',
    material: 'PEARL CFRP / MAG-LEV TITANIUM',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (elapsed: number, _explode: number, simEnabled: boolean) => {
      simGroup.visible = simEnabled;

      const wheelSpin = elapsed * 18.5;
      wheelSpinners.forEach((ws) => {
        ws.rotation.x = wheelSpin;
      });

      const pulse = 1.15 + Math.sin(elapsed * 5.2) * 0.45;
      reactorMat.emissiveIntensity = pulse;
      bladeMat.emissiveIntensity = 1.5 + Math.sin(elapsed * 3.8) * 0.35;
      holoRing.scale.setScalar(0.95 + Math.sin(elapsed * 3.2) * 0.06);

      if (simEnabled) {
        const pArr = ionGeo.attributes.position.array as Float32Array;
        const cArr = ionGeo.attributes.color.array as Float32Array;
        const c = new THREE.Color();
        for (let i = 0; i < ionCount; i++) {
          const m = ionMeta[i];
          m.z -= 0.08 * m.speed;
          if (m.z < -3.6) m.z = 1.6;
          const waveY = m.y + Math.sin(elapsed * 4 + m.z * 1.4) * 0.06;
          pArr[i * 3] = m.x;
          pArr[i * 3 + 1] = waveY;
          pArr[i * 3 + 2] = m.z;

          if (m.z > 0.2) c.setHex(0x38bdf8);
          else if (m.z > -1.3) c.setHex(0x818cf8);
          else c.setHex(0xf43f5e);
          cArr[i * 3] = c.r;
          cArr[i * 3 + 1] = c.g;
          cArr[i * 3 + 2] = c.b;
        }
        ionGeo.attributes.position.needsUpdate = true;
        ionGeo.attributes.color.needsUpdate = true;
      }
    },
  };
}

/**
 * 7. PRECISION 6-AXIS CAD ROBOTIC WORKCELL + LEVITATING 3-AXIS GYROSCOPE & LASER SCANNER
 */
function buildRobotWorkcell(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((460 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // --- LEFT SIDE: ARTICULATED 6-AXIS PRECISION ROBOTIC ARM ---
  const armAnchor = new THREE.Group();
  armAnchor.position.set(-1.55, -0.95, 0);

  // Heavy Bolted Industrial Flange Base Pedestal (J0)
  const basePlate = createPartMesh(new THREE.CylinderGeometry(0.68, 0.78, 0.18, 12), 0.16);
  basePlate.position.y = 0.09;
  armAnchor.add(basePlate);

  const pedCollar = createPartMesh(new THREE.CylinderGeometry(0.46, 0.56, 0.24, 24), 0.18);
  pedCollar.position.y = 0.28;
  armAnchor.add(pedCollar);

  // J1 Rotary Turret Waist
  const j1Turret = new THREE.Group();
  j1Turret.position.set(0, 0.4, 0);

  const turretHousing = createPartMesh(createExtrudedChamferBox(0.66, 0.42, 0.62, 0.06), 0.2);
  turretHousing.position.y = 0.18;
  j1Turret.add(turretHousing);

  [-0.36, 0.36].forEach((cz) => {
    const cap = createPartMesh(new THREE.CylinderGeometry(0.22, 0.22, 0.09, 20), 0.18);
    cap.rotation.x = Math.PI / 2;
    cap.position.set(0, 0.26, cz);
    j1Turret.add(cap);
  });

  // J2 Shoulder Pitch Pivot + Twin-Strut Heavy Forged Lower Boom
  const j2Shoulder = new THREE.Group();
  j2Shoulder.position.set(0, 0.28, 0);

  const shoulderDrum = createPartMesh(new THREE.CylinderGeometry(0.24, 0.24, 0.72, 24), 0.22);
  shoulderDrum.rotation.x = Math.PI / 2;
  j2Shoulder.add(shoulderDrum);

  const boomBody = createPartMesh(createExtrudedChamferBox(0.32, 1.38, 0.36, 0.05), 0.22);
  boomBody.position.set(0, 0.72, 0);
  j2Shoulder.add(boomBody);

  // External Hydraulic Counterbalance Piston beside Boom
  const piston = createPartMesh(new THREE.CylinderGeometry(0.055, 0.068, 0.96, 14), 0.2);
  piston.position.set(-0.24, 0.54, 0);
  piston.rotation.z = -0.14;
  j2Shoulder.add(piston);

  // J3 Elbow Joint + Cantilever Offset Forearm
  const j3Elbow = new THREE.Group();
  j3Elbow.position.set(0, 1.4, 0);

  const elbowPod = createPartMesh(new THREE.CylinderGeometry(0.2, 0.2, 0.56, 22), 0.24);
  elbowPod.rotation.x = Math.PI / 2;
  j3Elbow.add(elbowPod);

  const elbowHousing = createPartMesh(createExtrudedChamferBox(0.34, 0.32, 0.44, 0.04), 0.2);
  elbowHousing.position.set(0.06, 0.08, 0);
  j3Elbow.add(elbowHousing);

  const forearm = createPartMesh(new THREE.CylinderGeometry(0.11, 0.15, 1.18, 20), 0.2);
  forearm.position.set(0, 0.64, 0);
  j3Elbow.add(forearm);

  // J4/J5 Spherical Wrist + Optical LiDAR Laser Emitter & Triple Precision Gripper Claws
  const j4Wrist = new THREE.Group();
  j4Wrist.position.set(0, 1.24, 0);

  const wristSphere = createPartMesh(new THREE.SphereGeometry(0.15, 20, 18), 0.2);
  j4Wrist.add(wristSphere);

  const headCollar = createPartMesh(new THREE.CylinderGeometry(0.12, 0.14, 0.18, 18), 0.22);
  headCollar.position.y = 0.14;
  j4Wrist.add(headCollar);

  for (let g = 0; g < 3; g++) {
    const ang = (g / 3) * Math.PI * 2;
    const clawPivot = new THREE.Group();
    clawPivot.rotation.y = ang;
    const finger = createPartMesh(createExtrudedChamferBox(0.036, 0.22, 0.05, 0.008), 0.24);
    finger.position.set(0.11, 0.26, 0);
    finger.rotation.z = -0.22;
    clawPivot.add(finger);
    j4Wrist.add(clawPivot);
  }

  // Live Glowing Cyan Laser Emitter Lens + Volumetric Scan Cone
  const laserMat = new THREE.MeshStandardMaterial({
    color: 0xe0f2fe,
    emissive: 0x38bdf8,
    emissiveIntensity: 2.1,
  });
  const emitterLens = new THREE.Mesh(new THREE.CylinderGeometry(0.055, 0.055, 0.06, 16), laserMat);
  emitterLens.position.y = 0.23;
  emitterLens.userData.__preserveMat = true;
  j4Wrist.add(emitterLens);

  const scanConeMat = new THREE.MeshBasicMaterial({
    color: 0x38bdf8,
    transparent: true,
    opacity: 0.22,
    side: THREE.DoubleSide,
    depthWrite: false,
  });
  const scanConeGeo = new THREE.ConeGeometry(0.36, 1.35, 24, 1, true);
  const scanCone = new THREE.Mesh(scanConeGeo, scanConeMat);
  scanCone.rotation.z = Math.PI;
  scanCone.position.set(0, 0.9, 0);
  scanCone.userData.__preserveMat = true;
  j4Wrist.add(scanCone);

  j3Elbow.add(j4Wrist);
  j2Shoulder.add(j3Elbow);
  j1Turret.add(j2Shoulder);
  armAnchor.add(j1Turret);
  reg(armAnchor, new THREE.Vector3(-0.85, 0, 0), 'secondary', 'SIX_AXIS_ROBOT_CELL', '6061-T6 / Ti-6Al-4V', 186);

  // --- RIGHT SIDE: ANTI-GRAVITY PAD + LEVITATING 3-AXIS TITANIUM GYROSCOPE CORE ---
  const magPadGroup = new THREE.Group();
  magPadGroup.position.set(1.35, -0.95, 0);

  const magBase = createPartMesh(new THREE.CylinderGeometry(0.72, 0.85, 0.14, 32), 0.16);
  magBase.position.y = 0.07;
  magPadGroup.add(magBase);

  const magCoilMat = new THREE.MeshStandardMaterial({
    color: 0x38bdf8,
    emissive: 0x0284c7,
    emissiveIntensity: 1.5,
  });
  const magCoil = new THREE.Mesh(new THREE.TorusGeometry(0.54, 0.032, 12, 36), magCoilMat);
  magCoil.rotation.x = Math.PI / 2;
  magCoil.position.y = 0.16;
  magCoil.userData.__preserveMat = true;
  magPadGroup.add(magCoil);
  reg(magPadGroup, new THREE.Vector3(0.85, -0.4, 0), 'dark', 'MAGLEV_EMITTER_PAD', 'Superconducting Coil', 112);

  const gyroCenter = new THREE.Group();
  gyroCenter.position.set(1.35, 0.12, 0);

  const gyroOuter = createPartMesh(new THREE.TorusGeometry(0.76, 0.048, 16, 48), 0.22);
  const gyroMid = createPartMesh(new THREE.TorusGeometry(0.56, 0.042, 14, 42), 0.24);
  const gyroInner = createPartMesh(new THREE.TorusGeometry(0.38, 0.034, 12, 36), 0.26);

  const coreMat = new THREE.MeshStandardMaterial({
    color: 0xe0f2fe,
    emissive: 0x0ea5e9,
    emissiveIntensity: 1.85,
    metalness: 0.35,
    roughness: 0.15,
  });
  const gyroQuantumCore = new THREE.Mesh(new THREE.OctahedronGeometry(0.22, 1), coreMat);
  gyroQuantumCore.userData.__preserveMat = true;

  gyroCenter.add(gyroOuter);
  gyroCenter.add(gyroMid);
  gyroCenter.add(gyroInner);
  gyroCenter.add(gyroQuantumCore);
  reg(gyroCenter, new THREE.Vector3(0.85, 0.45, 0), 'gold', 'TRIAXIAL_GYRO_CORE', 'Ti-6Al-4V / Cryo-Core', 148);

  // Rising Magnetic Field Holographic Halo Rings & 130 Telemetry Spark Particles
  const holoWave = new THREE.Mesh(
    new THREE.RingGeometry(0.62, 0.72, 48),
    new THREE.MeshBasicMaterial({
      color: 0x38bdf8,
      transparent: true,
      opacity: 0.35,
      side: THREE.DoubleSide,
      depthWrite: false,
    })
  );
  holoWave.rotation.x = -Math.PI / 2;
  holoWave.position.set(1.35, -0.65, 0);
  simGroup.add(holoWave);

  const sparkCount = 130;
  const sparkPos = new Float32Array(sparkCount * 3);
  const sparkCol = new Float32Array(sparkCount * 3);
  const sparkMeta: { ang: number; rad: number; y: number; speed: number }[] = [];
  for (let i = 0; i < sparkCount; i++) {
    const ang = Math.random() * Math.PI * 2;
    const rad = 0.2 + Math.random() * 0.95;
    const y = -0.85 + Math.random() * 1.9;
    sparkMeta.push({ ang, rad, y, speed: 0.8 + Math.random() * 1.4 });
    sparkPos[i * 3] = 1.35 + Math.cos(ang) * rad;
    sparkPos[i * 3 + 1] = y;
    sparkPos[i * 3 + 2] = Math.sin(ang) * rad;
  }
  const sparkGeo = new THREE.BufferGeometry();
  sparkGeo.setAttribute('position', new THREE.BufferAttribute(sparkPos, 3));
  sparkGeo.setAttribute('color', new THREE.BufferAttribute(sparkCol, 3));
  const sparkPoints = new THREE.Points(
    sparkGeo,
    new THREE.PointsMaterial({ size: 0.068, vertexColors: true, transparent: true, opacity: 0.88 })
  );
  simGroup.add(sparkPoints);
  group.add(simGroup);

  group.scale.setScalar(0.92);

  return {
    id: 'robotarm',
    label: '6-Axis CAD Workcell',
    domain: 'ROBOTICS & KINEMATICS',
    code: 'ASM-KUKA-6X',
    material: 'TI-6AL-4V / AL-6061',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (elapsed: number, _explode: number, simEnabled: boolean) => {
      simGroup.visible = simEnabled;

      // Smooth 6-Axis Kinematic Inspection Sweeps around the Levitating Gyroscope
      j1Turret.rotation.y = Math.sin(elapsed * 0.85) * 0.34;
      j2Shoulder.rotation.z = -0.34 + Math.sin(elapsed * 1.1) * 0.16;
      j3Elbow.rotation.z = -1.12 + Math.cos(elapsed * 1.1) * 0.22;
      j4Wrist.rotation.z = -0.58 + Math.sin(elapsed * 1.7) * 0.16;
      j4Wrist.rotation.y = elapsed * 1.2;

      // Counter-Rotating Tri-Axial Gyroscope & Levitation Hover
      gyroCenter.position.y = 0.14 + Math.sin(elapsed * 2.2) * 0.14;
      gyroOuter.rotation.x = elapsed * 0.9;
      gyroOuter.rotation.y = elapsed * 0.45;
      gyroMid.rotation.y = -elapsed * 1.4;
      gyroMid.rotation.z = elapsed * 0.65;
      gyroInner.rotation.x = elapsed * 2.1;
      gyroInner.rotation.z = -elapsed * 1.2;
      gyroQuantumCore.rotation.y = elapsed * 2.6;
      gyroQuantumCore.rotation.x = elapsed * 1.7;

      const pulse = 1.4 + Math.sin(elapsed * 4.5) * 0.45;
      coreMat.emissiveIntensity = pulse;
      laserMat.emissiveIntensity = 1.6 + Math.sin(elapsed * 7.0) * 0.5;
      scanConeMat.opacity = 0.16 + Math.max(0, Math.sin(elapsed * 5.0)) * 0.14;

      const waveProgress = (elapsed * 0.75) % 1;
      holoWave.position.y = -0.78 + waveProgress * 0.95;
      holoWave.scale.setScalar(0.85 + Math.sin(waveProgress * Math.PI) * 0.35);

      if (simEnabled) {
        const pArr = sparkGeo.attributes.position.array as Float32Array;
        const cArr = sparkGeo.attributes.color.array as Float32Array;
        const c = new THREE.Color();
        for (let i = 0; i < sparkCount; i++) {
          const m = sparkMeta[i];
          m.ang += 0.025 * m.speed;
          m.y += 0.015 * m.speed;
          if (m.y > 1.1) m.y = -0.82;
          const swirlRad = m.rad * (0.75 + 0.25 * Math.sin(m.y * 2.5));
          pArr[i * 3] = 1.35 + Math.cos(m.ang) * swirlRad;
          pArr[i * 3 + 1] = m.y;
          pArr[i * 3 + 2] = Math.sin(m.ang) * swirlRad;

          if (m.y < -0.2) c.setHex(0x0284c7);
          else if (m.y < 0.45) c.setHex(0x38bdf8);
          else c.setHex(0xd97706);
          cArr[i * 3] = c.r;
          cArr[i * 3 + 1] = c.g;
          cArr[i * 3 + 2] = c.b;
        }
        sparkGeo.attributes.position.needsUpdate = true;
        sparkGeo.attributes.color.needsUpdate = true;
      }
    },
  };
}

/**
 * 8. HIGH-DETAILED 3D AEROSPACE SUPERSONIC / COMMERCIAL CAD AEROPLANE + WINGTIP VORTICES
 */
function buildHighDetailAeroplane(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((490 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // 1. Sculpted Lathe Area-Ruled Fuselage + Radome Nose Cone + APU Tailcone (+Z Forward!)
  const fuselagePts = [
    new THREE.Vector2(0.005, 2.95), // Pitot / Radome tip
    new THREE.Vector2(0.14, 2.68),
    new THREE.Vector2(0.3, 2.25),
    new THREE.Vector2(0.41, 1.65),
    new THREE.Vector2(0.45, 0.9),
    new THREE.Vector2(0.45, -0.85),
    new THREE.Vector2(0.38, -1.65),
    new THREE.Vector2(0.24, -2.35),
    new THREE.Vector2(0.06, -2.92), // APU Exhaust Tailcone
    new THREE.Vector2(0.005, -2.96),
  ];
  const fuselageGeo = new THREE.LatheGeometry(fuselagePts, 40);
  fuselageGeo.rotateX(Math.PI / 2);
  fuselageGeo.scale(0.96, 1.06, 1.0);
  const fuselage = createPartMesh(fuselageGeo, 0.16);
  reg(fuselage, new THREE.Vector3(0, 0, 0), 'primary', 'MONOCOQUE_FUSELAGE_CELL', 'Al-Li 2099 / CFRP', 162);

  // Dark Nose Weather Radome Tip + Dorsal Avionics Fairing Spine
  const radomeGeo = new THREE.LatheGeometry(
    [
      new THREE.Vector2(0.004, 2.97),
      new THREE.Vector2(0.145, 2.68),
      new THREE.Vector2(0.22, 2.48),
      new THREE.Vector2(0.004, 2.48),
    ],
    28
  );
  radomeGeo.rotateX(Math.PI / 2);
  const radome = createPartMesh(radomeGeo, 0.12);
  reg(radome, new THREE.Vector3(0, 0, 1.25), 'dark', 'COMPOSITE_RADOME_CONE', 'Quartz-Epoxy Composite', 54);

  const spineFairing = createPartMesh(createExtrudedChamferBox(0.16, 0.12, 3.1, 0.04), 0.16);
  spineFairing.position.set(0, 0.45, -0.25);
  reg(spineFairing, new THREE.Vector3(0, 0.85, 0), 'secondary', 'DORSAL_AVIONICS_SPINE', 'CFRP Fairing', 68);

  // Flush Iridium-Tinted Flight Deck Windscreen Canopy + Illuminated Cabin Window Strip
  const canopyMat = new THREE.MeshStandardMaterial({
    color: 0x0ea5e9,
    emissive: 0x0284c7,
    emissiveIntensity: 0.48,
    metalness: 0.9,
    roughness: 0.08,
    transparent: true,
    opacity: 0.82,
  });
  const canopyGeo = new THREE.SphereGeometry(0.32, 24, 16, 0, Math.PI * 2, 0, Math.PI * 0.55);
  canopyGeo.scale(0.96, 0.72, 1.78);
  const canopy = new THREE.Mesh(canopyGeo, canopyMat);
  canopy.position.set(0, 0.25, 2.02);
  canopy.rotation.x = 0.22;
  canopy.userData.__preserveMat = true;
  reg(canopy, new THREE.Vector3(0, 0.95, 0.85), 'accent', 'FLIGHT_DECK_CANOPY', 'Laminated Acrylic', 42);

  // Belly Wing-Body Karman Fairing + VHF Antennas + Pulsing Belly Anti-Collision Beacon
  const bellyFairing = createPartMesh(createExtrudedChamferBox(0.94, 0.26, 2.05, 0.09), 0.16);
  bellyFairing.position.set(0, -0.34, 0.05);
  reg(bellyFairing, new THREE.Vector3(0, -0.85, 0), 'secondary', 'WING_BODY_KARMAN_FAIRING', 'Kevlar Honeycomb', 92);

  const beaconMat = new THREE.MeshStandardMaterial({
    color: 0xef4444,
    emissive: 0xef4444,
    emissiveIntensity: 1.9,
  });
  const bellyBeacon = new THREE.Mesh(new THREE.SphereGeometry(0.055, 12, 12), beaconMat);
  bellyBeacon.position.set(0, -0.49, 0.45);
  bellyBeacon.userData.__preserveMat = true;
  reg(bellyBeacon, new THREE.Vector3(0, -1.0, 0.2), 'dark', 'ANTICOLLISION_STROBE', 'High-Intensity LED', 12);

  // Side Passenger Porhole Windows (Preserved Reflective Strip along Port & Starboard Flanks)
  const cabinWinMat = new THREE.MeshStandardMaterial({
    color: 0xbae6fd,
    emissive: 0x38bdf8,
    emissiveIntensity: 0.55,
    metalness: 0.7,
    roughness: 0.15,
  });
  [-1, 1].forEach((side) => {
    for (let w = 0; w < 10; w++) {
      const win = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.075, 0.11), cabinWinMat);
      win.position.set(side * 0.435, 0.09, 1.32 - w * 0.29);
      win.userData.__preserveMat = true;
      group.add(win);
    }
  });

  // 2. Swept Supercritical Aerofoil Main Wings + Flap Track Canoes + Blended Winglets + Nav Strobes
  const navRedMat = new THREE.MeshStandardMaterial({
    color: 0xef4444,
    emissive: 0xef4444,
    emissiveIntensity: 2.0,
  });
  const navGreenMat = new THREE.MeshStandardMaterial({
    color: 0x10b981,
    emissive: 0x10b981,
    emissiveIntensity: 2.0,
  });

  [-1, 1].forEach((side) => {
    const wingShape = new THREE.Shape();
    wingShape.moveTo(side * 0.36, 0.88); // Root leading edge
    wingShape.lineTo(side * 3.22, -0.82); // Swept tip leading edge
    wingShape.lineTo(side * 3.16, -1.24); // Tip trailing edge
    wingShape.lineTo(side * 0.36, -0.68); // Root trailing edge
    wingShape.closePath();

    const wingGeo = new THREE.ExtrudeGeometry(wingShape, {
      depth: 0.085,
      bevelEnabled: true,
      bevelThickness: 0.025,
      bevelSize: 0.025,
      bevelSegments: 2,
    });
    wingGeo.rotateX(Math.PI / 2);
    wingGeo.translate(0, 0.0425, 0);
    const wing = createPartMesh(wingGeo, 0.22);
    wing.position.set(0, -0.18, 0.1);
    wing.rotation.z = side * 0.055; // Realistic 3.2 deg wing dihedral!
    reg(wing, new THREE.Vector3(side * 1.4, 0, 0), 'primary', `SWEPT_MAIN_WING_${side < 0 ? 'PORT' : 'STBD'}`, 'Ti / CFRP Wing Box', 228);

    // 3 Streamlined Underwing Flap Track Canoe Fairings per Wing
    for (let f = 0; f < 3; f++) {
      const fx = side * (1.1 + f * 0.72);
      const fz = -0.58 - f * 0.28;
      const canoe = createPartMesh(createExtrudedChamferBox(0.065, 0.075, 0.42, 0.015), 0.18);
      canoe.position.set(fx, -0.2 + f * 0.04, fz);
      reg(canoe, new THREE.Vector3(side * 1.2, -0.35, -0.2), 'dark', `FLAP_TRACK_FAIRING_${side < 0 ? 'L' : 'R'}_${f + 1}`, 'Aero Composite', 84);
    }

    // Blended Sharklet / Upturned Aero Winglet + Tip Strobe Nav Light
    const winglet = createPartMesh(createExtrudedChamferBox(0.045, 0.44, 0.36, 0.01), 0.2);
    winglet.position.set(side * 3.24, 0.18, -0.98);
    winglet.rotation.z = side * -0.32;
    winglet.rotation.x = -0.35;
    reg(winglet, new THREE.Vector3(side * 2.1, 0.4, -0.2), 'secondary', `BLENDED_WINGLET_${side < 0 ? 'L' : 'R'}`, 'High-Modulus CFRP', 114);

    const tipLight = new THREE.Mesh(
      new THREE.SphereGeometry(0.052, 12, 12),
      side > 0 ? navRedMat : navGreenMat
    );
    tipLight.position.set(side * 3.31, 0.37, -1.04);
    tipLight.userData.__preserveMat = true;
    reg(tipLight, new THREE.Vector3(side * 2.3, 0.5, -0.2), 'accent', `WINGTIP_NAV_STROBE_${side < 0 ? 'R' : 'L'}`, 'Aviation Optic', 10);
  });

  // 3. Empennage: Tall Vertical Tail Stabilizer Fin + Twin Swept Horizontal Stabilizers
  const vTailShape = new THREE.Shape();
  vTailShape.moveTo(-1.38, 0.24);
  vTailShape.lineTo(-2.52, 1.54);
  vTailShape.lineTo(-2.98, 1.54);
  vTailShape.lineTo(-2.56, 0.12);
  vTailShape.closePath();

  const vTailGeo = new THREE.ExtrudeGeometry(vTailShape, {
    depth: 0.075,
    bevelEnabled: true,
    bevelThickness: 0.02,
    bevelSize: 0.018,
    bevelSegments: 2,
  });
  vTailGeo.rotateY(-Math.PI / 2);
  vTailGeo.translate(0.0375, 0, 0);
  const vTail = createPartMesh(vTailGeo, 0.18);
  reg(vTail, new THREE.Vector3(0, 1.2, -0.8), 'secondary', 'VERTICAL_TAIL_FIN', 'Carbon Torque Box', 142);

  [-1, 1].forEach((side) => {
    const hShape = new THREE.Shape();
    hShape.moveTo(side * 0.18, -2.05);
    hShape.lineTo(side * 1.24, -2.68);
    hShape.lineTo(side * 1.22, -2.96);
    hShape.lineTo(side * 0.18, -2.74);
    hShape.closePath();

    const hGeo = new THREE.ExtrudeGeometry(hShape, {
      depth: 0.05,
      bevelEnabled: true,
      bevelThickness: 0.014,
      bevelSize: 0.014,
      bevelSegments: 2,
    });
    hGeo.rotateX(Math.PI / 2);
    hGeo.translate(0, 0.025, 0);
    const hStab = createPartMesh(hGeo, 0.18);
    hStab.position.y = 0.08;
    hStab.rotation.z = side * 0.08;
    reg(hStab, new THREE.Vector3(side * 0.8, 0.2, -1.2), 'primary', `HORIZONTAL_STABILIZER_${side < 0 ? 'L' : 'R'}`, 'CFRP Tailplane', 124);
  });

  // 4. Twin Underwing High-Bypass Jet Nacelles + Spinning Intake Fans + Jet Exhaust Plumes!
  const engFans: THREE.Group[] = [];
  const exhaustGlowMat = new THREE.MeshStandardMaterial({
    color: 0x38bdf8,
    emissive: 0x0ea5e9,
    emissiveIntensity: 1.75,
    transparent: true,
    opacity: 0.82,
  });

  [-1, 1].forEach((side) => {
    const engGroup = new THREE.Group();
    engGroup.position.set(side * 1.22, -0.34, 0.36);

    // Pylon connecting engine nacelle cleanly into swept wing underside
    const pylon = createPartMesh(createExtrudedChamferBox(0.085, 0.32, 0.72, 0.015), 0.18);
    pylon.position.set(0, 0.24, -0.18);
    engGroup.add(pylon);

    // Outer High-Bypass Fan Nacelle Barrel
    const nacelleGeo = new THREE.CylinderGeometry(0.28, 0.25, 0.92, 28, 1, true);
    nacelleGeo.rotateX(Math.PI / 2);
    const nacelle = createPartMesh(nacelleGeo, 0.16);
    (nacelle.material as THREE.MeshStandardMaterial).side = THREE.DoubleSide;
    engGroup.add(nacelle);

    // Bright Acoustic Intake Lip Ring
    const lip = createPartMesh(new THREE.TorusGeometry(0.275, 0.03, 12, 28), 0.1);
    lip.position.z = 0.45;
    engGroup.add(lip);

    // Exhaust Tail Nozzle Cone & Glow Core
    const nozzleGeo = new THREE.CylinderGeometry(0.19, 0.11, 0.38, 22);
    nozzleGeo.rotateX(Math.PI / 2);
    const nozzle = createPartMesh(nozzleGeo, 0.24);
    nozzle.position.z = -0.58;
    engGroup.add(nozzle);

    const jetCore = new THREE.Mesh(new THREE.ConeGeometry(0.1, 0.42, 16), exhaustGlowMat);
    jetCore.rotation.x = -Math.PI / 2;
    jetCore.position.z = -0.92;
    jetCore.userData.__preserveMat = true;
    engGroup.add(jetCore);

    // Spinning 14-Blade Titanium Fan Rotor inside Intake
    const fanSpin = new THREE.Group();
    fanSpin.position.z = 0.34;
    const spinnerCap = createPartMesh(new THREE.ConeGeometry(0.085, 0.22, 18), 0.14);
    spinnerCap.rotation.x = Math.PI / 2;
    spinnerCap.position.z = 0.08;
    fanSpin.add(spinnerCap);
    for (let b = 0; b < 14; b++) {
      const ang = (b / 14) * Math.PI * 2;
      const piv = new THREE.Group();
      const blade = createPartMesh(new THREE.BoxGeometry(0.032, 0.17, 0.025), 0.22);
      blade.position.y = 0.15;
      blade.rotation.y = 0.45;
      piv.add(blade);
      piv.rotation.z = ang;
      fanSpin.add(piv);
    }
    engGroup.add(fanSpin);
    engFans.push(fanSpin);

    reg(
      engGroup,
      new THREE.Vector3(side * 1.15, -0.75, 0.4),
      'steel',
      `TURBOFAN_POD_${side < 0 ? 'PORT' : 'STBD'}`,
      'Ti-6Al-4V / Inconel',
      212
    );
  });

  // 5. Live 180-Particle High-Altitude Wingtip Condensation Vortices & Jet Exhaust Streams
  const trailCount = 180;
  const trailPos = new Float32Array(trailCount * 3);
  const trailCol = new Float32Array(trailCount * 3);
  const trailMeta: { lane: number; z: number; speed: number; jitterX: number; jitterY: number }[] = [];
  for (let i = 0; i < trailCount; i++) {
    const lane = i % 4; // 0,1 = Left/Right Wingtip Vortices, 2,3 = Jet Engine Plumes
    const z = -5.6 + Math.random() * 4.6;
    const speed = lane >= 2 ? 3.8 + Math.random() * 1.8 : 2.6 + Math.random() * 1.4;
    trailMeta.push({
      lane,
      z,
      speed,
      jitterX: (Math.random() - 0.5) * 0.08,
      jitterY: (Math.random() - 0.5) * 0.08,
    });
    trailPos[i * 3] = 0;
    trailPos[i * 3 + 1] = 0;
    trailPos[i * 3 + 2] = z;
  }
  const trailGeo = new THREE.BufferGeometry();
  trailGeo.setAttribute('position', new THREE.BufferAttribute(trailPos, 3));
  trailGeo.setAttribute('color', new THREE.BufferAttribute(trailCol, 3));
  const trailPoints = new THREE.Points(
    trailGeo,
    new THREE.PointsMaterial({ size: 0.068, vertexColors: true, transparent: true, opacity: 0.85 })
  );
  simGroup.add(trailPoints);
  group.add(simGroup);

  group.scale.setScalar(0.84);

  return {
    id: 'aeroplane',
    label: 'Supersonic Aeroplane',
    domain: 'AEROSPACE FLIGHT DYNAMICS',
    code: 'ASM-AERO-X7',
    material: 'AL-LI 2099 / TI-6AL-4V / CFRP',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (elapsed: number, _explode: number, simEnabled: boolean) => {
      simGroup.visible = simEnabled;

      const fanRot = elapsed * 18.0;
      engFans.forEach((f) => {
        f.rotation.z = fanRot;
      });

      const strobePulse = Math.sin(elapsed * 8.5) > 0.65 ? 2.4 : 0.45;
      navRedMat.emissiveIntensity = strobePulse;
      navGreenMat.emissiveIntensity = strobePulse;
      beaconMat.emissiveIntensity = Math.sin(elapsed * 5.2 + 1.0) > 0.5 ? 2.6 : 0.35;
      exhaustGlowMat.emissiveIntensity = 1.45 + Math.sin(elapsed * 12.0) * 0.45;

      if (simEnabled) {
        const pArr = trailGeo.attributes.position.array as Float32Array;
        const cArr = trailGeo.attributes.color.array as Float32Array;
        const c = new THREE.Color();
        for (let i = 0; i < trailCount; i++) {
          const m = trailMeta[i];
          m.z -= 0.075 * m.speed;
          const zReset = m.lane >= 2 ? -0.95 : -1.06;
          if (m.z < -5.8) m.z = zReset;

          const baseX = m.lane === 0 ? -3.3 : m.lane === 1 ? 3.3 : m.lane === 2 ? -1.22 : 1.22;
          const baseY = m.lane < 2 ? 0.36 : -0.34;
          const swirl = m.lane < 2 ? Math.sin(m.z * 2.2 + elapsed * 5) * 0.08 : 0;

          pArr[i * 3] = baseX + m.jitterX + swirl;
          pArr[i * 3 + 1] = baseY + m.jitterY + (m.lane < 2 ? Math.cos(m.z * 2.2) * 0.06 : 0);
          pArr[i * 3 + 2] = m.z;

          if (m.lane >= 2) {
            c.setHex(m.z > -1.8 ? 0xf59e0b : 0x38bdf8);
          } else {
            c.setHex(0x60a5fa);
          }
          cArr[i * 3] = c.r;
          cArr[i * 3 + 1] = c.g;
          cArr[i * 3 + 2] = c.b;
        }
        trailGeo.attributes.position.needsUpdate = true;
        trailGeo.attributes.color.needsUpdate = true;
      }
    },
  };
}

/**
 * 9. 6-WHEEL MARS EXPLORATION ROVER (ROCKER-BOGIE SUSPENSION, MASTCAM LASER & RTG)
 */
function buildMarsRover(): CadAssembly {
  const group = new THREE.Group();
  const simGroup = new THREE.Group();
  const parts: CadPartEntry[] = [];

  const reg = (
    mesh: THREE.Object3D,
    explodeVec: THREE.Vector3,
    role: CadPartEntry['role'],
    partName: string,
    materialSpec: string,
    stressMpa: number
  ) => {
    const entry: CadPartEntry = {
      mesh,
      basePos: mesh.position.clone(),
      explodeVec,
      role,
      partName,
      materialSpec,
      stressMpa,
      safetyFactor: Number((450 / Math.max(40, stressMpa)).toFixed(2)),
    };
    tagPartHierarchy(mesh, entry, parts.length);
    parts.push(entry);
    group.add(mesh);
  };

  // 1. Warm Electronics Box (WEB) Main Body Deck + Gold MLI Thermal Blankets + Differential Tube
  const chassisDeck = createPartMesh(createExtrudedChamferBox(1.18, 0.42, 1.88, 0.06), 0.16);
  chassisDeck.position.set(0, 0.24, -0.05);
  reg(chassisDeck, new THREE.Vector3(0, 0.4, 0), 'primary', 'WARM_ELECTRONICS_BOX', '7075-T6 Al Honeycomb', 132);

  const bellyShield = createPartMesh(createExtrudedChamferBox(1.24, 0.12, 1.94, 0.03), 0.16);
  bellyShield.position.set(0, 0.04, -0.05);
  reg(bellyShield, new THREE.Vector3(0, -0.45, 0), 'gold', 'KAPTON_MLI_THERMAL_BELLY', 'Au/Kapton Laminate', 48);

  const topDeckCover = createPartMesh(createExtrudedChamferBox(1.1, 0.06, 1.76, 0.02), 0.14);
  topDeckCover.position.set(0, 0.48, -0.05);
  reg(topDeckCover, new THREE.Vector3(0, 0.75, 0), 'secondary', 'AVIONICS_EQUIPMENT_DECK', 'Ti-6Al-4V / CFRP', 78);

  // Differential Rocker Bar across Top Deck
  const diffBar = createPartMesh(new THREE.CylinderGeometry(0.035, 0.035, 1.46, 12), 0.22);
  diffBar.rotation.z = Math.PI / 2;
  diffBar.position.set(0, 0.56, 0.08);
  reg(diffBar, new THREE.Vector3(0, 0.95, 0.1), 'steel', 'DIFFERENTIAL_PIVOT_LINK', 'Ti-6Al-4V Rod', 164);

  // 2. Rear MMRTG Radioisotope Thermoelectric Generator with Radial Cooling Fins
  const rtgGroup = new THREE.Group();
  rtgGroup.position.set(0, 0.36, -1.24);
  rtgGroup.rotation.x = 0.42;

  const rtgBody = createPartMesh(new THREE.CylinderGeometry(0.18, 0.2, 0.74, 20), 0.2);
  rtgBody.rotation.x = Math.PI / 2;
  rtgGroup.add(rtgBody);

  for (let f = 0; f < 8; f++) {
    const ang = (f / 8) * Math.PI * 2;
    const fin = createPartMesh(new THREE.BoxGeometry(0.025, 0.16, 0.68), 0.24);
    fin.position.set(Math.sin(ang) * 0.22, Math.cos(ang) * 0.22, 0);
    fin.rotation.z = -ang;
    rtgGroup.add(fin);
  }
  reg(rtgGroup, new THREE.Vector3(0, 0.45, -1.3), 'gold', 'MMRTG_POWER_CORE', 'Pu-238 / Al Radiator Fins', 112);

  // 3. Parabolic High-Gain X-Band Dish Antenna (rotating gimbal on rear deck)
  const dishPivot = new THREE.Group();
  dishPivot.position.set(0.36, 0.52, -0.58);

  const dishMast = createPartMesh(new THREE.CylinderGeometry(0.035, 0.045, 0.42, 12), 0.18);
  dishMast.position.y = 0.2;
  dishPivot.add(dishMast);

  const dishPts = [
    new THREE.Vector2(0.02, 0),
    new THREE.Vector2(0.18, 0.04),
    new THREE.Vector2(0.36, 0.14),
    new THREE.Vector2(0.36, 0.16),
    new THREE.Vector2(0.18, 0.06),
    new THREE.Vector2(0.02, 0.02),
  ];
  const dishGeo = new THREE.LatheGeometry(dishPts, 28);
  const dishMesh = createPartMesh(dishGeo, 0.16);
  dishMesh.position.y = 0.42;
  dishMesh.rotation.x = 0.55;
  dishPivot.add(dishMesh);
  reg(dishPivot, new THREE.Vector3(0.5, 0.9, -0.5), 'primary', 'HIGH_GAIN_X_ANTENNA', 'CFRP Parabolic Mesh', 54);

  // 4. Mastcam-Z Pan/Tilt Optical Turret Head + SuperCam Cyan Laser Beam
  const mastGroup = new THREE.Group();
  mastGroup.position.set(-0.34, 0.5, 0.64);

  const mastPylon = createPartMesh(new THREE.CylinderGeometry(0.055, 0.075, 0.72, 16), 0.18);
  mastPylon.position.y = 0.36;
  mastGroup.add(mastPylon);

  const mastHead = new THREE.Group();
  mastHead.position.y = 0.78;

  const cameraBox = createPartMesh(createExtrudedChamferBox(0.46, 0.2, 0.28, 0.03), 0.16);
  mastHead.add(cameraBox);

  const cyanOpticMat = new THREE.MeshStandardMaterial({
    color: 0xe0f2fe,
    emissive: 0x38bdf8,
    emissiveIntensity: 2.0,
  });
  [-0.14, 0.14].forEach((ox) => {
    const lensRing = createPartMesh(new THREE.CylinderGeometry(0.062, 0.062, 0.08, 16), 0.2);
    lensRing.rotation.x = Math.PI / 2;
    lensRing.position.set(ox, 0, 0.15);
    mastHead.add(lensRing);

    const lensGlow = new THREE.Mesh(new THREE.CircleGeometry(0.046, 16), cyanOpticMat);
    lensGlow.position.set(ox, 0, 0.195);
    lensGlow.userData.__preserveMat = true;
    mastHead.add(lensGlow);
  });

  // SuperCam Spectrometer Laser Pulse Beam from Mast Center Lens
  const chemCamMat = new THREE.MeshBasicMaterial({
    color: 0x38bdf8,
    transparent: true,
    opacity: 0.24,
    side: THREE.DoubleSide,
    depthWrite: false,
  });
  const chemBeam = new THREE.Mesh(new THREE.CylinderGeometry(0.014, 0.11, 1.75, 14, 1, true), chemCamMat);
  chemBeam.rotation.x = Math.PI / 2 + 0.42;
  chemBeam.position.set(0, -0.35, 0.96);
  chemBeam.userData.__preserveMat = true;
  mastHead.add(chemBeam);

  mastGroup.add(mastHead);
  reg(mastGroup, new THREE.Vector3(-0.4, 1.1, 0.55), 'primary', 'MASTCAM_Z_TURRET', 'Stereo / Laser Optic', 62);

  // 5. Front Articulated 5-DOF Robotic Sample Coring Arm + Rotating Drill Turret
  const armJoint = new THREE.Group();
  armJoint.position.set(0.24, 0.24, 0.88);

  const upperArm = createPartMesh(createExtrudedChamferBox(0.12, 0.12, 0.68, 0.02), 0.22);
  upperArm.position.set(0, 0.05, 0.32);
  upperArm.rotation.x = -0.25;
  armJoint.add(upperArm);

  const turretPivot = new THREE.Group();
  turretPivot.position.set(0, 0.16, 0.68);
  const drillTurret = createPartMesh(new THREE.CylinderGeometry(0.18, 0.18, 0.22, 16), 0.24);
  drillTurret.rotation.z = Math.PI / 2;
  turretPivot.add(drillTurret);

  const coreBit = createPartMesh(new THREE.ConeGeometry(0.05, 0.26, 12), 0.3);
  coreBit.rotation.x = Math.PI / 2;
  coreBit.position.set(0, -0.05, 0.22);
  turretPivot.add(coreBit);

  armJoint.add(turretPivot);
  reg(armJoint, new THREE.Vector3(0.3, 0.15, 1.35), 'gold', 'CORING_SAMPLER_ARM', '5-DOF Titanium Turret', 176);

  // 6. Rocker-Bogie Titanium Suspension Tubes + 6 Spring-Cleated Mars Wheels
  const wheelSpinners: THREE.Group[] = [];
  const cornerSteerPivots: { pivot: THREE.Group; sign: number }[] = [];

  const wheelLayouts = [
    { name: 'FL', x: 1.02, z: 1.05, front: true, rear: false },
    { name: 'FR', x: -1.02, z: 1.05, front: true, rear: false },
    { name: 'ML', x: 1.08, z: 0.02, front: false, rear: false },
    { name: 'MR', x: -1.08, z: 0.02, front: false, rear: false },
    { name: 'RL', x: 1.04, z: -1.05, front: false, rear: true },
    { name: 'RR', x: -1.04, z: -1.05, front: false, rear: true },
  ];

  // Rocker & Bogie Structural Struts per Side
  [-1, 1].forEach((side) => {
    const rockerMain = createPartMesh(
      createTubeConduit([
        new THREE.Vector3(side * 0.72, 0.32, 0.1),
        new THREE.Vector3(side * 0.94, 0.08, 0.78),
        new THREE.Vector3(side * 1.02, -0.14, 1.05),
      ], 0.042),
      0.24
    );
    reg(rockerMain, new THREE.Vector3(side * 0.75, 0.1, 0.3), 'steel', `ROCKER_ARM_${side < 0 ? 'R' : 'L'}`, 'Ti-6Al-4V Tube', 218);

    const bogieRear = createPartMesh(
      createTubeConduit([
        new THREE.Vector3(side * 0.72, 0.32, 0.1),
        new THREE.Vector3(side * 0.94, 0.12, -0.45),
        new THREE.Vector3(side * 1.06, -0.14, -1.05),
      ], 0.042),
      0.24
    );
    reg(bogieRear, new THREE.Vector3(side * 0.75, 0.1, -0.35), 'steel', `BOGIE_LINK_${side < 0 ? 'R' : 'L'}`, 'Ti-6Al-4V Tube', 212);

    const midDrop = createPartMesh(new THREE.CylinderGeometry(0.036, 0.036, 0.44, 12), 0.22);
    midDrop.position.set(side * 0.98, 0.04, 0.02);
    midDrop.rotation.z = side * -0.24;
    reg(midDrop, new THREE.Vector3(side * 0.7, -0.1, 0), 'steel', `BOGIE_MID_STRUT_${side < 0 ? 'R' : 'L'}`, 'Ti Suspension', 184);
  });

  wheelLayouts.forEach((wl) => {
    const steerGroup = new THREE.Group();
    steerGroup.position.set(wl.x, -0.26, wl.z);

    const spinGroup = new THREE.Group();

    // Aluminum Alloy Hollow-Hub Mars Wheel Drum + 10 Grouser Cleats + Titanium Spokes
    const treadDrumGeo = new THREE.CylinderGeometry(0.32, 0.32, 0.24, 24, 1, true);
    treadDrumGeo.rotateZ(Math.PI / 2);
    const treadDrum = createPartMesh(treadDrumGeo, 0.18);
    (treadDrum.material as THREE.MeshStandardMaterial).side = THREE.DoubleSide;
    spinGroup.add(treadDrum);

    const hubCoreGeo = new THREE.CylinderGeometry(0.09, 0.09, 0.22, 16);
    hubCoreGeo.rotateZ(Math.PI / 2);
    spinGroup.add(createPartMesh(hubCoreGeo, 0.26));

    // Spiral Grouser Cleats & Flexible Suspension Spokes
    for (let c = 0; c < 10; c++) {
      const ang = (c / 10) * Math.PI * 2;
      const cleat = createPartMesh(new THREE.BoxGeometry(0.24, 0.025, 0.03), 0.22);
      cleat.position.set(0, Math.sin(ang) * 0.325, Math.cos(ang) * 0.325);
      cleat.rotation.x = ang;
      cleat.rotation.y = 0.26;
      spinGroup.add(cleat);

      if (c % 2 === 0) {
        const spoke = createPartMesh(new THREE.BoxGeometry(0.05, 0.23, 0.028), 0.25);
        spoke.position.set(wl.x > 0 ? 0.06 : -0.06, Math.sin(ang) * 0.19, Math.cos(ang) * 0.19);
        spoke.rotation.x = ang + 0.32;
        spinGroup.add(spoke);
      }
    }

    steerGroup.add(spinGroup);
    wheelSpinners.push(spinGroup);
    if (wl.front) cornerSteerPivots.push({ pivot: steerGroup, sign: 1 });
    else if (wl.rear) cornerSteerPivots.push({ pivot: steerGroup, sign: -1 });

    reg(
      steerGroup,
      new THREE.Vector3(Math.sign(wl.x) * 0.9, -0.35, wl.front ? 0.45 : wl.rear ? -0.45 : 0),
      'dark',
      `MARS_WHEEL_${wl.name}`,
      'Machined 7075 Al / Ti',
      172
    );
  });

  // 7. Martian Ground Regolith Shadow & 140 Swirling Rust/Cyan Telemetry Dust Particles
  const dustCount = 140;
  const dustPos = new Float32Array(dustCount * 3);
  const dustCol = new Float32Array(dustCount * 3);
  const dustMeta: { x: number; y: number; z: number; speed: number }[] = [];
  for (let i = 0; i < dustCount; i++) {
    const x = (Math.random() - 0.5) * 2.4;
    const y = -0.58 + Math.random() * 0.65;
    const z = -2.8 + Math.random() * 4.4;
    dustMeta.push({ x, y, z, speed: 1.5 + Math.random() * 1.8 });
    dustPos[i * 3] = x;
    dustPos[i * 3 + 1] = y;
    dustPos[i * 3 + 2] = z;
  }
  const dustGeo = new THREE.BufferGeometry();
  dustGeo.setAttribute('position', new THREE.BufferAttribute(dustPos, 3));
  dustGeo.setAttribute('color', new THREE.BufferAttribute(dustCol, 3));
  const dustPoints = new THREE.Points(
    dustGeo,
    new THREE.PointsMaterial({ size: 0.065, vertexColors: true, transparent: true, opacity: 0.85 })
  );
  simGroup.add(dustPoints);
  group.add(simGroup);

  group.scale.setScalar(0.92);

  return {
    id: 'rover',
    label: 'Mars Exploration Rover',
    domain: 'PLANETARY ROBOTICS',
    code: 'ASM-ROVER-M27',
    material: '7075-T6 AL / TI-6AL-4V / KAPTON',
    group,
    simGroup,
    parts,
    polyCount: countTriangles(group),
    animate: (
      elapsed: number,
      _explode: number,
      simEnabled: boolean,
      _actionMode?: DogActionMode,
      steerAngle = 0
    ) => {
      simGroup.visible = simEnabled;

      const wheelSpin = elapsed * 4.8;
      wheelSpinners.forEach((ws) => {
        ws.rotation.x = wheelSpin;
      });

      cornerSteerPivots.forEach(({ pivot, sign }) => {
        pivot.rotation.y = THREE.MathUtils.lerp(pivot.rotation.y, steerAngle * sign, 0.16);
      });

      mastHead.rotation.y = Math.sin(elapsed * 1.15) * 0.45;
      mastHead.rotation.x = 0.08 + Math.sin(elapsed * 1.8) * 0.12;
      dishPivot.rotation.y = elapsed * 0.45;
      armJoint.rotation.x = Math.sin(elapsed * 1.3) * 0.1;
      turretPivot.rotation.z = elapsed * 2.4;

      const pulse = Math.sin(elapsed * 6.5) > 0.3 ? 2.4 : 0.7;
      cyanOpticMat.emissiveIntensity = pulse;
      chemCamMat.opacity = Math.sin(elapsed * 6.5) > 0.3 ? 0.3 : 0.08;

      if (simEnabled) {
        const pArr = dustGeo.attributes.position.array as Float32Array;
        const cArr = dustGeo.attributes.color.array as Float32Array;
        const c = new THREE.Color();
        for (let i = 0; i < dustCount; i++) {
          const m = dustMeta[i];
          m.z -= 0.04 * m.speed;
          if (m.z < -2.9) m.z = 1.6;
          const lift = m.y + Math.sin(elapsed * 3.2 + m.x * 2) * 0.05;
          pArr[i * 3] = m.x;
          pArr[i * 3 + 1] = lift;
          pArr[i * 3 + 2] = m.z;

          if (m.z > 0.4) c.setHex(0x38bdf8);
          else c.setHex(0xd97706);
          cArr[i * 3] = c.r;
          cArr[i * 3 + 1] = c.g;
          cArr[i * 3 + 2] = c.b;
        }
        dustGeo.attributes.position.needsUpdate = true;
        dustGeo.attributes.color.needsUpdate = true;
      }
    },
  };
}

export function createCadAssembly(id: CadModelId): CadAssembly {
  switch (id) {
    case 'turbofan':
      return buildAerospaceTurbofan();
    case 'robotdog':
      return buildRobotDog();
    case 'humanoid':
      return buildHumanoidRobot();
    case 'satellite':
      return buildOrbitalSatellite();
    case 'f1car':
      return buildF1Car();
    case 'superbike':
      return buildFuturisticSuperbike();
    case 'robotarm':
      return buildRobotWorkcell();
    case 'aeroplane':
      return buildHighDetailAeroplane();
    case 'rover':
      return buildMarsRover();
  }
}

export function applyCadRenderMode(
  assembly: CadAssembly,
  mode: CadRenderMode,
  clippingPlane: THREE.Plane | null,
  highlightedPartIdx: number | null = null,
  hiddenPartIndices?: Set<number>
): void {
  const brushedBump = getBrushedMetalTexture();
  const carbonBump = getCarbonWeaveTexture();

  const defaultPalette: Record<CadPartEntry['role'], number> = {
    primary: 0xf1f5f9,
    secondary: 0x0a58ca,
    accent: 0x0284c7,
    steel: 0x475569,
    dark: 0x1e293b,
    gold: 0xd97706,
  };

  const palettesById: Partial<Record<CadModelId, Record<CadPartEntry['role'], number>>> = {
    robotdog: defaultPalette,
    f1car: {
      primary: 0xf8fafc, // Championship pearl white sidepods
      secondary: 0xdc2626, // Iconic Scuderia crimson red monocoque
      accent: 0xef4444, // Red aero cascade flaps & DRS
      steel: 0x334155,
      dark: 0x111827, // Gloss carbon floor & wings
      gold: 0xeab308, // Pirelli gold wing accents & helmet
    },
    superbike: {
      primary: 0x10b981, // Cyber emerald-teal aero monocoque
      secondary: 0x7c3aed, // Electric hyper-violet flank fairings & winglets
      accent: 0x06b6d4, // Neon cyber cyan
      steel: 0x334155,
      dark: 0x0f172a, // Deep stealth carbon frame & tires
      gold: 0xf59e0b, // Anodized gold USD forks & coils
    },
    turbofan: {
      primary: 0xcbd5e1, // Aerospace brushed aluminum nacelle
      secondary: 0x1e40af, // Deep cobalt swept fan blades
      accent: 0x0284c7,
      steel: 0x64748b, // Inconel core stages
      dark: 0x1e293b,
      gold: 0xea580c, // Thermal copper/amber combustor & turbines
    },
    robotarm: {
      primary: 0xf1f5f9, // Precision brushed titanium gyroscope
      secondary: 0xea580c, // Iconic KUKA industrial racing orange arm
      accent: 0x0ea5e9, // Cyan optical sensors
      steel: 0x334155,
      dark: 0x18181b, // Cast-iron servo pedestal
      gold: 0xf59e0b, // Gold inner gyroscope gimble ring
    },
    aeroplane: {
      primary: 0xffffff, // Crisp pearl aviation fuselage & wings
      secondary: 0x0d9488, // Vivid emerald-teal airline vertical fin & spine
      accent: 0x0284c7,
      steel: 0x475569, // Polished jet nacelles
      dark: 0x1e293b,
      gold: 0xf59e0b,
    },
    rover: {
      primary: 0xfef3c7, // Warm Mars ceramic white/cream WEB chassis
      secondary: 0xb91c1c, // Deep Mars terracotta/rust top avionics deck
      accent: 0x0ea5e9,
      steel: 0x57534e, // Titanium rocker-bogie suspension struts
      dark: 0x1c1917, // Anodized cleated Mars wheels
      gold: 0xf59e0b, // Authentic Kapton gold MLI thermal blankets & MMRTG
    },
  };

  const palette = palettesById[assembly.id] ?? defaultPalette;

  assembly.parts.forEach((entry, idx) => {
    const isHidden = hiddenPartIndices ? hiddenPartIndices.has(idx) : false;
    entry.mesh.visible = !isHidden;
    if (isHidden) return;

    const isHighlighted = highlightedPartIdx === idx;
    entry.mesh.traverse((obj) => {
      if (!(obj instanceof THREE.Mesh)) return;
      const mat = obj.material as THREE.MeshStandardMaterial;
      const edgeOverlay = obj.getObjectByName('__cad_edges') as THREE.LineSegments | undefined;

      mat.clippingPlanes = clippingPlane ? [clippingPlane] : [];
      mat.clipShadows = true;

      if (obj.userData.__preserveMat) return;

      if (mode === 'shaded') {
        mat.vertexColors = false;
        mat.color.setHex(palette[entry.role]);
        mat.emissive.setHex(isHighlighted ? 0x0a58ca : 0x000000);
        mat.emissiveIntensity = isHighlighted ? 0.55 : 0;
        mat.metalness = entry.role === 'primary' || entry.role === 'gold' ? 0.78 : 0.55;
        mat.roughness = entry.role === 'dark' ? 0.42 : 0.24;
        mat.bumpMap = entry.role === 'dark' ? carbonBump : brushedBump;
        mat.bumpScale = 0.008;
        mat.wireframe = false;
        mat.transparent = false;
        mat.opacity = 1;
        mat.depthWrite = true;
        if (edgeOverlay) {
          edgeOverlay.visible = true;
          (edgeOverlay.material as THREE.LineBasicMaterial).opacity = isHighlighted ? 0.85 : 0.2;
          (edgeOverlay.material as THREE.LineBasicMaterial).color.setHex(
            isHighlighted ? 0x38bdf8 : 0x0f172a
          );
        }
      } else if (mode === 'wireframe') {
        mat.vertexColors = false;
        mat.color.setHex(isHighlighted ? 0xf59e0b : 0x0a58ca);
        mat.emissive.setHex(isHighlighted ? 0xf59e0b : 0x38bdf8);
        mat.emissiveIntensity = isHighlighted ? 0.5 : 0.2;
        mat.metalness = 0.1;
        mat.roughness = 0.8;
        mat.bumpMap = null;
        mat.wireframe = true;
        mat.transparent = true;
        mat.opacity = 0.68;
        mat.depthWrite = true;
        if (edgeOverlay) edgeOverlay.visible = false;
      } else if (mode === 'xray') {
        mat.vertexColors = false;
        mat.color.setHex(isHighlighted ? 0xf59e0b : 0x38bdf8);
        mat.emissive.setHex(isHighlighted ? 0xd97706 : 0x0284c7);
        mat.emissiveIntensity = isHighlighted ? 0.45 : 0.18;
        mat.metalness = 0.15;
        mat.roughness = 0.4;
        mat.bumpMap = null;
        mat.wireframe = false;
        mat.transparent = true;
        mat.opacity = isHighlighted ? 0.42 : 0.16;
        mat.depthWrite = false;
        if (edgeOverlay) {
          edgeOverlay.visible = true;
          (edgeOverlay.material as THREE.LineBasicMaterial).opacity = isHighlighted ? 0.95 : 0.65;
          (edgeOverlay.material as THREE.LineBasicMaterial).color.setHex(
            isHighlighted ? 0xfbbf24 : 0x38bdf8
          );
        }
      } else if (mode === 'fea') {
        mat.vertexColors = true;
        mat.color.setHex(0xffffff);
        mat.emissive.setHex(isHighlighted ? 0x38bdf8 : 0x000000);
        mat.emissiveIntensity = isHighlighted ? 0.35 : 0;
        mat.metalness = 0.18;
        mat.roughness = 0.42;
        mat.bumpMap = null;
        mat.wireframe = false;
        mat.transparent = false;
        mat.opacity = 1;
        mat.depthWrite = true;
        if (edgeOverlay) {
          edgeOverlay.visible = true;
          (edgeOverlay.material as THREE.LineBasicMaterial).opacity = isHighlighted ? 0.9 : 0.2;
          (edgeOverlay.material as THREE.LineBasicMaterial).color.setHex(0x0f172a);
        }
      }
      mat.needsUpdate = true;
    });
  });
}
