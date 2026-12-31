'use strict';

const { HttpsError, onCall } = require('firebase-functions/v2/https');
const {
    REGION,
    PLATFORM_APP_IDS,
    HOTEL_APPROVAL_STATUSES,
    BILLING_MODELS
} = require('./constants');
const { writeAuditLog } = require('./auditLogger');
const { resolveCrsActor, assertCrsPermission } = require('./authClaims');

function createPlatformControlCallables(database) {
    const updatePlatformConfig = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'platform.config');

        const appId = String(request.data?.appId || '').trim();
        const configPatch = request.data?.config;
        const reason = String(request.data?.reason || '').trim().slice(0, 400);
        if (!PLATFORM_APP_IDS.includes(appId)) {
            throw new HttpsError('invalid-argument', 'Valid appId (admin_html, admin_apk, user_html, user_apk) is required.');
        }
        if (!configPatch || typeof configPatch !== 'object' || Array.isArray(configPatch)) {
            throw new HttpsError('invalid-argument', 'config object is required.');
        }

        const ref = database.ref(`crs/platform_config/${appId}`);
        const snap = await ref.once('value');
        const before = snap.val() || {};
        const next = {
            ...before,
            ...configPatch,
            updatedAt: Date.now(),
            updatedBy: actor.uid
        };
        await ref.set(next);

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: 'PLATFORM_CONFIG_UPDATED',
            targetPath: `crs/platform_config/${appId}`,
            reason,
            before,
            after: next
        });

        return { ok: true, appId, config: next };
    });

    const updateHotelControl = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'properties.manage');

        const hotelId = String(request.data?.hotelId || '').trim();
        const patchRaw = request.data?.patch;
        const reason = String(request.data?.reason || '').trim().slice(0, 400);
        if (!/^[A-Za-z0-9_-]{1,80}$/.test(hotelId)) {
            throw new HttpsError('invalid-argument', 'Valid hotelId is required.');
        }
        if (!patchRaw || typeof patchRaw !== 'object' || Array.isArray(patchRaw)) {
            throw new HttpsError('invalid-argument', 'patch object is required.');
        }

        const clean = { updatedAt: Date.now(), updatedBy: actor.uid };
        if (patchRaw.approvalStatus !== undefined) {
            const st = String(patchRaw.approvalStatus).toUpperCase();
            if (!HOTEL_APPROVAL_STATUSES.includes(st)) {
                throw new HttpsError('invalid-argument', 'Invalid approvalStatus.');
            }
            clean.approvalStatus = st;
        }
        if (patchRaw.billingModel !== undefined) {
            const bm = String(patchRaw.billingModel).toUpperCase();
            if (!BILLING_MODELS.includes(bm)) {
                throw new HttpsError('invalid-argument', 'Invalid billingModel.');
            }
            clean.billingModel = bm;
        }
        if (patchRaw.commissionPercent !== undefined) {
            const pct = Number(patchRaw.commissionPercent);
            if (!Number.isFinite(pct) || pct < 0 || pct > 60) {
                throw new HttpsError('invalid-argument', 'commissionPercent must be between 0 and 60.');
            }
            clean.commissionPercent = pct;
        }
        if (patchRaw.monthlySubscriptionInr !== undefined) {
            const fee = Number(patchRaw.monthlySubscriptionInr);
            if (!Number.isFinite(fee) || fee < 0 || fee > 500000) {
                throw new HttpsError('invalid-argument', 'Invalid monthlySubscriptionInr.');
            }
            clean.monthlySubscriptionInr = fee;
        }
        if (typeof patchRaw.featured === 'boolean') clean.featured = patchRaw.featured;
        if (typeof patchRaw.bankVerified === 'boolean') clean.bankVerified = patchRaw.bankVerified;
        if (patchRaw.city !== undefined) clean.city = String(patchRaw.city).trim().slice(0, 80);
        if (patchRaw.tier !== undefined) clean.tier = String(patchRaw.tier).trim().toUpperCase().slice(0, 30);
        if (patchRaw.featureFlags && typeof patchRaw.featureFlags === 'object') {
            clean.featureFlags = patchRaw.featureFlags;
        }

        const ref = database.ref(`crs/properties/${hotelId}`);
        const snap = await ref.once('value');
        const before = snap.val() || {};
        await ref.update(clean);

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: 'HOTEL_CONTROL_UPDATED',
            targetPath: `crs/properties/${hotelId}`,
            reason,
            before,
            after: { ...before, ...clean }
        });

        return { ok: true, hotelId, property: { ...before, ...clean } };
    });

    /**
     * Safe runtime config endpoint consumed by admin-html, admin-apk, user-html, and user-apk.
     */
    const getClientRuntimeConfig = onCall({ region: REGION }, async request => {
        const appId = String(request.data?.appId || '').trim();
        if (!PLATFORM_APP_IDS.includes(appId)) {
            throw new HttpsError('invalid-argument', 'Invalid appId.');
        }
        const snap = await database.ref(`crs/platform_config/${appId}`).once('value');
        return { ok: true, appId, config: snap.val() || { maintenanceMode: false, featureFlags: {} } };
    });

    return {
        updatePlatformConfig,
        updateHotelControl,
        getClientRuntimeConfig
    };
}

module.exports = {
    createPlatformControlCallables
};
