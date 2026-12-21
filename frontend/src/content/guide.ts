/*
 * The city-guide text of the site, taken from the Coimbatore city guide research (December 2026).
 * Only general facts live here: anything that changes (hours, prices, phone numbers, showtimes,
 * deadlines) is left out on purpose and comes from the database with its own "checked on" date.
 */

export const RESEARCH = "Coimbatore city guide research, December 2026";

export interface Fact {
  title: string;
  text: string;
}

/** A link to a page of ours, or a Google Maps search when we have nothing listed yet. */
export interface GuideLink {
  label: string;
  to?: string;
  mapSearch?: string;
}

export const OVERVIEW =
  "Coimbatore, or Kovai, is a large industrial, education and healthcare city in western Tamil Nadu, in the " +
  "Kongu region at the foot of the Western Ghats. It is known for textiles, pumps and motors, engineering and " +
  "manufacturing, for its many colleges and hospitals, and for traditional Kongu cooking.";

export const CITY_THEMES: Fact[] = [
  { title: "City identity", text: "Kovai, western Tamil Nadu, the Kongu region; an industrial and education hub." },
  { title: "Industry", text: "Textiles, pumps and motors, machinery, auto components, foundries, jewellery and engineering." },
  { title: "Technology", text: "IT parks, software companies, engineering firms, startups, coworking and tech events." },
  { title: "Education", text: "Schools, universities, engineering, arts and science, medicine, agriculture, law, nursing and skill training." },
  { title: "Healthcare", text: "Multispeciality and teaching hospitals, eye care, trauma care, diagnostics and clinics." },
  { title: "Tourism", text: "Museums, temples, parks, lakes, waterfalls, hill stations, wildlife and day trips." },
  { title: "Local specialities", text: "Kongu food, filter coffee, textile shopping, Coimbatore wet grinders and Kovai Cora Cotton." },
];

export const FOOD_CULTURE: string[] = [
  "Kongu-style meals and short-grain biryani: ask whether it is made with seeraga samba rice.",
  "Mutton chukka, country chicken (nattu kozhi), pallipalayam chicken, kari dosa and egg kalakki.",
  "Arisi paruppu sadam, kollu rasam and traditional banana-leaf meals.",
  "Ghee roast, ghee podi dosa, sambar idli, pongal, vadai and filter coffee.",
  "Parotta, bun parotta, salna and mess-style lunches.",
  "Kerala-style appam, puttu, fish curry and Malabar parotta. Seafood is easy to find, though the city is inland.",
  "Bakeries, puffs, cakes, sweets, tea and coffee shops are part of everyday life.",
];

/** City pages of the ordering and booking sites. We link to them; we never copy their prices or ratings. */
export const FOOD_SITES: { label: string; href: string }[] = [
  { label: "Zomato Coimbatore", href: "https://www.zomato.com/coimbatore" },
  { label: "Swiggy Coimbatore", href: "https://www.swiggy.com/city/coimbatore" },
  { label: "Swiggy Dineout Coimbatore", href: "https://www.swiggy.com/dineout/coimbatore" },
  { label: "District dining, Coimbatore", href: "https://www.district.in/dining/coimbatore/restaurants" },
];

export const STAY_TYPES: string[] = [
  "Luxury and premium hotels", "Business and airport hotels", "Mid-range hotels", "Budget hotels and lodges",
  "Hostels and student stays", "Service apartments", "Homestays and guest houses",
  "Resorts, farm stays and weekend cottages",
];

export const STAY_SITES: { label: string; href: string }[] = [
  { label: "Hotels in Coimbatore on Google Maps", href: "https://www.google.com/maps/search/?api=1&query=Hotels+in+Coimbatore" },
  { label: "Booking.com Coimbatore", href: "https://www.booking.com/city/in/coimbatore.html" },
];

export interface Itinerary {
  title: string;
  stops: GuideLink[];
  note?: string;
}

export const ITINERARIES: Itinerary[] = [
  {
    title: "Half-day heritage walk",
    stops: [
      { label: "Gass Forest Museum", to: "/p/gass-forest-museum" },
      { label: "Gedee Car Museum", to: "/p/gedee-car-museum" },
      { label: "Town Hall markets", to: "/areas/town-hall" },
      { label: "A tiffin meal", to: "/food?category=restaurant" },
    ],
  },
  {
    title: "Family day out",
    stops: [
      { label: "Regional Science Centre", to: "/p/regional-science-centre" },
      { label: "V.O.C. Park and Zoo", to: "/p/v-o-c-park-and-zoo" },
      { label: "A mall and a film", to: "/shopping?category=malls" },
    ],
  },
  {
    title: "Temple circuit",
    stops: [
      { label: "Perur", to: "/p/perur-pateeswarar-temple" },
      { label: "Marudhamalai", to: "/p/marudhamalai-temple" },
      { label: "Eachanari", to: "/p/eachanari-vinayagar-temple" },
      { label: "Koniamman", to: "/p/koniamman-temple" },
    ],
    note: "The temples are in different directions from the centre: plan the order on a map first.",
  },
  {
    title: "Nature day",
    stops: [
      { label: "Kovai Kutralam (Siruvani Waterfalls)", to: "/p/siruvani-waterfalls" },
      { label: "Anaikatti", to: "/p/anaikatti" },
    ],
    note: "Forest access depends on the season, the weather and forest department rules. Check before you go.",
  },
  {
    title: "Weekend trip",
    stops: [
      { label: "Aliyar Dam", to: "/p/aliyar-dam" },
      { label: "Monkey Falls", to: "/p/monkey-falls" },
      { label: "Valparai", to: "/p/valparai" },
    ],
    note: "These are district trips outside the city, not city-centre stops.",
  },
  {
    title: "Shopping and food",
    stops: [
      { label: "Cross Cut Road", to: "/p/cross-cut-road" },
      { label: "Oppanakara Street", to: "/p/oppanakara-street" },
      { label: "R.S. Puram", to: "/areas/rs-puram" },
    ],
    note: "End with local sweets and a Kongu meal.",
  },
];

export const SHOPPING_FOR: GuideLink[] = [
  { label: "Sarees and cotton", mapSearch: "Saree shops in Coimbatore" },
  { label: "Jewellery", mapSearch: "Jewellery shops in Coimbatore" },
  { label: "Footwear and bags", mapSearch: "Footwear shops in Coimbatore" },
  { label: "Electronics and mobiles", mapSearch: "Electronics shops in Coimbatore" },
  { label: "Furniture and home", mapSearch: "Furniture shops in Coimbatore" },
  { label: "Books and stationery", mapSearch: "Bookshops in Coimbatore" },
  { label: "Supermarkets and organic food", mapSearch: "Supermarkets in Coimbatore" },
  { label: "Kovai Cora Cotton", mapSearch: "Kovai Cora Cotton sarees Coimbatore" },
  { label: "Wet grinders", mapSearch: "Wet grinder showroom Coimbatore" },
];

export const SCHOOL_BOARDS =
  "Coimbatore has CBSE, ICSE / CISCE, Tamil Nadu State Board, Matriculation, Anglo-Indian and international " +
  "schools; government, corporation, aided and private schools; residential schools, kindergartens and special " +
  "education. The school pages here are a starting list: always confirm the board, classes and admissions with " +
  "the school itself.";

export const TRAINING_SEGMENTS: Fact[] = [
  { title: "Software development", text: "C, C++, Java, Python, JavaScript, React, Node, full-stack and mobile." },
  { title: "AI and data", text: "Data analytics, data science, machine learning and generative AI." },
  { title: "Cloud and DevOps", text: "AWS, Azure, GCP, Docker, Kubernetes and CI/CD." },
  { title: "Cybersecurity", text: "Networking, security basics, ethical hacking, SOC and cloud security." },
  { title: "Software testing", text: "Manual and automation testing, Selenium, API and performance testing." },
  { title: "GATE and technical exams", text: "CSE, ECE, mechanical, civil and other engineering streams." },
  { title: "Government exams", text: "UPSC, TNPSC, SSC, banking, railways and other recruitment exams." },
  { title: "Medical entrance", text: "NEET and allied entrance preparation." },
  { title: "Languages and overseas tests", text: "IELTS, TOEFL, OET, GRE, German, Japanese and spoken English." },
  { title: "Accounting and business", text: "Tally, GST, taxation, Excel and finance." },
  { title: "Design", text: "UI/UX, graphic design, 3D, animation and video editing." },
  { title: "Industrial trades", text: "CNC, PLC, CAD/CAM, robotics, automation and welding." },
  { title: "Professional skills", text: "Aptitude, communication, interviews and public speaking." },
];

export const CAREER_PATHS: string[] = [
  "Local jobs and internships", "Campus placement drives", "Apprenticeships and industrial training",
  "Career fairs and job expos", "Startup hiring", "Freelance and contract work",
  "Return-to-work and skill programmes for women", "Government employment and training schemes",
];

export const OTHER_ENTERTAINMENT: GuideLink[] = [
  { label: "Theatre and drama", mapSearch: "Drama theatre Coimbatore" },
  { label: "Live music", mapSearch: "Live music venues Coimbatore" },
  { label: "Gaming cafes and bowling", mapSearch: "Bowling and gaming Coimbatore" },
  { label: "Indoor play centres", mapSearch: "Indoor play area Coimbatore" },
  { label: "Escape rooms and VR", mapSearch: "Escape room Coimbatore" },
  { label: "Art exhibitions", mapSearch: "Art gallery Coimbatore" },
];

export const HEALTH_NOTE =
  "This is a directory, not medical advice. We do not show doctors' availability, emergency capacity or " +
  "treatment claims. Contact the hospital directly, and in an emergency call 112.";

export interface Helpline {
  number: string;
  name: string;
}

/**
 * Checked on 17 December 2026 against the official pages in HELPLINE_SOURCES: 112 on 112.gov.in,
 * 1950 on the Election Commission voter portal, the rest on the Coimbatore district helpline page.
 */
export const HELPLINES: Helpline[] = [
  { number: "112", name: "All emergencies" },
  { number: "100", name: "Police control room" },
  { number: "101", name: "Fire and rescue" },
  { number: "108", name: "Accidents" },
  { number: "1077", name: "Disaster helpline" },
  { number: "1091", name: "Women crisis response" },
  { number: "1098", name: "Child helpline" },
  { number: "1930", name: "Cybercrime reporting" },
  { number: "1950", name: "Voter helpline" },
];

export const HELPLINES_CHECKED = "17 Dec 2026";

export const HELPLINE_SOURCES: { label: string; href: string }[] = [
  { label: "Coimbatore district helplines", href: "https://coimbatore.nic.in/helpline/" },
  { label: "112 India (ERSS)", href: "https://112.gov.in/" },
  { label: "Election Commission voter portal", href: "https://voters.eci.gov.in/" },
];

export const TRANSPORT_MODES: Fact[] = [
  { title: "Airport", text: "Coimbatore International Airport, with taxis and parking." },
  { title: "Rail", text: "Coimbatore Junction, Coimbatore North, Podanur Junction, Mettupalayam and Pollachi stations." },
  { title: "Bus", text: "Gandhipuram, Singanallur and Ukkadam bus stands, with city buses and buses to other towns." },
  { title: "Last mile", text: "Auto-rickshaws, app taxis, local cabs, car rental and two-wheeler rental." },
  { title: "Main roads", text: "Avinashi Road (NH 544), Sathy Road, Mettupalayam Road, Trichy Road and Pollachi Road." },
];

export const METRO_NOTE =
  "Coimbatore has no metro in service. Announcements about a metro project have changed over the years, so we " +
  "will only show one once an official launch notice is published.";

export const SERVICE_GROUPS: Fact[] = [
  { title: "Government", text: "Corporation zone offices, taluk offices, e-Sevai centres and registration offices." },
  { title: "Police and safety", text: "Police stations, traffic police, women police stations, fire and rescue." },
  { title: "Money and post", text: "Banks, ATMs, insurance, post offices and couriers." },
  { title: "Home and vehicles", text: "Electricians, plumbers, AC and appliance repair, workshops and tyre shops." },
  { title: "Family and pets", text: "Daycare, tuition, senior care, vets, pet shops and animal welfare." },
  { title: "Weddings and events", text: "Marriage halls, catering, photographers, decorators and planners." },
];
