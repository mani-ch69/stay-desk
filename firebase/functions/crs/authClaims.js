'use strict';

const { getAuth } = require('firebase-admin/auth');
const { HttpsError, onCall } = require('firebase-functions/v2/https');
const {
    REGION,
    normalizeDepartmentMap,
    userHasPermission
} = require('./constants');
const { writeAuditLog } = require('./auditLogger');

/**
 * Resolve authenticated CRS caller from superAdmins + crs/users.
 */
async function resolveCrsActor(database, request) {
    if (!request.auth) {
        throw new HttpsError('unauthenticated', 'Please sign in to access StayDesk CRS.');
    }
    const uid = request.auth.uid;
    const [superSnap, userSnap] = await Promise.all([
        database.ref(`superAdmins/${uid}`).once('value'),
        database.ref(`crs/users/${uid}`).once('value')
    ]);
    const isSuperAdmin = superSnap.val() === true;
    const profile = userSnap.val() || {};
    const departments = normalizeDepartmentMap(profile.departments);
    const primaryDept = isSuperAdmin
        ? 'SUPER_ADMIN'
        : (Object.keys(departments)[0] || 'UNKNOWN');

    if (!isSuperAdmin && profile.status !== 'ACTIVE') {
        throw new HttpsError('permission-denied', 'Your account does not have active CRS access.');
    }

    return {
        uid,
        email: request.auth.token?.email || profile.email || '',
        name: profile.name || request.auth.token?.name || '',
        isSuperAdmin,
        status: isSuperAdmin ? 'ACTIVE' : (profile.status || 'INACTIVE'),
        departments,
        customPermissions: (profile.customPermissions && typeof profile.customPermissions === 'object')
            ? profile.customPermissions
            : {},
        primaryDept
    };
}

function assertCrsPermission(actor, permissionKey) {
    if (!userHasPermission(actor, permissionKey)) {
        throw new HttpsError('permission-denied', `Missing required CRS permission: ${permissionKey}`);
    }
}

function createAuthClaimsCallables(database) {
    const assignCrsStaff = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'staff.manage');

        const data = request.data || {};
        const targetUid = String(data.uid || '').trim();
        const email = String(data.email || '').trim().toLowerCase();
        const name = String(data.name || '').trim().slice(0, 120);
        const phone = String(data.phone || '').trim().slice(0, 30);
        const status = data.status === 'INACTIVE' ? 'INACTIVE' : 'ACTIVE';
        const departments = normalizeDepartmentMap(data.departments);
        const customPermissions = (data.customPermissions && typeof data.customPermissions === 'object')
            ? data.customPermissions
            : {};

        if (!targetUid || targetUid.length > 128) {
            throw new HttpsError('invalid-argument', 'Valid Firebase Auth UID is required.');
        }
        if (status === 'ACTIVE' && Object.keys(departments).length === 0) {
            throw new HttpsError('invalid-argument', 'Assign at least one department for active staff.');
        }

        const userRef = database.ref(`crs/users/${targetUid}`);
        const prevSnap = await userRef.once('value');
        const before = prevSnap.val() || null;

        const record = {
            uid: targetUid,
            name: name || before?.name || email || targetUid,
            email: email || before?.email || '',
            phone: phone || before?.phone || '',
            departments,
            customPermissions,
            status,
            assignedCities: Array.isArray(data.assignedCities) ? data.assignedCities.slice(0, 50) : (before?.assignedCities || []),
            assignedHotelIds: Array.isArray(data.assignedHotelIds) ? data.assignedHotelIds.slice(0, 200) : (before?.assignedHotelIds || []),
            updatedBy: actor.uid,
            updatedAt: Date.now(),
            createdAt: before?.createdAt || Date.now(),
            createdBy: before?.createdBy || actor.uid
        };

        await userRef.set(record);

        // Best-effort Firebase Auth Custom Claims sync for fast token enforcement
        try {
            await getAuth().setCustomUserClaims(targetUid, {
                crsActive: status === 'ACTIVE',
                crsSuperAdmin: departments.SUPER_ADMIN === true,
                crsDepts: departments
            });
        } catch (err) {
            console.warn('Custom claims sync skipped:', err.message);
        }

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: before ? 'STAFF_UPDATED' : 'STAFF_ASSIGNED',
            targetPath: `crs/users/${targetUid}`,
            before,
            after: record,
            reason: String(data.reason || '')
        });

        return { ok: true, user: record };
    });

    const revokeCrsStaff = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'staff.manage');

        const targetUid = String(request.data?.uid || '').trim();
        const reason = String(request.data?.reason || '').trim().slice(0, 400);
        if (!targetUid) {
            throw new HttpsError('invalid-argument', 'Target UID is required.');
        }

        const userRef = database.ref(`crs/users/${targetUid}`);
        const prevSnap = await userRef.once('value');
        if (!prevSnap.exists()) {
            throw new HttpsError('not-found', 'CRS staff record not found.');
        }
        const before = prevSnap.val();
        await userRef.update({ status: 'INACTIVE', updatedBy: actor.uid, updatedAt: Date.now() });

        try {
            await getAuth().setCustomUserClaims(targetUid, { crsActive: false, crsSuperAdmin: false, crsDepts: {} });
        } catch (err) {
            console.warn('Custom claims revoke skipped:', err.message);
        }

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: 'STAFF_REVOKED',
            targetPath: `crs/users/${targetUid}`,
            reason,
            before: { status: before.status, departments: before.departments },
            after: { status: 'INACTIVE' }
        });

        return { ok: true, uid: targetUid };
    });

    return { assignCrsStaff, revokeCrsStaff };
}

module.exports = {
    resolveCrsActor,
    assertCrsPermission,
    createAuthClaimsCallables
};
