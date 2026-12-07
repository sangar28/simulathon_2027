export const NAV_LINKS = [
  { label: 'About', href: '#about' },
  { label: 'Rounds', href: '#rounds' },
  { label: 'Domains', href: '#domains' },
  { label: 'Rules', href: '#rules' },
  { label: 'Prizes', href: '#prizes' },
  { label: 'FAQ', href: '#faq' },
];

export const HERO_CONTENT = {
  titleMain: 'SIMUL',
  titleAccent: 'ATHON',
  year: '2027',
  tagline: 'IDEATE • DESIGN • SIMULATE • INNOVATE',
  edition: 'Mechanical Engineering – Hardware Edition',
  description:
    'An engineering challenge where creativity meets computational intelligence. Test your fundamentals, transform ideas into innovative mechanical designs and validate your solutions through engineering simulation.',
  date: '28 JANUARY 2027',
  venue: 'Sri Eshwar College of Engineering, Coimbatore',
  prizePoolLabel: 'PRIZE POOL: ₹35,000',
  prizesBreakdown: [
    { medal: '🥇', amount: '₹20,000' },
    { medal: '🥈', amount: '₹10,000' },
    { medal: '🥉', amount: '₹5,000' },
  ],
  ctaLabel: 'REGISTER NOW',
};

export const ABOUT_CONTENT = {
  eyebrow: 'ABOUT SIMULATHON',
  heading: 'From Concepts to Creations',
  paragraphs: [
    'Simulathon 2027 is a technical engineering challenge organised by the Department of Mechanical Engineering, Sri Eshwar College of Engineering, as part of THIRAN 2027.',
    'Building upon the success of its previous edition, Simulathon returns with an enhanced focus on engineering fundamentals, innovative problem-solving, mechanical design, hardware development and simulation-driven validation.',
    'The competition provides an opportunity for engineering students to demonstrate their technical knowledge, develop innovative concepts and apply modern engineering tools to solve challenging engineering problems.',
    'Through three progressive stages, participants will advance from fundamental engineering assessments to conceptual design and practical engineering challenges, culminating in an intensive on-campus simulation and hardware challenge.',
    'From mechanical mechanisms and product development to structural analysis and design optimisation, Simulathon challenges participants to think critically, design intelligently and engineer innovative solutions.',
  ],
  closingMotto: 'Think Beyond Theory. Engineer Beyond Limits.',
  stages: [
    {
      label: 'STAGE 01',
      title: 'Engineering Olympiad',
      subtitle: 'Online – MCQ Quiz',
    },
    {
      label: 'STAGE 02',
      title: 'Ideation & Design',
      subtitle: 'Online – Idea Submission',
    },
    {
      label: 'STAGE 03',
      title: 'Simulation & Hardware',
      subtitle: 'Offline – On Campus',
    },
  ],
};

export const ROUNDS_HEADER = {
  eyebrow: 'COMPETITION STRUCTURE',
  heading: 'Three rounds. One engineering challenge.',
};

export const ROUNDS = [
  {
    id: 'round-01',
    accentColor: 'bg-[#0066cc]',
    badgeBg: 'bg-blue-50 text-blue-700 border-blue-200',
    code: 'ROUND 01 – ENGINEERING OLYMPIAD',
    mode: 'Online – MCQ Quiz',
    subtitle: 'TEST YOUR FUNDAMENTALS',
    participation: 'Individual',
    paragraphs: [
      "The preliminary round is an Engineering Olympiad designed to evaluate participants' understanding of fundamental engineering concepts, basic sciences and analytical reasoning.",
      'Participants will compete individually in a common engineering assessment covering fundamental concepts applicable to mechanical engineering and allied disciplines.',
    ],
    listHeading: 'ASSESSMENT AREAS:',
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
    footerLabel: 'Selection:',
    footerText:
      'Top-performing participants will be shortlisted for the next round and notified through their registered email addresses.',
  },
  {
    id: 'round-02',
    accentColor: 'bg-amber-500',
    badgeBg: 'bg-amber-50 text-amber-800 border-amber-200',
    code: 'ROUND 02 – ENGINEERING IDEATION & DESIGN',
    mode: 'Online – Idea Submission',
    subtitle: 'TRANSFORM IDEAS INTO ENGINEERING SOLUTIONS',
    participation:
      "Individual or team-based participation among shortlisted candidates, subject to the organisers' guidelines.",
    paragraphs: [
      'Shortlisted participants will receive an engineering problem statement and a prescribed submission template through their registered email addresses.',
      'Participants must analyse the assigned problem, develop an innovative engineering concept and propose a technically feasible solution.',
    ],
    listHeading: 'EXPECTED SUBMISSION:',
    items: [
      'Problem identification and analysis.',
      'Proposed engineering concept.',
      'Conceptual sketches and engineering drawings.',
      'CAD models or design representations.',
      'Working principle and technical explanation.',
      'Material and component selection.',
      'Technical feasibility and practical applications.',
      'Expected performance and improvements.',
    ],
    footerLabel: 'Selection:',
    footerText:
      'Promising and technically feasible concepts will qualify for the final round.',
  },
  {
    id: 'round-03',
    accentColor: 'bg-pink-600',
    badgeBg: 'bg-pink-50 text-pink-700 border-pink-200',
    code: 'ROUND 03 – SIMULATION & HARDWARE CHALLENGE',
    mode: 'Offline – On Campus',
    subtitle: 'DESIGN. ANALYSE. VALIDATE.',
    participation: null,
    paragraphs: [
      'The final round is an intensive engineering challenge where shortlisted participants demonstrate their ability to translate engineering concepts into technically validated solutions.',
      'Participants will work on an assigned mechanical engineering challenge involving design, hardware concepts and simulation-based analysis.',
    ],
    listHeading: 'CHALLENGE ACTIVITIES:',
    items: [
      'Analyse the assigned engineering problem.',
      'Develop the mechanical design or system model.',
      'Identify relevant engineering parameters.',
      'Create the required CAD model or assembly.',
      'Perform appropriate simulation or technical validation.',
      'Analyse results and identify design limitations.',
      'Optimise the proposed solution.',
      'Present the final engineering outcome.',
    ],
    footerLabel: 'Outcome:',
    footerText:
      'Recognition of participants demonstrating engineering competence, innovation and simulation-based problem-solving capabilities.',
  },
];

export const DOMAINS_HEADER = {
  eyebrow: 'TECHNICAL DOMAINS',
  heading: 'Eight core domains',
  subtitle: 'Explore engineering challenges across the following domains.',
};

export const TECHNICAL_DOMAINS = [
  {
    code: '01',
    title: 'MECHANICAL DESIGN',
    description:
      'Mechanisms, machine elements, product development and engineering design.',
  },
  {
    code: '02',
    title: 'CAD & VIRTUAL PROTOTYPING',
    description:
      '3D modelling, assembly design, digital prototyping and design visualisation.',
  },
  {
    code: '03',
    title: 'STRUCTURAL ENGINEERING',
    description:
      'Stress analysis, strain, deformation, structural integrity and failure analysis.',
  },
  {
    code: '04',
    title: 'THERMAL ENGINEERING',
    description:
      'Heat transfer, thermal management and temperature optimisation.',
  },
  {
    code: '05',
    title: 'FLUID MECHANICS & CFD',
    description:
      'Fluid flow analysis, pressure distribution and flow optimisation.',
  },
  {
    code: '06',
    title: 'MANUFACTURING ENGINEERING',
    description:
      'Design for manufacturing, additive manufacturing and process optimisation.',
  },
  {
    code: '07',
    title: 'AUTOMOTIVE ENGINEERING',
    description:
      'Vehicle systems, mobility solutions and automotive component development.',
  },
  {
    code: '08',
    title: 'ROBOTICS & AUTOMATION',
    description:
      'Mechanical mechanisms, robotic systems and automated engineering solutions.',
  },
];

export const RULES_LIST = [
  'All participants must register through the official event registration portal.',
  'The preliminary Engineering Olympiad is strictly individual.',
  'Every registered participant must attend the online quiz individually.',
  'The preliminary assessment will cover common engineering fundamentals and basic sciences.',
  'Shortlisted candidates will be informed through their registered email addresses.',
  'The idea-submission problem statement and prescribed template will be shared with shortlisted participants.',
  "Participants may participate individually or form teams during the idea-submission stage, subject to the organisers' guidelines.",
  'Team members must be selected exclusively from shortlisted participants.',
  'Only shortlisted participants or their approved teams are eligible for the final round.',
  'Participants must follow the prescribed submission guidelines and competition schedule.',
  'All submissions must be original and technically sound.',
  'The organising committee reserves the right to make final decisions regarding competition procedures and evaluation.',
];

export const EVALUATION_CRITERIA = {
  eyebrow: 'EVALUATION CRITERIA',
  heading: 'Judging weightage',
  description:
    'Participants will be evaluated based on their engineering knowledge, creativity, technical approach and ability to develop effective solutions.',
  rows: [
    { parameter: 'Problem Understanding', weightage: '15%' },
    { parameter: 'Innovation & Originality', weightage: '20%' },
    { parameter: 'Engineering Design', weightage: '20%' },
    { parameter: 'Technical Feasibility', weightage: '15%' },
    { parameter: 'Simulation & Analysis', weightage: '20%' },
    { parameter: 'Presentation & Demonstration', weightage: '10%' },
  ],
  total: { parameter: 'TOTAL', weightage: '100%' },
  note: '*Evaluation weightages are proposed and subject to approval by the organising committee.',
};

export const EVENT_DETAILS = [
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

export const AWARDS_CONTENT = {
  eyebrow: 'AWARDS & RECOGNITION',
  heading: 'Compete. Innovate. Get recognised.',
  subtitle:
    'Demonstrate your engineering capabilities and compete for exciting cash prizes.',
  tiers: [
    {
      medal: '🥇',
      title: 'WINNER',
      amount: '₹20,000',
      perk: 'Trophy + Certificate',
      borderClass: 'border-t-amber-400',
    },
    {
      medal: '🥈',
      title: 'FIRST RUNNER-UP',
      amount: '₹10,000',
      perk: 'Trophy + Certificate',
      borderClass: 'border-t-sky-500',
    },
    {
      medal: '🥉',
      title: 'SECOND RUNNER-UP',
      amount: '₹5,000',
      perk: 'Trophy + Certificate',
      borderClass: 'border-t-purple-500',
    },
  ],
  poolHeading: 'TOTAL PRIZE POOL',
  poolAmount: '₹35,000',
  poolNote: 'Participation certificates for eligible participants.',
};

export const WHY_PARTICIPATE_CONTENT = {
  eyebrow: 'WHY PARTICIPATE?',
  heading: 'CHALLENGE YOURSELF. SHOWCASE YOUR ENGINEERING.',
  points: [
    'Test your engineering fundamentals through a technical Olympiad.',
    'Develop innovative solutions to engineering problems.',
    'Explore advanced CAD modelling and virtual prototyping.',
    'Apply engineering principles to practical challenges.',
    'Gain exposure to simulation and design optimisation.',
    'Demonstrate your technical and analytical capabilities.',
    'Compete with talented engineering students.',
    'Win exciting cash prizes worth ₹35,000.',
  ],
};

export const FAQ_CONTENT = {
  eyebrow: 'GOOD TO KNOW',
  heading: 'Frequently asked questions',
  subtitle:
    'Everything you need to know about Simulathon 2027 rounds, eligibility, team formation, awards, and venue details.',
  items: [
    {
      id: 1,
      question: '1. Who can participate in Simulathon 2027?',
      answer:
        'Students eligible under the THIRAN 2027 event participation guidelines can register. Refer to the official registration portal for the confirmed eligibility requirements.',
    },
    {
      id: 2,
      question: '2. Is the preliminary round individual or team-based?',
      answer: 'The preliminary Engineering Olympiad is strictly individual.',
    },
    {
      id: 3,
      question: '3. What are the stages of the competition?',
      answer: 'The competition consists of three rounds:',
      bullets: [
        'Round 1 – Engineering Olympiad.',
        'Round 2 – Engineering Ideation & Design.',
        'Round 3 – Simulation & Hardware Challenge.',
      ],
    },
    {
      id: 4,
      question: '4. Can shortlisted participants form teams?',
      answer:
        "Yes. Team formation is permitted during the idea-submission stage, subject to the organisers' guidelines. All team members must be shortlisted participants.",
    },
    {
      id: 5,
      question: '5. How will participants receive the problem statement?',
      answer:
        'Shortlisted participants will receive the problem statement and prescribed submission template through their registered email addresses.',
    },
    {
      id: 6,
      question: '6. What technical skills are useful for this competition?',
      answer:
        'Knowledge of engineering fundamentals, mechanical design, CAD modelling, engineering simulation, analytical reasoning and problem-solving will be beneficial.',
    },
    {
      id: 7,
      question: '7. What is the total prize pool?',
      answer: 'The total prize pool is ₹35,000.',
      bullets: [
        'Winner – ₹20,000.',
        'First Runner-Up – ₹10,000.',
        'Second Runner-Up – ₹5,000.',
      ],
    },
    {
      id: 8,
      question: '8. Where will the final round take place?',
      answer:
        'The final round will be conducted offline at Sri Eshwar College of Engineering, Coimbatore.',
    },
  ],
};

export const FINAL_CTA_CONTENT = {
  heading: 'READY TO ENGINEER THE EXTRAORDINARY?',
  paragraphs: [
    'Your engineering knowledge is your foundation. Your creativity is your advantage. Your innovation is your identity.',
    'Step into Simulathon 2027 and demonstrate what you can create when engineering meets imagination.',
  ],
  tagline: 'IDEATE. DESIGN. SIMULATE. INNOVATE.',
  date: '28 JANUARY 2027',
  ctaLabel: 'REGISTER NOW',
  organiserLine1: 'Organised by the Department of Mechanical Engineering',
  organiserLine2: 'Sri Eshwar College of Engineering, Coimbatore.',
  coordinators: [
    {
      role: 'Faculty coordinator',
      name: 'Mr. S. Gowtham',
      phone: '+91 96593 99667',
    },
    {
      role: 'Student coordinator',
      name: 'Mr. A. Gokul',
      phone: '+91 63813 05506',
    },
  ],
};
