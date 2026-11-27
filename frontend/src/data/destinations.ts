// GENERATED from data/destinations/destinations.json (the AI service's dataset). Display data only: used for the public
// landing page, quick-pick chips, trip photos and map pins. Images are hot-linked from Wikimedia Commons (licences vary).
// Regenerate with the dataset build script; do not hand-edit coordinates.
export interface CatalogDestination {
  id: string
  name: string
  state: string
  latitude: number
  longitude: number
  imageUrl: string
  nearestHub: string
  budgetTier: string
  idealDays: [number, number]
  tagline: string
}

export const DESTINATIONS: CatalogDestination[] = [
  {
    id: 'rishikesh',
    name: 'Rishikesh',
    state: 'Uttarakhand',
    latitude: 30.10833,
    longitude: 78.29722,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Trayambakeshwar_Temple_VK.jpg?width=960',
    nearestHub: 'Jolly Grant (Dehradun) airport about 35 km; Rishikesh and Haridwar railway stations',
    budgetTier: 'MINIMUM',
    idealDays: [2, 5],
    tagline: 'Riverside town on the Ganga known for yoga, meditation retreats, temples, rafting and a calm, spiritual atmosphere.',
  },
  {
    id: 'munnar',
    name: 'Munnar',
    state: 'Kerala',
    latitude: 10.08917,
    longitude: 77.05972,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Munnar_Overview.jpg?width=960',
    nearestHub: 'Cochin International Airport about 110 km; Aluva and Ernakulam railway stations',
    budgetTier: 'RECOMMENDED',
    idealDays: [2, 4],
    tagline: 'Tea-covered hills with cool weather, waterfalls and viewpoints; a peaceful base that pairs well with Kerala backwaters and wildlife reserves.',
  },
  {
    id: 'coorg',
    name: 'Coorg',
    state: 'Karnataka',
    latitude: 12.4208,
    longitude: 75.7397,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Tadiandamol_Valley,_Western_Ghats.jpg?width=960',
    nearestHub: 'Mysuru airport and railway station about 120 km; Kannur airport',
    budgetTier: 'RECOMMENDED',
    idealDays: [2, 4],
    tagline: 'Coffee-plantation hills with misty viewpoints, waterfalls and homestays; a quiet nature retreat reachable from Bengaluru and Mysuru.',
  },
  {
    id: 'jaipur',
    name: 'Jaipur',
    state: 'Rajasthan',
    latitude: 26.915,
    longitude: 75.82,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/East_facade_Hawa_Mahal_Jaipur_from_ground_level_(July_2022)_-_img_01.jpg?width=960',
    nearestHub: 'Jaipur International Airport (JAI); Jaipur Junction railway station',
    budgetTier: 'RECOMMENDED',
    idealDays: [2, 4],
    tagline: 'The Pink City: forts, palaces, bazaars and craft traditions, easy to pair with Udaipur or Jodhpur.',
  },
  {
    id: 'udaipur',
    name: 'Udaipur',
    state: 'Rajasthan',
    latitude: 24.58,
    longitude: 73.68,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Evening_view,_City_Palace,_Udaipur.jpg?width=960',
    nearestHub: 'Maharana Pratap Airport (Dabok); Udaipur City railway station',
    budgetTier: 'COMFORTABLE',
    idealDays: [2, 4],
    tagline: 'Lake city with palaces, boat rides, rooftop dining and a more relaxed, romantic mood than other Rajasthan cities.',
  },
  {
    id: 'leh_ladakh',
    name: 'Leh-Ladakh',
    state: 'Ladakh',
    latitude: 34.15287,
    longitude: 77.57726,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Leh_City_seen_from_Shanti_Stupa.JPG?width=960',
    nearestHub: 'Kushok Bakula Rimpochee Airport (Leh); road access via Manali or Srinagar in summer',
    budgetTier: 'COMFORTABLE',
    idealDays: [6, 10],
    tagline: 'High-altitude desert with monasteries, mountain passes, blue lakes and dramatic landscapes.',
  },
  {
    id: 'hampi',
    name: 'Hampi',
    state: 'Karnataka',
    latitude: 15.33444,
    longitude: 76.46222,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Wide_angle_of_Galigopuram_of_Virupaksha_Temple,_Hampi_(04)_(cropped).jpg?width=960',
    nearestHub: 'Hosapete (Vijayanagara) railway station about 13 km',
    budgetTier: 'MINIMUM',
    idealDays: [2, 3],
    tagline: 'Boulder-strewn landscape with the ruins of the Vijayanagara empire: temples, bazaars and royal enclosures, plus bouldering and sunsets over the Tungabhadra.',
  },
  {
    id: 'varanasi',
    name: 'Varanasi',
    state: 'Uttar Pradesh',
    latitude: 25.31889,
    longitude: 83.01278,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Dashashwamedh_Ghat_Varanasi.jpg?width=960',
    nearestHub: 'Lal Bahadur Shastri Airport; Varanasi Junction railway station',
    budgetTier: 'MINIMUM',
    idealDays: [2, 4],
    tagline: 'One of the oldest living cities: riverfront ghats, evening rituals, temples and narrow lanes.',
  },
  {
    id: 'goa',
    name: 'Goa',
    state: 'Goa',
    latitude: 15.5,
    longitude: 73.83,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/BeachFun.jpg?width=960',
    nearestHub: 'Dabolim (GOI) and Manohar International (GOX) airports; Madgaon railway station',
    budgetTier: 'RECOMMENDED',
    idealDays: [3, 6],
    tagline: 'Coastal state with lively north-coast beaches, quieter southern beaches, Portuguese-era churches and old quarters, seafood and a relaxed pace.',
  },
  {
    id: 'manali',
    name: 'Manali',
    state: 'Himachal Pradesh',
    latitude: 32.243177,
    longitude: 77.189246,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Manali_City.jpg?width=960',
    nearestHub: 'Bhuntar (Kullu-Manali) airport about 50 km; Chandigarh by road',
    budgetTier: 'RECOMMENDED',
    idealDays: [4, 7],
    tagline: 'Himalayan valley town with pine forests, river walks, snow in winter and a base for adventure sports and high mountain passes in summer.',
  },
  {
    id: 'andaman',
    name: 'Andaman Islands (Havelock)',
    state: 'Andaman and Nicobar Islands',
    latitude: 11.96,
    longitude: 93.0,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Havelock_Island,_Radhanagar_Beach,_Andaman_Islands.jpg?width=960',
    nearestHub: 'Veer Savarkar International Airport (Port Blair), then ferry to Havelock (Swaraj Dweep)',
    budgetTier: 'COMFORTABLE',
    idealDays: [5, 8],
    tagline: 'Island group with clear water, coral reefs, snorkelling and diving, and white-sand beaches.',
  },
  {
    id: 'alleppey',
    name: 'Alleppey (Alappuzha) Backwaters',
    state: 'Kerala',
    latitude: 9.49,
    longitude: 76.33,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Alappuzha_Boat_Beauty_W.jpg?width=960',
    nearestHub: 'Alappuzha railway station; Cochin International Airport about 85 km',
    budgetTier: 'RECOMMENDED',
    idealDays: [2, 4],
    tagline: 'Palm-fringed backwater canals, village life seen from a slow houseboat or canoe, Kerala meals and a calm beach.',
  },
  {
    id: 'darjeeling',
    name: 'Darjeeling',
    state: 'West Bengal',
    latitude: 27.0375,
    longitude: 88.26306,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/DarjeelingTrainFruitshop_(2).jpg?width=960',
    nearestHub: 'Bagdogra airport about 65 km; New Jalpaiguri railway station',
    budgetTier: 'RECOMMENDED',
    idealDays: [3, 5],
    tagline: 'Hill town with tea gardens, toy-train heritage and views of Kanchenjunga on clear days.',
  },
  {
    id: 'gokarna',
    name: 'Gokarna',
    state: 'Karnataka',
    latitude: 14.55,
    longitude: 74.31667,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Delight_india.jpg?width=960',
    nearestHub: 'Gokarna Road railway station about 10 km; Goa airports about 140 km',
    budgetTier: 'MINIMUM',
    idealDays: [2, 4],
    tagline: 'A temple town with a string of quieter beaches reached by road or a coastal trek, backpacker cafes and a slower pace than Goa.',
  },
  {
    id: 'spiti_valley',
    name: 'Spiti Valley',
    state: 'Himachal Pradesh',
    latitude: 32.24694,
    longitude: 78.05222,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Spiti_River_Kaza_Himachal_Jun18_D72_7232.jpg?width=960',
    nearestHub: 'No airport or railway in the valley: by road from Shimla or Manali; nearest airport Bhuntar (Kullu)',
    budgetTier: 'RECOMMENDED',
    idealDays: [6, 10],
    tagline: 'A high-altitude cold desert of monasteries, stark valleys and tiny villages, reached by long mountain roads.',
  },
  {
    id: 'pondicherry',
    name: 'Pondicherry (Puducherry)',
    state: 'Puducherry',
    latitude: 11.93401,
    longitude: 79.82903,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Pondicherry-Rock_beach_aerial_view.jpg?width=960',
    nearestHub: 'Puducherry Airport (limited flights); Chennai about 150 km; Villupuram Junction',
    budgetTier: 'RECOMMENDED',
    idealDays: [2, 4],
    tagline: 'A coastal town with a French-era quarter, cafes, a seafront promenade and the nearby Auroville community.',
  },
  {
    id: 'rann_of_kutch',
    name: 'Rann of Kutch',
    state: 'Gujarat',
    latitude: 23.83,
    longitude: 69.68,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/White_Rann_of_Kutch.jpg?width=960',
    nearestHub: 'Bhuj airport and railway station, about 80 km from Dhordo',
    budgetTier: 'RECOMMENDED',
    idealDays: [2, 4],
    tagline: 'A vast white salt desert that glows at sunset and under a full moon, with Kutch craft villages and a festival season of tent stays.',
  },
  {
    id: 'shillong_cherrapunji',
    name: 'Shillong & Cherrapunji',
    state: 'Meghalaya',
    latitude: 25.58222,
    longitude: 91.89444,
    imageUrl: 'https://commons.wikimedia.org/wiki/Special:FilePath/Elephant_Falls_II,_Shillong.jpg?width=960',
    nearestHub: 'Guwahati airport and railway station about 100 km; Shillong Airport (limited flights)',
    budgetTier: 'RECOMMENDED',
    idealDays: [3, 5],
    tagline: 'Rolling hills, waterfalls, living root bridges and a cafe-and-music town in Meghalaya.',
  },
]

const norm = (s: string) => s.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim()

/** Finds the curated destination a free-text trip destination refers to (for example "Munnar, Kerala" or "Leh"). */
export function findDestination(name: string | null | undefined): CatalogDestination | undefined {
  if (!name) return undefined
  const n = norm(name)
  if (!n) return undefined
  const words = n.split(' ')
  return DESTINATIONS.find((d) => {
    const dn = norm(d.name)
    return dn === n || n.includes(dn) || dn.includes(n) || dn.split(' ').some((w) => w.length > 3 && words.includes(w))
  })
}
