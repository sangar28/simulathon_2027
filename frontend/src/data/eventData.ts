export interface Coordinator {
  role: string;
  name: string;
  phone: string;
  tel: string;
}

export interface FAQItem {
  question: string;
  answer: string;
  bullets?: string[];
  tag: string;
}

export interface PrizeTier {
  rank: string;
  medal: string;
  label: string;
  amount: string;
  numericAmount: number;
  sublabel: string;
}

export interface CompetitionRound {
  number: string;
  title: string;
  subtitle: string;
  mode: string;
  participation?: string;
  intro: string[];
  listHeading: string;
  items: string[];
  closingLabel: string;
  closingText: string;
}

export interface TechnicalDomain {
  code: string;
  title: string;
  description: string;
}

export interface EvaluationCriterion {
  parameter: string;
  weightage: string;
}

export const EVENT_INFO = {
  brand: 'THIRAN',
  brandSubtitle: 'Conference of Talents',
  edition: 'THIRAN 2027',
  department: 'Department of Mechanical Engineering',
  institution: 'Sri Eshwar College of Engineering',
  city: 'Coimbatore',
  title: 'SIMULATHON',
  titleYear: 'SIMULATHON 2027',
  motto: 'IDEATE • DESIGN • SIMULATE • INNOVATE',
  hardwareEdition: 'Mechanical Engineering – Hardware Edition',
  tagline: 'From Concepts to Creations',
  description:
    'An engineering challenge where creativity meets computational intelligence. Test your fundamentals, transform ideas into innovative mechanical designs and validate your solutions through engineering simulation.',
  aboutParagraphs: [
    'Simulathon 2027 is a technical engineering challenge organised by the Department of Mechanical Engineering, Sri Eshwar College of Engineering, as part of THIRAN 2027.',
    'Building upon the success of its previous edition, Simulathon returns with an enhanced focus on engineering fundamentals, innovative problem-solving, mechanical design, hardware development and simulation-driven validation.',
    'The competition provides an opportunity for engineering students to demonstrate their technical knowledge, develop innovative concepts and apply modern engineering tools to solve challenging engineering problems.',
    'Through three progressive stages, participants will advance from fundamental engineering assessments to conceptual design and practical engineering challenges, culminating in an intensive on-campus simulation and hardware challenge.',
    'From mechanical mechanisms and product development to structural analysis and design optimisation, Simulathon challenges participants to think critically, design intelligently and engineer innovative solutions.',
  ],
  aboutClosingLine: 'Think Beyond Theory. Engineer Beyond Limits.',
  dateShort: '28 January 2027',
  dateUpper: '28 JANUARY 2027',
  dateFull: 'Thursday, 28 January 2027',
  dayLabel: '28 JANUARY 2027',
  timeWindow: '9:30 AM onwards',
  venue: 'Sri Eshwar College of Engineering, Coimbatore',
  venueFull: 'Sri Eshwar College of Engineering, Coimbatore',
  mapsUrl:
    'https://www.google.com/maps/search/?api=1&query=Sri+Eshwar+College+of+Engineering+Coimbatore+Tamil+Nadu',
  registrationUrl: 'https://thiran.sece.ac.in',
  registrationDisplay: 'thiran.sece.ac.in',
  prizePoolSummary: 'PRIZE POOL: ₹35,000',
  prizePoolAmount: '₹35,000',
  prizeBreakdownLine: '🥇 ₹20,000  |  🥈 ₹10,000  |  🥉 ₹5,000',
  passPrice: '₹400',
  passLabel: 'One-day pass · ₹400',
  lunchNote: 'Lunch included',
};

export const OVERVIEW_STAGE_HIGHLIGHTS = [
  {
    code: 'STAGE 01',
    title: 'Engineering Olympiad',
    description: 'Online MCQ assessment testing core engineering fundamentals and analytical reasoning.',
    spec: 'ONLINE · INDIVIDUAL',
  },
  {
    code: 'STAGE 02',
    title: 'Ideation & Design',
    description: 'Develop innovative mechanical concepts, CAD models and feasible design proposals.',
    spec: 'ONLINE · SUBMISSION',
  },
  {
    code: 'STAGE 03',
    title: 'Simulation & Hardware',
    description: 'Intensive on-campus CAD modelling, engineering simulation and design validation.',
    spec: 'OFFLINE · ON CAMPUS',
  },
];

export const COMPETITION_ROUNDS: CompetitionRound[] = [
  {
    number: 'ROUND 01 – ENGINEERING OLYMPIAD',
    title: 'TEST YOUR FUNDAMENTALS',
    subtitle: 'Online – MCQ Quiz',
    mode: 'Online – MCQ Quiz',
    participation: 'Individual',
    intro: [
      "The preliminary round is an Engineering Olympiad designed to evaluate participants' understanding of fundamental engineering concepts, basic sciences and analytical reasoning.",
      'Participants will compete individually in a common engineering assessment covering fundamental concepts applicable to mechanical engineering and allied disciplines.',
    ],
    listHeading: 'Assessment Areas',
    items: [
      'Engineering Mathematics',
      'Engineering Mechanics',
      'Engineering Physics',
      'Thermodynamics',
      'Fluid Mechanics',
      'Materials Science',
      'Manufacturing Fundamentals',
      'Logical and Analytical Reasoning',
    ],
    closingLabel: 'Selection',
    closingText:
      'Top-performing participants will be shortlisted for the next round and notified through their registered email addresses.',
  },
  {
    number: 'ROUND 02 – ENGINEERING IDEATION & DESIGN',
    title: 'TRANSFORM IDEAS INTO ENGINEERING SOLUTIONS',
    subtitle: 'Online – Idea Submission',
    mode: 'Online – Idea Submission',
    participation:
      'Individual or team-based participation among shortlisted candidates, subject to the organisers’ guidelines.',
    intro: [
      'Shortlisted participants will receive an engineering problem statement and a prescribed submission template through their registered email addresses.',
      'Participants must analyse the assigned problem, develop an innovative engineering concept and propose a technically feasible solution.',
    ],
    listHeading: 'Expected Submission',
    items: [
      'Problem identification and analysis',
      'Proposed engineering concept',
      'Conceptual sketches and engineering drawings',
      'CAD models or design representations',
      'Working principle and technical explanation',
      'Material and component selection',
      'Technical feasibility and practical applications',
      'Expected performance and improvements',
    ],
    closingLabel: 'Selection',
    closingText: 'Promising and technically feasible concepts will qualify for the final round.',
  },
  {
    number: 'ROUND 03 – SIMULATION & HARDWARE CHALLENGE',
    title: 'DESIGN. ANALYSE. VALIDATE.',
    subtitle: 'Offline – On Campus',
    mode: 'Offline – On Campus',
    intro: [
      'The final round is an intensive engineering challenge where shortlisted participants demonstrate their ability to translate engineering concepts into technically validated solutions.',
      'Participants will work on an assigned mechanical engineering challenge involving design, hardware concepts and simulation-based analysis.',
    ],
    listHeading: 'Challenge Activities',
    items: [
      'Analyse the assigned engineering problem',
      'Develop the mechanical design or system model',
      'Identify relevant engineering parameters',
      'Create the required CAD model or assembly',
      'Perform appropriate simulation or technical validation',
      'Analyse results and identify design limitations',
      'Optimise the proposed solution',
      'Present the final engineering outcome',
    ],
    closingLabel: 'Outcome',
    closingText:
      'Recognition of participants demonstrating engineering competence, innovation and simulation-based problem-solving capabilities.',
  },
];

export const TECHNICAL_DOMAINS: TechnicalDomain[] = [
  {
    code: '01',
    title: 'MECHANICAL DESIGN',
    description: 'Mechanisms, machine elements, product development and engineering design.',
  },
  {
    code: '02',
    title: 'CAD & VIRTUAL PROTOTYPING',
    description: '3D modelling, assembly design, digital prototyping and design visualisation.',
  },
  {
    code: '03',
    title: 'STRUCTURAL ENGINEERING',
    description: 'Stress analysis, strain, deformation, structural integrity and failure analysis.',
  },
  {
    code: '04',
    title: 'THERMAL ENGINEERING',
    description: 'Heat transfer, thermal management and temperature optimisation.',
  },
  {
    code: '05',
    title: 'FLUID MECHANICS & CFD',
    description: 'Fluid flow analysis, pressure distribution and flow optimisation.',
  },
  {
    code: '06',
    title: 'MANUFACTURING ENGINEERING',
    description: 'Design for manufacturing, additive manufacturing and process optimisation.',
  },
  {
    code: '07',
    title: 'AUTOMOTIVE ENGINEERING',
    description: 'Vehicle systems, mobility solutions and automotive component development.',
  },
  {
    code: '08',
    title: 'ROBOTICS & AUTOMATION',
    description: 'Mechanical mechanisms, robotic systems and automated engineering solutions.',
  },
];

export const RULES_LIST: string[] = [
  'All participants must register through the official event registration portal.',
  'The preliminary Engineering Olympiad is strictly individual.',
  'Every registered participant must attend the online quiz individually.',
  'The preliminary assessment will cover common engineering fundamentals and basic sciences.',
  'Shortlisted candidates will be informed through their registered email addresses.',
  'The idea-submission problem statement and prescribed template will be shared with shortlisted participants.',
  'Participants may participate individually or form teams during the idea-submission stage, subject to the organisers’ guidelines.',
  'Team members must be selected exclusively from shortlisted participants.',
  'Only shortlisted participants or their approved teams are eligible for the final round.',
  'Participants must follow the prescribed submission guidelines and competition schedule.',
  'All submissions must be original and technically sound.',
  'The organising committee reserves the right to make final decisions regarding competition procedures and evaluation.',
];

export const EVALUATION_CRITERIA: EvaluationCriterion[] = [
  { parameter: 'Problem Understanding', weightage: '15%' },
  { parameter: 'Innovation & Originality', weightage: '20%' },
  { parameter: 'Engineering Design', weightage: '20%' },
  { parameter: 'Technical Feasibility', weightage: '15%' },
  { parameter: 'Simulation & Analysis', weightage: '20%' },
  { parameter: 'Presentation & Demonstration', weightage: '10%' },
];

export const EVENT_DETAILS_ROWS = [
  { label: 'Event Name', value: 'Simulathon 2027' },
  { label: 'Event Category', value: 'Technical Hackathon' },
  { label: 'Edition', value: 'Mechanical Engineering – Hardware' },
  { label: 'Festival', value: 'THIRAN 2027' },
  { label: 'Organising Department', value: 'Mechanical Engineering' },
  { label: 'Institution', value: 'Sri Eshwar College of Engineering' },
  { label: 'Event Date', value: '28 January 2027' },
  { label: 'Reporting Time', value: '9:30 AM onwards' },
  { label: 'Venue', value: 'Sri Eshwar College of Engineering, Coimbatore' },
  { label: 'First Prize', value: '₹20,000' },
  { label: 'Second Prize', value: '₹10,000' },
  { label: 'Third Prize', value: '₹5,000' },
  { label: 'Total Prize Pool', value: '₹35,000' },
];

export const PRIZES: PrizeTier[] = [
  {
    rank: '01',
    medal: '🥇',
    label: 'WINNER',
    amount: '₹20,000',
    numericAmount: 20000,
    sublabel: 'Trophy + Certificate',
  },
  {
    rank: '02',
    medal: '🥈',
    label: 'FIRST RUNNER-UP',
    amount: '₹10,000',
    numericAmount: 10000,
    sublabel: 'Trophy + Certificate',
  },
  {
    rank: '03',
    medal: '🥉',
    label: 'SECOND RUNNER-UP',
    amount: '₹5,000',
    numericAmount: 5000,
    sublabel: 'Trophy + Certificate',
  },
];

export const WHY_PARTICIPATE_ITEMS: string[] = [
  'Test your engineering fundamentals through a technical Olympiad.',
  'Develop innovative solutions to engineering problems.',
  'Explore advanced CAD modelling and virtual prototyping.',
  'Apply engineering principles to practical challenges.',
  'Gain exposure to simulation and design optimisation.',
  'Demonstrate your technical and analytical capabilities.',
  'Compete with talented engineering students.',
  'Win exciting cash prizes worth ₹35,000.',
];

export const COORDINATORS: Coordinator[] = [
  {
    role: 'Faculty coordinator',
    name: 'Mr. S. Gowtham',
    phone: '+91 96593 99667',
    tel: '+919659399667',
  },
  {
    role: 'Student coordinator',
    name: 'Mr. A. Gokul',
    phone: '+91 63913 05506',
    tel: '+916391305506',
  },
];

export const FAQS: FAQItem[] = [
  {
    tag: 'ELIGIBILITY',
    question: '1. Who can participate in Simulathon 2027?',
    answer:
      'Students eligible under the THIRAN 2027 event participation guidelines can register. Refer to the official registration portal for the confirmed eligibility requirements.',
  },
  {
    tag: 'FORMAT',
    question: '2. Is the preliminary round individual or team-based?',
    answer: 'The preliminary Engineering Olympiad is strictly individual.',
  },
  {
    tag: 'ROUNDS',
    question: '3. What are the stages of the competition?',
    answer: 'The competition consists of three rounds:',
    bullets: [
      'Round 1 – Engineering Olympiad',
      'Round 2 – Engineering Ideation & Design',
      'Round 3 – Simulation & Hardware Challenge',
    ],
  },
  {
    tag: 'TEAMS',
    question: '4. Can shortlisted participants form teams?',
    answer:
      'Yes. Team formation is permitted during the idea-submission stage, subject to the organisers’ guidelines. All team members must be shortlisted participants.',
  },
  {
    tag: 'SUBMISSION',
    question: '5. How will participants receive the problem statement?',
    answer:
      'Shortlisted participants will receive the problem statement and prescribed submission template through their registered email addresses.',
  },
  {
    tag: 'SKILLS',
    question: '6. What technical skills are useful for this competition?',
    answer:
      'Knowledge of engineering fundamentals, mechanical design, CAD modelling, engineering simulation, analytical reasoning and problem-solving will be beneficial.',
  },
  {
    tag: 'AWARDS',
    question: '7. What is the total prize pool?',
    answer: 'The total prize pool is ₹35,000.',
    bullets: [
      'Winner – ₹20,000',
      'First Runner-Up – ₹10,000',
      'Second Runner-Up – ₹5,000',
    ],
  },
  {
    tag: 'VENUE',
    question: '8. Where will the final round take place?',
    answer:
      'The final round will be conducted offline at Sri Eshwar College of Engineering, Coimbatore.',
  },
];
