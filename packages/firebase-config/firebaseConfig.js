/**
 * Shared Firebase Web configuration for StayDesk portals (ES6 Module).
 * Single source of truth for new web apps (apps/crs-web, future apps/user-html).
 * Note: public/ is intentionally untouched.
 */
export const FIREBASE_CONFIG = Object.freeze({
    apiKey: "AIzaSyAYlLHaBBfqjoyG5mwZ_0VxVmMJttQBCEY",
    authDomain: "stay-desk-pms-app.firebaseapp.com",
    databaseURL: "https://stay-desk-pms-app-default-rtdb.asia-southeast1.firebasedatabase.app",
    projectId: "stay-desk-pms-app",
    storageBucket: "stay-desk-pms-app.firebasestorage.app",
    messagingSenderId: "160367544031",
    appId: "1:160367544031:web:d9177856450c3938d30b6a",
    measurementId: "G-FP1R9GQR1E"
});

export const FIREBASE_REGION = "asia-southeast1";
