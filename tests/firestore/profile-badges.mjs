import fs from 'node:fs';
import assert from 'node:assert/strict';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, deleteDoc, collection, getDocs } from 'firebase/firestore';

const env = await initializeTestEnvironment({
  projectId: 'demo-adt-badges',
  firestore: { rules: fs.readFileSync('firestore.rules', 'utf8') }
});
try {
  await env.withSecurityRulesDisabled(async c => {
    const db = c.firestore();
    await setDoc(doc(db, 'admins/admin'), {});
    await setDoc(doc(db, 'admins/owner'), {role:'owner'});
    await setDoc(doc(db, 'admins/privateAdmin'), {role:'owner', secret:'private'});
    for (const id of ['alice','bob','admin','owner']) await setDoc(doc(db, 'profiles/'+id), {name:id});
    await setDoc(doc(db, 'users/bob/data/history'), {private:'history'});
    await setDoc(doc(db, 'profiles/bob/songs/_simdi'), {songId:'x'});
    await setDoc(doc(db, 'stats/2026-12-31'), {plays:123,min:456});
  });
  const alice = env.authenticatedContext('alice').firestore();
  const bob = env.authenticatedContext('bob').firestore();
  const admin = env.authenticatedContext('admin').firestore();
  const anon = env.unauthenticatedContext().firestore();
  const path = 'profileBadges/bob';
  const badge = {verified:true,title:'Ruh eşim'};
  await assertSucceeds(getDoc(doc(alice,'admins/owner')));
  await assertSucceeds(getDoc(doc(alice,'admins/admin')));
  await assertFails(getDoc(doc(alice,'admins/privateAdmin')));
  await assertFails(getDocs(collection(alice,'admins')));
  await assertFails(setDoc(doc(alice,'admins/alice'), {role:'owner'}));
  await assertFails(setDoc(doc(admin,'admins/alice'), {role:'owner'}));
  await assertFails(setDoc(doc(bob,path),badge));
  await assertFails(setDoc(doc(alice,path),badge));
  await assertSucceeds(setDoc(doc(admin,path),badge));
  assert.deepEqual((await assertSucceeds(getDoc(doc(alice,path)))).data(),badge);
  await assertFails(getDoc(doc(anon,path)));
  await assertFails(getDocs(collection(alice,'profileBadges')));
  await assertFails(setDoc(doc(admin,path),{...badge,role:'owner'}));
  await assertFails(setDoc(doc(admin,path),{...badge,title:'a'.repeat(33)}));
  await assertFails(setDoc(doc(admin,'profileBadges/ghost'),badge));
  await assertFails(getDoc(doc(admin,'users/bob/data/history')));
  await assertFails(getDoc(doc(admin,'profiles/bob/songs/_simdi')));
  await assertSucceeds(getDoc(doc(admin,'stats/2026-12-31')));
  await assertFails(getDoc(doc(alice,'stats/2026-12-31')));
  await assertFails(getDoc(doc(anon,'stats/2026-12-31')));
  await assertSucceeds(deleteDoc(doc(bob,path)));
  await assertFails(setDoc(doc(bob,path),badge));
  console.log('Profile badge, anonymous statistics and privacy checks passed');
} finally { await env.cleanup(); }
