import { FIREBASE_CONFIG, FIREBASE_REGION } from '../utils/config.js';

let initialized = false;
let app = null;
let auth = null;
let db = null;
let functions = null;

export function ensureFirebase() {
    if (!initialized) {
        app = firebase.apps.length ? firebase.apps[0] : firebase.initializeApp(FIREBASE_CONFIG);
        auth = firebase.auth();
        db = firebase.database();
        functions = typeof firebase.app().functions === 'function'
            ? firebase.app().functions(FIREBASE_REGION)
            : null;
        initialized = true;
    }
    return { app, auth, db, functions };
}

export async function signInEmail(email, password) {
    const { auth: a } = ensureFirebase();
    await a.setPersistence(firebase.auth.Auth.Persistence.LOCAL);
    return a.signInWithEmailAndPassword(email, password);
}

export async function signInGoogle() {
    const { auth: a } = ensureFirebase();
    const provider = new firebase.auth.GoogleAuthProvider();
    a.setPersistence(firebase.auth.Auth.Persistence.LOCAL).catch(() => {});
    return a.signInWithPopup(provider);
}

export async function signOutCrs() {
    const { auth: a } = ensureFirebase();
    return a.signOut();
}

export function onAuthChanged(cb) {
    const { auth: a } = ensureFirebase();
    return a.onAuthStateChanged(cb);
}

export async function resolveCrsAccess(user) {
    const { db: d } = ensureFirebase();
    const uid = user.uid;
    const [superSnap, profileSnap] = await Promise.all([
        d.ref(`superAdmins/${uid}`).once('value'),
        d.ref(`crs/users/${uid}`).once('value')
    ]);
    const isSuperAdmin = superSnap.val() === true;
    const profile = profileSnap.val() || null;
    const allowed = isSuperAdmin || (profile && profile.status === 'ACTIVE');
    return { allowed, isSuperAdmin, profile };
}

export function subscribePath(path, onValue, onError) {
    const { db: d } = ensureFirebase();
    const ref = d.ref(path);
    const handler = snap => onValue(snap.val() || {});
    ref.on('value', handler, onError);
    return () => ref.off('value', handler);
}

/**
 * Call Cloud Function if deployed; gracefully surfaces error or allows caller fallback.
 */
export async function callCrsFunction(name, payload = {}) {
    const { functions: fn } = ensureFirebase();
    if (!fn) {
        throw new Error('Firebase Functions SDK unavailable.');
    }
    const callable = fn.httpsCallable(name);
    const result = await callable(payload);
    return result.data;
}

export function getDb() {
    return ensureFirebase().db;
}
