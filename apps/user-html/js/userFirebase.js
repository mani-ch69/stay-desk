import { FIREBASE_CONFIG, FIREBASE_REGION } from './config.js';

let app = null;
let auth = null;
let db = null;
let fns = null;

export function initGuestFirebase() {
    if (!app) {
        app = firebase.apps.length ? firebase.apps[0] : firebase.initializeApp(FIREBASE_CONFIG);
        auth = firebase.auth();
        db = firebase.database();
        fns = typeof firebase.app().functions === 'function'
            ? firebase.app().functions(FIREBASE_REGION)
            : null;
    }
    return { app, auth, db, fns };
}

export async function ensureGuestSession() {
    const { auth: a } = initGuestFirebase();
    return new Promise((resolve, reject) => {
        const unsub = a.onAuthStateChanged(user => {
            unsub();
            if (user) {
                resolve(user);
            } else {
                a.signInAnonymously().then(cred => resolve(cred.user)).catch(reject);
            }
        }, reject);
    });
}

export async function callGuestFn(name, payload = {}) {
    const { fns: f } = initGuestFirebase();
    if (!f) throw new Error('Firebase Functions SDK unavailable.');
    const res = await f.httpsCallable(name)(payload);
    return res.data;
}

export function watchGuestConfig(onConfig) {
    const { db: d } = initGuestFirebase();
    const ref = d.ref('crs/platform_config/user_html');
    const handler = snap => onConfig(snap.val() || {});
    ref.on('value', handler, () => onConfig({}));
    return () => ref.off('value', handler);
}

export function watchActiveCampaigns(onCampaigns) {
    const { db: d } = initGuestFirebase();
    const ref = d.ref('crs/campaigns').orderByChild('active').equalTo(true);
    const handler = snap => onCampaigns(Object.values(snap.val() || {}));
    ref.on('value', handler, () => onCampaigns([]));
    return () => ref.off('value', handler);
}

export async function submitGuestCallbackTicket({ hotelId = '', guestName, guestPhone, message }) {
    const { db: d, auth: a } = initGuestFirebase();
    const ref = d.ref('crs/tickets').push();
    await ref.set({
        id: ref.key,
        source: 'USER_HTML',
        department: 'CALL_CENTER',
        priority: 'HIGH',
        hotelId,
        title: `Callback request: ${guestName} (${guestPhone})`,
        description: message || 'Guest requested booking help via StayDesk Marketplace website.',
        guestName,
        guestPhone,
        status: 'OPEN',
        createdByUid: a.currentUser?.uid || '',
        createdAt: Date.now(),
        updatedAt: Date.now()
    });
    return ref.key;
}
