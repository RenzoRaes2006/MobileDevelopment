// Puts a demo for TODAY online: five made-up shops around the AP campus (two bakers, two supermarkets and a
// restaurant, at about 0.6, 0.9, 2, 3 and 7 km), each with packages with a real photo (see seed-photos/demo/CREDITS.md).
// Use it to show the whole app: the list, the filters, "Laatste ronde", the map and the detail.
//
// Run from the repo root (PowerShell), with the demo password in an environment variable, never in a file in git:
//   $env:DEMO_PASSWORD=...
//   node scripts/seed-demo.mjs          -> creates the demo merchants (only the first time), their shops and today's packages
//   node scripts/seed-demo.mjs --clean  -> only removes the packages of the demo merchants (accounts and shops stay)
//
// The pick-up times depend on the moment you run it: a few packages close within the hour (for "Laatste ronde"),
// the rest later this evening. So run it shortly before a demo; it first removes the old demo packages.
// The demo merchants are separate accounts (demo-...@laatsteronde.test) with made-up names. They own only demo data,
// so all their packages are removed and made again. The API key is read from app/google-services.json (not in git).
import { readFileSync } from 'node:fs';

const googleServices = JSON.parse(readFileSync(new URL('../app/google-services.json', import.meta.url)));
const API_KEY = googleServices.client[0].api_key[0].current_key;
const PROJECT = googleServices.project_info.project_id;
const DOCS = `projects/${PROJECT}/databases/(default)/documents`;
const FIRESTORE = `https://firestore.googleapis.com/v1/${DOCS}`;
const AUTH = 'https://identitytoolkit.googleapis.com/v1/accounts';

const onlyClean = process.argv.includes('--clean');
const password = process.env.DEMO_PASSWORD;
if (!password) { console.error('Set the environment variable DEMO_PASSWORD'); process.exit(2); }

const photo = (file) => readFileSync(new URL(`./seed-photos/demo/${file}`, import.meta.url)).toString('base64');

// --- The demo: made-up shops on real streets, without a house number, so no shop points at a real house.
// [closes] is when the pick-up window ends: 'soon' is within the hour ("Laatste ronde"), 'later' is this evening.
const DEMO = [
  {
    email: 'demo-korenaar@laatsteronde.test',
    shop: { name: 'Bakkerij De Korenaar', category: 'bakker', street: 'Londenstraat', postcode: '2000', municipality: 'Antwerpen', latitude: 51.2311502, longitude: 4.4071639 },
    packages: [
      { title: 'Broodmand van de dag', description: 'Twee of drie broden van vandaag: wit, bruin of meergranen, wat er overblijft.', price: 400, original: 1200, quantity: 6, closes: 'soon', photo: 'brood.jpg' },
      { title: 'Koffiekoeken', description: 'Een zak met vijf koffiekoeken: croissants, chocoladebroodjes en wat er nog ligt.', price: 350, original: 1050, quantity: 4, closes: 'later', photo: 'koffiekoeken.jpg' },
      { title: 'Stokbroden', description: 'Drie stokbroden van vanmiddag. Lekker opgewarmd in de oven.', price: 250, original: 750, quantity: 3, closes: 'later', photo: 'stokbrood.jpg' }
    ]
  },
  {
    email: 'demo-eilandje@laatsteronde.test',
    shop: { name: 'Buurtsuper Eilandje', category: 'supermarkt', street: 'Kattendijkdok-Westkaai', postcode: '2000', municipality: 'Antwerpen', latitude: 51.232859, longitude: 4.4050854 },
    packages: [
      { title: 'Groentenpakket', description: 'Groenten die morgen niet meer mooi genoeg zijn voor het rek: wortels, prei, paprika en meer.', price: 500, original: 1500, quantity: 5, closes: 'later', photo: 'wortels.jpg' },
      { title: 'Fruitpakket', description: 'Bananen en ander fruit dat snel op moet.', price: 300, original: 900, quantity: 2, closes: 'soon', photo: 'bananen.jpg' },
      { title: 'Broodjes van vandaag', description: 'Drie belegde broodjes uit de koeltoog, vandaag gemaakt.', price: 450, original: 1200, quantity: 3, closes: 'soon', photo: 'broodjes.jpg' }
    ]
  },
  {
    email: 'demo-nonnarosa@laatsteronde.test',
    shop: { name: 'Trattoria Nonna Rosa', category: 'restaurant', street: 'Nationalestraat', postcode: '2000', municipality: 'Antwerpen', latitude: 51.216371, longitude: 4.3992839 },
    packages: [
      { title: 'Pizza van de avond', description: 'Een pizza die over is na de avondservice. Neem je eigen doos mee als je kan.', price: 600, original: 1800, quantity: 4, closes: 'later', photo: 'pizza.jpg' },
      { title: 'Lasagne voor twee', description: 'Een schotel lasagne voor twee personen, thuis nog tien minuten in de oven.', price: 700, original: 2000, quantity: 1, closes: 'later', photo: 'lasagne.jpg' }
    ]
  },
  {
    email: 'demo-zoetenzout@laatsteronde.test',
    shop: { name: 'Patisserie Zoet & Zout', category: 'bakker', street: 'Draakplaats', postcode: '2018', municipality: 'Antwerpen', latitude: 51.2060649, longitude: 4.4327079 },
    packages: [
      { title: 'Taartjesbox', description: 'Vier taartjes of cupcakes uit de toonbank van vandaag.', price: 500, original: 1600, quantity: 3, closes: 'later', photo: 'cupcakes.jpg' },
      { title: 'Appeltaart', description: 'Een halve appeltaart van vandaag.', price: 450, original: 1400, quantity: 2, closes: 'soon', photo: 'appeltaart.jpg' }
    ]
  },
  {
    email: 'demo-versmarkt@laatsteronde.test',
    shop: { name: 'Versmarkt Wilrijk', category: 'supermarkt', street: 'Boomsesteenweg', postcode: '2610', municipality: 'Wilrijk', latitude: 51.169278, longitude: 4.3863302 },
    packages: [
      { title: 'Dessertpakket', description: 'Cake en desserts uit de koeling die vandaag op moeten.', price: 400, original: 1100, quantity: 3, closes: 'later', photo: 'appelcake.jpg' },
      { title: 'Verrassingspakket', description: 'Een mix van wat er vandaag overblijft. Zonder foto: zo zie je ook hoe dat eruitziet.', price: 350, original: 1000, quantity: 5, closes: 'later' }
    ]
  }
];

// --- Times: the app compares "HH:mm" text and uses the date of today in Belgium.
const BELGIUM = 'Europe/Brussels';
const now = new Date();
const today = now.toLocaleDateString('sv-SE', { timeZone: BELGIUM }); // "yyyy-MM-dd"
const [hourNow, minuteNow] = new Intl.DateTimeFormat('en-GB', { timeZone: BELGIUM, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
  .format(now).split(':').map(Number);
const minutesNow = hourNow * 60 + minuteNow;
const LAST_MINUTE = 23 * 60 + 59; // a window must end today: the rules want pickupFrom < pickupTo as "HH:mm"
const asTime = (minutes) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
const quarter = (minutes) => Math.ceil(minutes / 15) * 15;

/** 'soon': started half an hour ago, ends in about an hour (long enough to run a whole demo). 'later': starts in an hour, lasts three hours. */
function windowFor(closes) {
  if (closes === 'soon') {
    return { from: asTime(Math.max(quarter(minutesNow) - 30, 0)), to: asTime(Math.min(quarter(minutesNow) + 60, LAST_MINUTE)) };
  }
  const from = Math.min(quarter(minutesNow) + 60, LAST_MINUTE - 30);
  return { from: asTime(from), to: asTime(Math.min(from + 180, LAST_MINUTE)) };
}

// --- Firebase over REST: the same rules apply as in the app.
async function auth(action, email) {
  const response = await fetch(`${AUTH}:${action}?key=${API_KEY}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password, returnSecureToken: true })
  });
  return { status: response.status, json: await response.json() };
}

/** Signs in; the first time the account does not exist yet, so it is made. */
async function signInOrSignUp(email) {
  const signIn = await auth('signInWithPassword', email);
  if (signIn.status === 200) return { token: signIn.json.idToken, uid: signIn.json.localId, email, isNew: false };
  const signUp = await auth('signUp', email);
  if (signUp.status === 200) return { token: signUp.json.idToken, uid: signUp.json.localId, email, isNew: true };
  // EMAIL_EXISTS here means the account exists but DEMO_PASSWORD is not its password.
  throw new Error(`Cannot sign in or sign up ${email}: ${signUp.json.error?.message}`);
}

async function firestore(token, path, body) {
  const response = await fetch(`${FIRESTORE}${path}`, {
    method: body ? 'POST' : 'GET',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    body: body ? JSON.stringify(body) : undefined
  });
  return { status: response.status, json: await response.json() };
}

async function commit(merchant, writes, what) {
  const { status, json } = await firestore(merchant.token, ':commit', { writes });
  if (status !== 200) throw new Error(`${what} refused for ${merchant.email}: HTTP ${status} ${json.error?.message ?? ''}`);
}

const text = (value) => ({ stringValue: value });

/** The profile with the role "merchant", as the app makes it when someone registers. Made only once. */
async function ensureProfile(merchant, shopName) {
  const { status } = await firestore(merchant.token, `/users/${merchant.uid}`);
  if (status === 200) return;
  const fields = { name: text(`Demo · ${shopName}`), email: text(merchant.email), role: text('merchant') };
  await commit(merchant, [{ update: { name: `${DOCS}/users/${merchant.uid}`, fields }, currentDocument: { exists: false } }], 'Profile');
}

/** The shop under shops/{uid}, written again every run so a change in this file shows up. */
async function saveShop(merchant, shop) {
  const fields = {
    ownerId: text(merchant.uid), name: text(shop.name), category: text(shop.category), street: text(shop.street),
    houseNumber: text(''), postcode: text(shop.postcode), municipality: text(shop.municipality),
    latitude: { doubleValue: shop.latitude }, longitude: { doubleValue: shop.longitude }
  };
  await commit(merchant, [{ update: { name: `${DOCS}/shops/${merchant.uid}`, fields } }], 'Shop');
}

/** Removes all packages of this demo merchant (of every day). Returns how many. */
async function removePackages(merchant) {
  const where = { fieldFilter: { field: { fieldPath: 'ownerId' }, op: 'EQUAL', value: text(merchant.uid) } };
  const { json } = await firestore(merchant.token, ':runQuery', { structuredQuery: { from: [{ collectionId: 'packages' }], where } });
  const ids = json.filter((row) => row.document).map((row) => row.document.name.split('/').pop());
  if (ids.length > 0) await commit(merchant, ids.map((id) => ({ delete: `${DOCS}/packages/${id}` })), 'Removing packages');
  return ids.length;
}

/** One package write, with the server time as createdAt (the rules ask for it). */
function packageWrite(merchant, pack) {
  const { from, to } = windowFor(pack.closes);
  const fields = {
    ownerId: text(merchant.uid), shopId: text(merchant.uid), title: text(pack.title), description: text(pack.description),
    priceCents: { integerValue: pack.price }, originalPriceCents: { integerValue: pack.original },
    quantity: { integerValue: pack.quantity }, pickupDate: text(today), pickupFrom: text(from), pickupTo: text(to),
    visible: { booleanValue: true }
  };
  if (pack.photo) fields.photoBase64 = text(photo(pack.photo));
  return {
    write: {
      update: { name: `${DOCS}/packages/${crypto.randomUUID()}`, fields },
      updateTransforms: [{ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' }]
    },
    label: `${pack.title} ${from}-${to}`
  };
}

if (!onlyClean && minutesNow > 22 * 60) {
  console.log('Note: it is after 22:00, so the pick-up windows are short (they must end before midnight).');
}

for (const demo of DEMO) {
  const merchant = await signInOrSignUp(demo.email);
  console.log(`\n${demo.shop.name}${merchant.isNew ? ' (new demo account)' : ''}`);
  console.log(`  removed ${await removePackages(merchant)} old package(s)`);
  if (onlyClean) continue;
  await ensureProfile(merchant, demo.shop.name);
  await saveShop(merchant, demo.shop);
  // One write per package, so one refused package does not stop the rest.
  for (const pack of demo.packages) {
    const { write, label } = packageWrite(merchant, pack);
    const { status } = await firestore(merchant.token, ':commit', { writes: [write] });
    console.log(`  ${status === 200 ? 'ok      ' : `REFUSED (HTTP ${status})`} ${label}`);
  }
}
console.log(onlyClean ? '\nDemo packages removed.' : `\nDone: demo for ${today}. Open the app as a customer.`);
