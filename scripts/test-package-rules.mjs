// Tests the Firestore rules of the collection "packages" on the live Firebase project.
// It signs in with real test accounts and tries to write, so it needs internet and the published rules.
//
// Run from the repo root (PowerShell), with the passwords in environment variables, never in a file:
//   $env:CUSTOMER_EMAIL=...; $env:CUSTOMER_PASSWORD=...
//   $env:MERCHANT_EMAIL=...; $env:MERCHANT_PASSWORD=...
//   $env:OTHER_MERCHANT_EMAIL=...; $env:OTHER_MERCHANT_PASSWORD=...   (optional: a second merchant that already exists)
//   node scripts/test-package-rules.mjs
//
// The script never registers an account. Without a second merchant the cases that need one are skipped.
//
// The API key is read from app/google-services.json (that file is not in git). The documents
// the script makes are deleted at the end.
import { readFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';

const googleServices = JSON.parse(readFileSync(new URL('../app/google-services.json', import.meta.url)));
const API_KEY = googleServices.client[0].api_key[0].current_key;
const PROJECT = googleServices.project_info.project_id;
const DOCS = `projects/${PROJECT}/databases/(default)/documents`;
const FIRESTORE = `https://firestore.googleapis.com/v1/${DOCS}`;

function env(name) {
  const value = process.env[name];
  if (!value) { console.error(`Set the environment variable ${name}`); process.exit(2); }
  return value;
}

async function identity(action, body) {
  const response = await fetch(`https://identitytoolkit.googleapis.com/v1/accounts:${action}?key=${API_KEY}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...body, returnSecureToken: true })
  });
  return { status: response.status, json: await response.json() };
}

async function commit(token, writes) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const response = await fetch(`${FIRESTORE}:commit`, { method: 'POST', headers, body: JSON.stringify({ writes }) });
  return response.status;
}

async function read(token, id) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  return (await fetch(`${FIRESTORE}/packages/${id}`, { headers })).status;
}

/** Asks for a list of packages like the app does. [where] is a Firestore filter, or null for "everything". */
async function listPackages(token, where) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const structuredQuery = { from: [{ collectionId: 'packages' }], limit: 5 };
  if (where) structuredQuery.where = where;
  const response = await fetch(`${FIRESTORE}:runQuery`, { method: 'POST', headers, body: JSON.stringify({ structuredQuery }) });
  return response.status;
}

const equalTo = (field, value) => ({ fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value } });
const bothTrue = (...filters) => ({ compositeFilter: { op: 'AND', filters } });

const str = (value) => ({ stringValue: value });
const int = (value) => ({ integerValue: String(value) });

/** A package that passes all the rules; each case changes one thing. */
function validFields(uid, overrides = {}) {
  return {
    ownerId: str(uid), shopId: str(uid), title: str('Brood en koffiekoeken'), description: str('Een mix van brood.'),
    priceCents: int(400), originalPriceCents: int(1200), quantity: int(10), pickupDate: str('2026-11-25'),
    pickupFrom: str('18:00'), pickupTo: str('19:30'), visible: { booleanValue: true }, ...overrides
  };
}

const createWrite = (id, fields, { serverTime = true } = {}) => ({
  update: { name: `${DOCS}/packages/${id}`, fields },
  updateTransforms: serverTime ? [{ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' }] : [],
  currentDocument: { exists: false }
});

const patchWrite = (id, fields) => ({
  update: { name: `${DOCS}/packages/${id}`, fields },
  updateMask: { fieldPaths: Object.keys(fields) }
});

const deleteWrite = (id) => ({ delete: `${DOCS}/packages/${id}` });

let failures = 0;
let total = 0;
function check(name, status, shouldAllow) {
  total += 1;
  const allowed = status === 200;
  const denied = status === 403;
  const ok = shouldAllow ? allowed : denied;
  if (!ok) failures += 1;
  console.log(`${ok ? 'ok  ' : 'FAIL'} ${name} (HTTP ${status}, expected ${shouldAllow ? 'allowed' : 'denied'})`);
}

async function signIn(email, password) {
  const result = await identity('signInWithPassword', { email, password });
  if (result.status !== 200) throw new Error(`Cannot sign in ${email}: ${JSON.stringify(result.json.error)}`);
  return { token: result.json.idToken, uid: result.json.localId };
}

const customer = await signIn(env('CUSTOMER_EMAIL'), env('CUSTOMER_PASSWORD'));
const merchant = await signIn(env('MERCHANT_EMAIL'), env('MERCHANT_PASSWORD'));
// A second merchant is optional: only signed in when the variables are set.
const other = process.env.OTHER_MERCHANT_EMAIL && process.env.OTHER_MERCHANT_PASSWORD
  ? await signIn(process.env.OTHER_MERCHANT_EMAIL, process.env.OTHER_MERCHANT_PASSWORD)
  : null;
// A made-up owner, to test that the owner of a package must be the signed-in merchant.
const STRANGER_UID = 'uid-of-somebody-else';

const created = [];
const newId = () => { const id = `ruletest-${randomUUID()}`; created.push(id); return id; };
const longText = (n) => 'x'.repeat(n);

try {
  console.log('--- create');
  const mainId = newId();
  check('merchant creates a valid package', await commit(merchant.token, [createWrite(mainId, validFields(merchant.uid))]), true);
  check('customer cannot create a package', await commit(customer.token, [createWrite(newId(), validFields(customer.uid))]), false);
  check('nobody signed in cannot create a package', await commit(null, [createWrite(newId(), validFields(merchant.uid))]), false);
  check('merchant cannot create a package for another owner', await commit(merchant.token, [createWrite(newId(), validFields(STRANGER_UID))]), false);
  check('merchant cannot give another shopId', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { shopId: str(STRANGER_UID) }))]), false);
  if (other) check('another merchant cannot create a package for this merchant', await commit(other.token, [createWrite(newId(), validFields(merchant.uid))]), false);
  check('price higher than the original value is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { priceCents: int(1400), originalPriceCents: int(1200) }))]), false);
  check('price equal to the original value is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { priceCents: int(1200) }))]), false);
  check('price 0 is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { priceCents: int(0) }))]), false);
  check('price as text is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { priceCents: str('400') }))]), false);
  check('empty title is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { title: str('') }))]), false);
  check('title of 61 characters is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { title: str(longText(61)) }))]), false);
  check('title of 60 characters is allowed', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { title: str(longText(60)) }))]), true);
  check('description of 501 characters is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { description: str(longText(501)) }))]), false);
  check('quantity 0 is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { quantity: int(0) }))]), false);
  check('quantity 1000 is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { quantity: int(1000) }))]), false);
  check('wrong date format is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { pickupDate: str('25/11/2026') }))]), false);
  check('time 25:00 is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { pickupTo: str('25:00') }))]), false);
  check('pick-up from after until is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { pickupFrom: str('19:30'), pickupTo: str('18:00') }))]), false);
  check('an extra field is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { secret: str('x') }))]), false);
  check('a createdAt of the client is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { createdAt: { timestampValue: '2020-01-01T00:00:00Z' } }), { serverTime: false })]), false);

  console.log('--- photo (H4, needs the rules with photoBase64)');
  check('a photo as Base64 text is allowed', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { photoBase64: str('/9j/4AAQSkZJRg==') }))]), true);
  check('a photo of 500 000 characters is allowed', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { photoBase64: str(longText(500000)) }))]), true);
  check('a photo of 500 001 characters is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { photoBase64: str(longText(500001)) }))]), false);
  check('an empty photo is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { photoBase64: str('') }))]), false);
  check('a photo that is not text is refused', await commit(merchant.token, [createWrite(newId(), validFields(merchant.uid, { photoBase64: int(5) }))]), false);

  console.log('--- read');
  check('customer can read a package', await read(customer.token, mainId), true);
  check('nobody signed in cannot read a package', await read(null, mainId), false);
  check('merchant can read their own package', await read(merchant.token, mainId), true);
  // Lists, as the app asks for them: a merchant only for their own packages, a customer for all visible packages of a day.
  check('merchant can list their own packages', await listPackages(merchant.token, equalTo('ownerId', str(merchant.uid))), true);
  check('merchant cannot list all packages', await listPackages(merchant.token, null), false);
  check('merchant cannot list the packages of somebody else', await listPackages(merchant.token, equalTo('ownerId', str(STRANGER_UID))), false);
  check('customer can list all visible packages of a day',
    await listPackages(customer.token, bothTrue(equalTo('pickupDate', str('2026-11-25')), equalTo('visible', { booleanValue: true }))), true);
  check('nobody signed in cannot list packages', await listPackages(null, null), false);

  console.log('--- update');
  check('owner can switch visible off', await commit(merchant.token, [patchWrite(mainId, { visible: { booleanValue: false } })]), true);
  if (other) check('other merchant cannot change a package', await commit(other.token, [patchWrite(mainId, { visible: { booleanValue: true } })]), false);
  check('customer cannot change a package', await commit(customer.token, [patchWrite(mainId, { visible: { booleanValue: true } })]), false);
  // H7: the merchant changes a package: title, description, prices, window, number and photo.
  check('owner can change title, price and window', await commit(merchant.token, [patchWrite(mainId, {
    title: str('Aangepast'), priceCents: int(300), pickupFrom: str('17:00'), pickupTo: str('20:00') })]), true);
  check('owner can change the number', await commit(merchant.token, [patchWrite(mainId, { quantity: int(7) })]), true);
  check('owner can set a package to sold out', await commit(merchant.token, [patchWrite(mainId, { quantity: int(0) })]), true);
  check('owner cannot give a window that ends before it begins', await commit(merchant.token, [patchWrite(mainId, { pickupFrom: str('20:00'), pickupTo: str('17:00') })]), false);
  check('owner cannot change the price to the original value', await commit(merchant.token, [patchWrite(mainId, { priceCents: int(1200) })]), false);
  check('owner cannot make the title empty', await commit(merchant.token, [patchWrite(mainId, { title: str('') })]), false);
  check('a customer cannot change the title', await commit(customer.token, [patchWrite(mainId, { title: str('Gratis') })]), false);
  check('owner cannot give the package to somebody else', await commit(merchant.token, [patchWrite(mainId, { ownerId: str(STRANGER_UID) })]), false);
  check('owner cannot make the price higher than the original', await commit(merchant.token, [patchWrite(mainId, { priceCents: int(5000) })]), false);

  console.log('--- reservations (K8, H5)');
  // Reservations cannot be deleted, so the few that succeed here stay in the project (dated in the past).
  const shopResponse = await fetch(`${FIRESTORE}/shops/${merchant.uid}`, { headers: { Authorization: `Bearer ${merchant.token}` } });
  const shopName = (await shopResponse.json()).fields.name.stringValue;
  const bagId = newId();
  await commit(merchant.token, [createWrite(bagId, validFields(merchant.uid, { title: str('Regeltest'), quantity: int(2) }))]);

  const newReservationId = () => `ruletest-${randomUUID()}`;
  const reservationWrite = (id, overrides = {}) => ({
    update: {
      name: `${DOCS}/reservations/${id}`,
      fields: {
        customerId: str(customer.uid), storeId: str(merchant.uid), bagId: str(bagId), bagTitle: str('Regeltest'),
        storeName: str(shopName), storeAddress: str('Teststraat 1'), quantity: int(1), priceCents: int(400),
        pickupCode: str('ABC234'), pickupDate: str('2026-11-25'), pickupFrom: str('18:00'), pickupTo: str('19:30'),
        status: str('reserved'), ...overrides
      }
    },
    updateTransforms: [{ fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' }],
    currentDocument: { exists: false }
  });
  const lowerWrite = (reservationId, quantity) => patchWrite(bagId, { quantity: int(quantity), lastReservationId: str(reservationId) });
  const reserve = (token, id, quantityLeft, overrides) => commit(token, [reservationWrite(id, overrides), lowerWrite(id, quantityLeft)]);

  check('lowering without a reservation is refused', await commit(customer.token, [lowerWrite(newReservationId(), 1)]), false);
  check('a reservation without lowering is refused', await commit(customer.token, [reservationWrite(newReservationId())]), false);
  check('reserving more than is left is refused', await reserve(customer.token, newReservationId(), -1, { quantity: int(3) }), false);
  check('reserving 0 is refused', await reserve(customer.token, newReservationId(), 2, { quantity: int(0) }), false);
  check('lowering more than reserved is refused', await reserve(customer.token, newReservationId(), 0), false);
  check('a reservation for another customer is refused', await reserve(customer.token, newReservationId(), 1, { customerId: str(STRANGER_UID) }), false);
  check('a wrong price copy is refused', await reserve(customer.token, newReservationId(), 1, { priceCents: int(1) }), false);
  check('a merchant cannot reserve', await reserve(merchant.token, newReservationId(), 1, { customerId: str(merchant.uid) }), false);
  const firstId = newReservationId();
  check('customer reserves 1 of 2', await reserve(customer.token, firstId, 1), true);
  check('an old reservation cannot be used again', await commit(customer.token, [lowerWrite(firstId, 0)]), false);
  check('customer cannot change another field', await commit(customer.token, [patchWrite(bagId, { title: str('Gratis') })]), false);
  // Hidden while one is still left, so only "hidden" can be the reason of the refusal.
  await commit(merchant.token, [patchWrite(bagId, { visible: { booleanValue: false } })]);
  check('a hidden package cannot be reserved', await reserve(customer.token, newReservationId(), 0), false);
  await commit(merchant.token, [patchWrite(bagId, { visible: { booleanValue: true } })]);
  const lastId = newReservationId();
  check('customer reserves the last one', await reserve(customer.token, lastId, 0), true);
  check('owner can switch a sold-out package off', await commit(merchant.token, [patchWrite(bagId, { visible: { booleanValue: false } })]), true);

  const readReservation = async (token) =>
    (await fetch(`${FIRESTORE}/reservations/${firstId}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} })).status;
  check('customer reads their own reservation', await readReservation(customer.token), true);
  check('the shop reads the reservation', await readReservation(merchant.token), true);
  check('nobody signed in cannot read a reservation', await readReservation(null), false);
  if (other) check('another merchant cannot read a reservation', await readReservation(other.token), false);
  check('nobody can delete a reservation',
    await commit(customer.token, [{ delete: `${DOCS}/reservations/${firstId}` }]), false);

  console.log('--- collected (H6)');
  // The merchant of the shop marks a reservation as collected, together with its pick-up code ("ABC234" here).
  const collectWrite = (id, { status = 'collected', code = 'ABC234', withCode = true, extra = {}, serverTime = true } = {}) => ({
    update: {
      name: `${DOCS}/reservations/${id}`,
      fields: { status: str(status), ...(withCode ? { collectedWithCode: str(code) } : {}), ...extra }
    },
    updateMask: { fieldPaths: ['status', ...(withCode ? ['collectedWithCode'] : []), ...Object.keys(extra)] },
    updateTransforms: serverTime ? [{ fieldPath: 'collectedAt', setToServerValue: 'REQUEST_TIME' }] : [],
    currentDocument: { exists: true }
  });
  const listReservations = async (token, where) => {
    const headers = { 'Content-Type': 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;
    const structuredQuery = { from: [{ collectionId: 'reservations' }], limit: 5 };
    if (where) structuredQuery.where = where;
    return (await fetch(`${FIRESTORE}:runQuery`, { method: 'POST', headers, body: JSON.stringify({ structuredQuery }) })).status;
  };
  // The lookup of the app: the reservations of the own shop with a code.
  check('the shop can look up a code at its own shop',
    await listReservations(merchant.token, bothTrue(equalTo('storeId', str(merchant.uid)), equalTo('pickupCode', str('ABC234')))), true);
  check('a customer cannot look up the codes of a shop',
    await listReservations(customer.token, bothTrue(equalTo('storeId', str(merchant.uid)), equalTo('pickupCode', str('ABC234')))), false);
  check('a shop cannot list reservations without saying it is its own', await listReservations(merchant.token, equalTo('pickupCode', str('ABC234'))), false);
  check('a shop cannot look up codes of another shop',
    await listReservations(merchant.token, bothTrue(equalTo('storeId', str(STRANGER_UID)), equalTo('pickupCode', str('ABC234')))), false);

  check('a customer cannot mark their own reservation as collected', await commit(customer.token, [collectWrite(firstId)]), false);
  check('nobody signed in cannot mark a reservation as collected', await commit(null, [collectWrite(firstId)]), false);
  if (other) check('another merchant cannot mark it as collected', await commit(other.token, [collectWrite(firstId)]), false);
  check('a wrong code is refused', await commit(merchant.token, [collectWrite(firstId, { code: 'ZZZZZZ' })]), false);
  check('without the code it is refused', await commit(merchant.token, [collectWrite(firstId, { withCode: false })]), false);
  check('the shop cannot change the price at the same time', await commit(merchant.token, [collectWrite(firstId, { extra: { priceCents: int(1) } })]), false);
  check('the shop cannot change the number at the same time', await commit(merchant.token, [collectWrite(firstId, { extra: { quantity: int(9) } })]), false);
  check('the shop cannot cancel a reservation', await commit(merchant.token, [collectWrite(firstId, { status: 'cancelled' })]), false);
  check('a time of the client is refused', await commit(merchant.token, [collectWrite(firstId, { serverTime: false, extra: { collectedAt: { timestampValue: '2020-01-01T00:00:00Z' } } })]), false);
  check('the shop marks it as collected with the right code', await commit(merchant.token, [collectWrite(firstId)]), true);
  check('the same reservation cannot be collected twice', await commit(merchant.token, [collectWrite(firstId)]), false);
  check('a collected reservation cannot go back to reserved', await commit(merchant.token, [collectWrite(firstId, { status: 'reserved' })]), false);
  check('the shop cannot delete a reservation', await commit(merchant.token, [{ delete: `${DOCS}/reservations/${firstId}` }]), false);

  console.log('--- cancelling (K11)');
  // A package for a day far ahead (summer, so the window of "18:00" begins at 16:00 UTC), so cancelling is still possible.
  const futureBag = newId();
  const futureDate = '2030-06-15';
  await commit(merchant.token, [createWrite(futureBag, validFields(merchant.uid, { title: str('Annuleertest'), quantity: int(5), pickupDate: str(futureDate) }))]);
  const futureReservation = (id, overrides = {}) => reservationWrite(id, { bagId: str(futureBag), bagTitle: str('Annuleertest'), pickupDate: str(futureDate), ...overrides });
  const reserveFuture = (id, quantityLeft) => commit(customer.token, [futureReservation(id), patchWrite(futureBag, { quantity: int(quantityLeft), lastReservationId: str(id) })]);
  const firstFuture = newReservationId();
  const secondFuture = newReservationId();
  check('customer reserves 1 of 5 for a day far ahead', await reserveFuture(firstFuture, 4), true);
  check('customer reserves 1 more', await reserveFuture(secondFuture, 3), true);

  const cancelWrite = (id, { extra = {}, serverTime = true, status = 'cancelled' } = {}) => ({
    update: { name: `${DOCS}/reservations/${id}`, fields: { status: str(status), ...extra } },
    updateMask: { fieldPaths: ['status', ...Object.keys(extra)] },
    updateTransforms: serverTime ? [{ fieldPath: 'cancelledAt', setToServerValue: 'REQUEST_TIME' }] : [],
    currentDocument: { exists: true }
  });
  const restore = (id, quantity) => patchWrite(futureBag, { quantity: int(quantity), lastReservationId: str(id) });
  // The package now has 3 left; the first reservation was for 1 (the default of reservationWrite), so it must go to 4.
  check('cancelling without giving the package its number back is refused', await commit(customer.token, [cancelWrite(firstFuture)]), false);
  check('giving less back than was reserved is refused', await commit(customer.token, [cancelWrite(firstFuture), restore(firstFuture, 3)]), false);
  check('giving more back than was reserved is refused', await commit(customer.token, [cancelWrite(firstFuture), restore(firstFuture, 5)]), false);
  check('raising the number without cancelling is refused', await commit(customer.token, [restore(firstFuture, 4)]), false);
  check('the merchant cannot cancel a reservation', await commit(merchant.token, [cancelWrite(firstFuture), restore(firstFuture, 4)]), false);
  check('nobody signed in cannot cancel a reservation', await commit(null, [cancelWrite(firstFuture), restore(firstFuture, 4)]), false);
  check('cancelling and changing the price at the same time is refused',
    await commit(customer.token, [cancelWrite(firstFuture, { extra: { priceCents: int(1) } }), restore(firstFuture, 4)]), false);
  check('a time of the client is refused',
    await commit(customer.token, [cancelWrite(firstFuture, { serverTime: false, extra: { cancelledAt: { timestampValue: '2020-01-01T00:00:00Z' } } }), restore(firstFuture, 4)]), false);
  check('a reservation cannot be changed to collected by the customer', await commit(customer.token, [cancelWrite(firstFuture, { status: 'collected' }), restore(firstFuture, 4)]), false);
  check('a reservation of which the window has begun cannot be cancelled',
    await commit(customer.token, [cancelWrite(lastId), patchWrite(bagId, { quantity: int(1), lastReservationId: str(lastId) })]), false);
  check('the customer cancels a reservation before its window', await commit(customer.token, [cancelWrite(firstFuture), restore(firstFuture, 4)]), true);
  check('the same reservation cannot be cancelled twice', await commit(customer.token, [cancelWrite(firstFuture), restore(firstFuture, 5)]), false);
  check('a cancelled reservation cannot give its number back again', await commit(customer.token, [restore(firstFuture, 5)]), false);
  check('the merchant cannot collect a cancelled reservation',
    await commit(merchant.token, [{ update: { name: `${DOCS}/reservations/${firstFuture}`, fields: { status: str('collected'), collectedWithCode: str('ABC234') } },
      updateMask: { fieldPaths: ['status', 'collectedWithCode'] }, updateTransforms: [{ fieldPath: 'collectedAt', setToServerValue: 'REQUEST_TIME' }], currentDocument: { exists: true } }]), false);
  check('the second reservation can be cancelled too', await commit(customer.token, [cancelWrite(secondFuture), restore(secondFuture, 5)]), true);
  check('a package can be reserved again after cancelling', await reserveFuture(newReservationId(), 4), true);
  check('a package without reservation cannot be given a higher number by a customer', await commit(customer.token, [patchWrite(futureBag, { quantity: int(5), lastReservationId: str('nothing') })]), false);

  console.log('--- delete');
  check('customer cannot delete a package', await commit(customer.token, [deleteWrite(mainId)]), false);
  if (other) check('other merchant cannot delete a package', await commit(other.token, [deleteWrite(mainId)]), false);
  check('owner can delete a package', await commit(merchant.token, [deleteWrite(mainId)]), true);
} finally {
  // Clean up everything that was made, also when a case failed. Deleting a missing document is fine.
  for (const id of created) await commit(merchant.token, [deleteWrite(id)]);
}

if (!other) console.log('\nSkipped: the cases with a second merchant (set OTHER_MERCHANT_EMAIL and OTHER_MERCHANT_PASSWORD).');
console.log(`\n${total - failures} of ${total} cases as expected`);
process.exit(failures === 0 ? 0 : 1);
