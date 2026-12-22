// Checks firestore.rules on the Firestore emulator: the saves the app makes must pass, and the things
// no staff member should be able to do must be refused. Run: npm test (in qa/rules).
import { readFileSync } from 'node:fs'
import { after, before, beforeEach, describe, test } from 'node:test'
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing'
import {
  Bytes, collection, deleteDoc, doc, getDoc, getDocs, increment, serverTimestamp, setDoc, updateDoc, writeBatch,
} from 'firebase/firestore'

const ASSISTANT = ['AddStockIn', 'SendTrucks', 'AddMoney', 'AddExpenses']
const photo = (...bytes) => ({ data: Bytes.fromUint8Array(new Uint8Array(bytes)), createdAt: serverTimestamp() })
let env

const as = (uid) => env.authenticatedContext(uid).firestore()
const at = (db, path) => doc(db, `businesses/b1/${path}`)

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-woodyard',
    firestore: { rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8') },
  })
})
after(async () => { await env?.cleanup() })

beforeEach(async () => {
  await env.clearFirestore()
  await env.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore()
    await setDoc(doc(db, 'businesses/b1'), { name: 'Yard', ownerUid: 'owner', cash: 0, entryCount: 0, photoCount: 0 })
    const staff = (uid, role, permissions) => setDoc(at(db, `staff/${uid}`), { name: uid, role, permissions })
    await staff('owner', 'Owner', [])
    await staff('asst', 'Assistant', ASSISTANT)
    await staff('viewer', 'Assistant', [])
    await staff('manager', 'Manager', ['ManageStaff'])
    await setDoc(at(db, 'entries/mine'), { byUid: 'asst', status: 'Done', amount: 100, detail: 'Lahore' })
    await setDoc(at(db, 'entries/theirs'), { byUid: 'owner', status: 'Done', amount: 100, detail: 'Lahore' })
    await setDoc(at(db, 'entries/truck'), { byUid: 'owner', status: 'OnRoad', amount: 500, detail: '10 munn · on road' })
    await setDoc(at(db, 'changes/c1'), { what: 'Stock', who: 'owner' })
    await setDoc(at(db, 'photos/p1'), photo(1, 2, 3))
    await setDoc(at(db, 'people/x'), { name: 'Ali', balance: 0 })
    await setDoc(at(db, 'warehouses/w1'), { name: 'Main', stockKg: 0 })
  })
})

describe('what the app saves', () => {
  test('a new owner creates the business in one batch', async () => {
    const db = as('new')
    const batch = writeBatch(db)
    const business = doc(db, 'businesses/b2')
    batch.set(business, { name: 'New yard', ownerUid: 'new', cash: 0 })
    batch.set(doc(business, 'photos/logo'), photo(9))
    batch.set(doc(business, 'staff/new'), { name: 'New', role: 'Owner', permissions: [], warehouseIds: [] })
    batch.set(doc(business, 'cities/c'), { name: 'Lahore', nameLower: 'lahore', hidden: false })
    batch.set(doc(business, 'expenseTypes/diesel'), { name: 'Diesel', order: 0 })
    batch.set(doc(business, 'units/munn'), { name: 'Munn', kg: 40 })
    batch.set(doc(db, 'users/new'), { businesses: { b2: { role: 'Owner' } } }, { merge: true })
    await assertSucceeds(batch.commit())
  })

  test('an assistant saves a stock in with its totals', async () => {
    const db = as('asst')
    const batch = writeBatch(db)
    batch.set(at(db, 'people/x/lines/e_0'), { change: 10 })
    batch.set(at(db, 'entries/e'), { byUid: 'asst', status: 'Done', amount: -10 })
    batch.update(at(db, 'people/x'), { balance: increment(10) })
    batch.update(at(db, 'warehouses/w1'), { stockKg: increment(40) })
    batch.set(at(db, 'warehouseMonths/w1_2026-12'), { inKg: increment(40) }, { merge: true })
    batch.set(at(db, 'days/2026-12-22'), { moneyOut: increment(10) }, { merge: true })
    batch.set(at(db, 'months/2026-12'), { boughtKg: increment(40) }, { merge: true })
    batch.update(doc(db, 'businesses/b1'), { cash: increment(-10), entryCount: increment(1) })
    batch.set(at(db, 'photos/p2'), photo(4))
    await assertSucceeds(batch.commit())
  })

  test('saving a person again with the same picture passes', async () => {
    const db = as('asst')
    const batch = writeBatch(db)
    batch.set(at(db, 'photos/p1'), photo(1, 2, 3))
    batch.update(at(db, 'people/x'), { name: 'Ali Raza' })
    await assertSucceeds(batch.commit())
  })

  test('the person who made an entry can cancel it', async () => {
    const db = as('asst')
    const batch = writeBatch(db)
    batch.update(at(db, 'entries/mine'), { status: 'Cancelled', cancelReason: 'Typed wrong' })
    batch.set(at(db, 'changes/c2'), { what: 'Stock in', who: 'asst' })
    await assertSucceeds(batch.commit())
  })

  test('the owner can cancel any entry', async () => {
    await assertSucceeds(updateDoc(at(as('owner'), 'entries/mine'), { status: 'Cancelled' }))
  })

  test('staff can mark a truck delivered', async () => {
    await assertSucceeds(updateDoc(at(as('asst'), 'entries/truck'), { status: 'Done', detail: '10 munn · delivered' }))
  })

  test('a member reads everything', async () => {
    const db = as('viewer')
    for (const name of ['staff', 'entries', 'changes', 'cities', 'people', 'warehouses']) {
      await assertSucceeds(getDocs(collection(db, `businesses/b1/${name}`)))
    }
    await assertSucceeds(getDoc(at(db, 'photos/p1')))
  })

  test('staff with "Manage staff" changes another staff member', async () => {
    await assertSucceeds(updateDoc(at(as('manager'), 'staff/asst'), { permissions: [] }))
  })
})

describe('what must be refused', () => {
  test('an assistant makes themselves owner', async () => {
    await assertFails(updateDoc(at(as('asst'), 'staff/asst'), { role: 'Owner' }))
  })

  test('an assistant adds or removes staff', async () => {
    await assertFails(setDoc(at(as('asst'), 'staff/friend'), { role: 'Manager', permissions: [] }))
    await assertFails(deleteDoc(at(as('asst'), 'staff/viewer')))
  })

  test('anyone deletes an entry', async () => {
    await assertFails(deleteDoc(at(as('asst'), 'entries/mine')))
    await assertFails(deleteDoc(at(as('owner'), 'entries/mine')))
  })

  test('an assistant changes an entry made by someone else', async () => {
    await assertFails(updateDoc(at(as('asst'), 'entries/theirs'), { amount: 1 }))
    await assertFails(updateDoc(at(as('asst'), 'entries/truck'), { status: 'Done', amount: 1 }))
  })

  test('change history is rewritten', async () => {
    await assertFails(updateDoc(at(as('asst'), 'changes/c1'), { who: 'someone else' }))
    await assertFails(deleteDoc(at(as('owner'), 'changes/c1')))
  })

  test('an assistant replaces or deletes a picture', async () => {
    await assertFails(setDoc(at(as('asst'), 'photos/p1'), photo(7)))
    await assertFails(deleteDoc(at(as('asst'), 'photos/p1')))
  })

  test('staff without "Add cities" changes the city list', async () => {
    await assertFails(setDoc(at(as('asst'), 'cities/new'), { name: 'Kasur' }))
  })

  test('staff with no "add" permission saves an entry', async () => {
    await assertFails(setDoc(at(as('viewer'), 'entries/e'), { byUid: 'viewer' }))
  })

  test('someone outside the business reads it', async () => {
    await assertFails(getDocs(collection(as('stranger'), 'businesses/b1/entries')))
    await assertFails(getDoc(doc(as('stranger'), 'businesses/b1')))
  })
})
