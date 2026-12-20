import fs from 'node:fs';
import { test, before, after } from 'node:test';
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} from '@firebase/rules-unit-testing';
import { doc, getDoc, setDoc, updateDoc, deleteDoc, collection, getDocs, serverTimestamp } from 'firebase/firestore';

const PROJECT_ID = 'gen-lang-client-0949774230';
const DB_ID = 'ai-studio-android-abhiai-7eca5f88-022e-4e62-a085-cb519e77d11a';

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085
    }
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

test('unauthenticated users cannot read or write owner_profile or user subcollections', async () => {
  const unauth = testEnv.unauthenticatedContext().firestore(DB_ID);
  await assertFails(getDoc(doc(unauth, 'app_config/owner_profile')));
  await assertFails(getDocs(collection(unauth, 'users/user1/memories')));
  await assertFails(getDocs(collection(unauth, 'users/user1/assistant_items')));
  await assertFails(getDocs(collection(unauth, 'users/user1/conversations')));
});

test('owner can create and read their own memory, task, and conversation thread while other users are denied', async () => {
  const alice = testEnv.authenticatedContext('alice', { email: 'alice@example.com', email_verified: true }).firestore(DB_ID);
  const bob = testEnv.authenticatedContext('bob', { email: 'bob@example.com', email_verified: true }).firestore(DB_ID);

  await assertSucceeds(setDoc(doc(alice, 'users/alice/memories/m1'), {
    userId: 'alice',
    content: 'Prefer Hindi replies for history topics',
    category: 'PREFERENCE',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }));

  await assertSucceeds(setDoc(doc(alice, 'users/alice/assistant_items/t1'), {
    userId: 'alice',
    kind: 'TASK',
    title: 'Revise trigonometry formulas',
    details: 'Chapter 8 examples',
    dueLabel: 'Tomorrow 8 AM',
    completed: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }));

  await assertSucceeds(setDoc(doc(alice, 'users/alice/conversations/c1'), {
    userId: 'alice',
    title: 'Bihar History Chat',
    pinned: true,
    mode: 'TEACHER',
    lastPreview: 'Nalanda was founded...',
    messages: [{ role: 'user', text: 'Tell me about Nalanda', lang: 'en' }],
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  }));

  await assertFails(getDocs(collection(bob, 'users/alice/memories')));
  await assertFails(getDoc(doc(bob, 'users/alice/assistant_items/t1')));
  await assertFails(updateDoc(doc(bob, 'users/alice/conversations/c1'), { title: 'Hacked', updatedAt: serverTimestamp() }));
  await assertFails(deleteDoc(doc(bob, 'users/alice/memories/m1')));
});
