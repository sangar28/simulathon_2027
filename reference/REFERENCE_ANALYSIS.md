# SIMULATHON 2027 – Reference Analysis (`reference.mp4` & Screenshots)

## 1. Inspected Reference Assets
- **Video:** `reference/reference.mp4` (84 seconds / `00:00`–`01:24`, full desktop walkthrough)
- **Screenshots:**
  - `reference/about.png` (Navbar + Hero section)
  - `reference/rounds.png` (Competition Structure – 3 rounds + Motorcycle overlay)
  - `reference/domains.png` (Technical Domains – 8 core domains + Turbine backdrop)
  - `reference/rules.png` (Rules & Regulations + Evaluation Criteria + Event Details + Robotic Arm backdrop)
  - `reference/prize.png` (Awards & Recognition + Aerospace Jet overlay)
  - `reference/FAO.png` (Frequently Asked Questions + Quadruped Robot backdrop)
- **Poster Asset:** `reference/card.webp` (1080×1080 event poster)
- **Text Authority:** `reference/SIMULATHON_CONTENT.md` (317 lines)
- **3D Source Files Search:** No `.glb`, `.gltf`, `.obj`, `.fbx`, `.stl`, or `.blend` files exist in the workspace. Procedural Three.js engineering models are built to match the exact machines in `reference.mp4`.

---

## 2. Visual System & Styling

### Background & Engineering Grid
- Base canvas: light warm-white (`#fdfcf9` / `#ffffff`) with subtle soft radial pastel corner washes:
  - Left edge: warm cream/amber wash
  - Right edge: soft rose/pink/lavender wash
  - Subtle blue atmospheric tint across center sections
- Engineering square grid overlay: thin ~36px × 36px hairline grid (`rgba(15, 23, 42, 0.045)`).

### Typography & Hierarchy
- Display headings: geometric bold sans (`Plus Jakarta Sans`), tight tracking (`-0.02em`), dark slate/ink (`#0b1220`).
- Body copy: clean sans (`Inter`), slate (`#475569` / `#64748b`), `15px–17px`, generous line-height (`1.6–1.65`).
- Eyebrow labels & codes: uppercase bold blue (`#0066cc`) and monospace (`JetBrains Mono`) pills/numbers (`01`–`08`).
- Hero brand highlight: `SIMUL` (dark `#0b1220`) + `ATHON` (gradient `#0066cc` → `#6d28d9` → `#db2777`) + `2027`.

### Navbar
- Sticky top bar (`height: 64px`), translucent white (`bg-white/90 backdrop-blur-md`), bottom border (`slate-200/80`), plus thin top-level gradient scroll-progress bar (`amber → blue → pink`).
- Left: Blue rounded square badge (`T`), bold `THIRAN`, subtitle `Conference of Talents`.
- Center: 6 section anchor links (`About`, `Rounds`, `Domains`, `Rules`, `Prizes`, `FAQ`).
- Right: Primary blue CTA button (`Register ↗`), plus `Login` link for Milestone 2 placeholder route requirement.

### Cards & Surfaces
- Section containers: floating rounded cards (`rounded-3xl` / `24px`), frosted translucent surface (`bg-white/82 backdrop-blur-md`), thin border (`border-slate-200/85`), soft elevated shadow.
- Round cards: `rounded-2xl`, 3-column desktop grid, top `3px` colored accent bars (blue `#0066cc`, amber `#d97706`, pink `#db2777`).
- Hero poster card: tilted right (`~3deg`), square `card.webp` image on top, dark navy (`#0d192b`) footer bar with `DEPARTMENT OF MECHANICAL ENGINEERING · SRI ESHWAR COLLEGE OF ENGINEERING`, `THIRAN · 2027`, and circular `↗` button.

---

## 3. Section-by-Section Walkthrough & 3D Choreography (`00:00` – `01:24`)

1. **Hero (`00:00` – `00:07`):**
   - Left: 3 pill badges (`Mechanical Engineering – Hardware Edition`, `28 JANUARY 2027`, `PRIZE POOL: ₹35,000`), `SIMULATHON 2027`, `IDEATE • DESIGN • SIMULATE • INNOVATE`, description, date & venue line, prize summary pill (`₹35,000 | 🥇 ₹20,000 | 🥈 ₹10,000 | 🥉 ₹5,000`), `REGISTER NOW ↗`, `Explore the rounds →`.
   - Right: Tilted `card.webp` dark-navy poster card.
   - **3D Model — Quadruped Engineering Robot (`~500px` scale):** White/silver upper body, blue vented top plate, black LiDAR turret, orange side chassis, angled rear blue antenna, 4 articulated blue legs, cyan sensor voxel ring beneath. Positioned prominently in lower-center Hero, auto-rotating smoothly.

2. **About Simulathon (`00:08` – `00:18`):**
   - Left (`4 cols`): `ABOUT SIMULATHON`, `From Concepts to Creations`, `Think Beyond Theory. Engineer Beyond Limits.` (blue).
   - Right (`8 cols`): Frosted white card with 5 verbatim paragraphs + 3 mini stage cards at bottom (`STAGE 01: Engineering Olympiad`, `STAGE 02: Ideation & Design`, `STAGE 03: Simulation & Hardware`).
   - **3D Model — Formula 1 Race Car (`00:08` – `00:21`):** Red monocoque & sidepods with blue stripe, white tapered nose & airbox, black halo, front & rear wings, 4 black slick tires, cyan/red/amber wake voxels. Enters large from the right and sweeps right-to-left across the About→Rounds transition while rotating gently.

3. **Competition Structure / Three Rounds (`00:19` – `00:34`):**
   - Split header: `COMPETITION STRUCTURE` + `Three rounds. One engineering challenge.` on left; 3-line summary on right.
   - 3 equal-height cards (`Round 01`, `Round 02`, `Round 03`).
   - **3D Model — Sport Motorcycle (`00:25` – `00:34`):** Emerald-green fairing & tank, purple & gold engine core pod, gold front forks, dark tires with luminous white rim rings, magenta/cyan voxel trail. Appears large over the Rounds→Domains transition, rotating continuously.

4. **Technical Domains (`00:34` – `00:39`):**
   - Frosted white card with `TECHNICAL DOMAINS` / `Eight core domains` / subtitle and 4×2 grid (`01`–`08`).
   - **3D Model — Axial Jet Turbine Engine (`00:36` – `00:40`):** Blue intake nacelle & spinning multi-blade turbofan rotor on front-left, metallic/orange-copper turbine core & exhaust nozzle extending aft-right. Visible behind/below the frosted domain cards and across the Domains→Rules gap.

5. **Rules & Regulations + Evaluation Criteria + Event Details (`00:40` – `00:52`):**
   - Left (`5 cols`): `RULES & REGULATIONS`, `Competition guidelines`, numbered rules 1–12.
   - Right (`7 cols`): `EVALUATION CRITERIA` (`Judging weightage` table totaling `100%`) stacked above `EVENT DETAILS` (`Official summary`, 13 rows).
   - **3D Model — Orange Industrial Robotic Arm (`00:41` – `00:54`):** Circular orange pedestal, dark joint collars, articulated orange shoulder & forearm links, wrist & parallel gripper. Rotates and articulates behind the frosted Rules card and emerges into the Rules→Awards gap.

6. **Awards & Recognition (`00:52` – `00:57`):**
   - Header with trophy icon, 3 prize tiers (`WINNER ₹20,000`, `FIRST RUNNER-UP ₹10,000`, `SECOND RUNNER-UP ₹5,000`) with gold/sky/purple top borders, and soft blue `TOTAL PRIZE POOL: ₹35,000` banner.
   - **3D Model — Teal & White Aerospace Jet (`00:54` – `01:01`):** White fuselage, cyan cockpit dome, teal belly fairing, vertical tail & winglets, twin underwing turbofan nacelles, cyan/amber voxel wake. Sweeps large across the Awards→Why Participate transition.

7. **Why Participate (`00:56` – `01:08`):**
   - Frosted card with left `WHY PARTICIPATE?` / `Challenge yourself. Showcase your engineering.` and right 2×4 grid of 8 bullet cards with circular icon badges.
   - **3D Model — Space Engineering Rover (`01:02` – `01:14`):** Cream upper chassis, gold/amber thermal lower deck, red side plates, twin blue solar panels, camera mast, white parabolic dish antenna, 6 dark spoked wheels on rocker-bogie struts, orange/amber voxel particles. Sweeps across Why Participate→FAQ.

8. **Frequently Asked Questions (`01:04` – `01:18`):**
   - Frosted card with left `GOOD TO KNOW` / `Frequently asked questions` / subtitle and right 8-item accordion (item 1 expanded by default).
   - **3D Model — Quadruped Robot (`01:15` – `01:24`):** Reappears behind the FAQ→Final CTA transition and stays visible beside/behind the Final CTA & Coordinators card.

9. **Final Call to Action, Event Coordinators & Footer (`01:16` – `01:24`):**
   - Final CTA card with `FINAL CALL TO ACTION`, `Ready to engineer the extraordinary?`, verbatim paragraphs, `IDEATE • DESIGN • SIMULATE • INNOVATE`, `28 JANUARY 2027`, `REGISTER NOW ↗`, organiser text.
   - `Event coordinators` sub-panel: `Faculty coordinator` (`Mr. S. Gowtham`, `+91 96593 99667`, Copy button) and `Student coordinator` (`Mr. A. Gokul`, `+91 63813 05506`, Copy button).
   - Compact single-strip Footer: `SIMULATHON 2027 · Mechanical Engineering – Hardware Edition · Department of Mechanical Engineering, Sri Eshwar College of Engineering, Coimbatore` and `Official portal: thiran.sece.ac.in`.

---

## 4. Interaction & Usability Requirements (Overriding Reference Scroll/Drag Issues)
- In `reference.mp4`, the Hero robot had mouse-drag rotation; per the project owner's explicit requirement, **all 3D models must be strictly decorative and non-interactive**:
  - Single fixed full-viewport `<Canvas>` (`pointer-events: none`, `touch-action: auto`, no `OrbitControls`, no click/drag/wheel handlers).
  - Continuous automatic rotation + subtle mechanical articulation via `useFrame`.
  - Normal native browser scrolling works uninterrupted even when the cursor is directly over any 3D model.
  - `prefers-reduced-motion` pauses animated motion cleanly.
  - Frosted glass cards (`backdrop-blur-md bg-white/82`) sit above background models so text readability is never compromised.
