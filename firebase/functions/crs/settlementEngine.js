'use strict';

const { HttpsError, onCall } = require('firebase-functions/v2/https');
const { REGION, SETTLEMENT_STATUSES } = require('./constants');
const { writeAuditLog } = require('./auditLogger');
const { resolveCrsActor, assertCrsPermission } = require('./authClaims');
const { roundMoney, calculateBookingLedgerEntry, computeHotelSettlement } = require('./settlementMath');

/**
 * Internal helper invoked by createGuestBooking after a verified payment booking commits.
 */
async function recordPaymentEntry(database, {
    hotelId,
    bookingId,
    bookingNumber,
    source = 'USER_WEB',
    collectedBy = 'CRS',
    razorpayOrderId = '',
    razorpayPaymentId = '',
    grossAmount = 0,
    guestName = '',
    status = 'CAPTURED'
}) {
    const propSnap = await database.ref(`crs/properties/${hotelId}`).once('value');
    const prop = propSnap.val() || {};
    const calc = calculateBookingLedgerEntry({
        grossAmount,
        collectedBy,
        billingModel: prop.billingModel || 'BOTH',
        commissionPercent: prop.commissionPercent ?? 15,
        gstOnCommissionPercent: prop.gstOnCommissionPercent ?? 18,
        tcsPercent: prop.tcsPercent ?? 0
    });

    const ref = database.ref('crs/payments').push();
    const record = {
        id: ref.key,
        hotelId,
        bookingId,
        bookingNumber: String(bookingNumber || ''),
        guestName: String(guestName || '').slice(0, 120),
        source,
        razorpayOrderId: String(razorpayOrderId || ''),
        razorpayPaymentId: String(razorpayPaymentId || ''),
        status,
        ...calc,
        settlementId: '',
        createdAt: Date.now()
    };
    await ref.set(record);
    return record;
}

function createSettlementCallables(database) {
    const generateHotelSettlement = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'settlements.manage');

        const hotelId = String(request.data?.hotelId || '').trim();
        const period = String(request.data?.period || '').trim();
        if (!/^[A-Za-z0-9_-]{1,80}$/.test(hotelId)) {
            throw new HttpsError('invalid-argument', 'Valid hotelId is required.');
        }
        if (!/^[A-Za-z0-9_-]{4,24}$/.test(period)) {
            throw new HttpsError('invalid-argument', 'Valid period (e.g. 2026-W52 or 2026-12) is required.');
        }

        const [propSnap, paymentsSnap, subSnap] = await Promise.all([
            database.ref(`crs/properties/${hotelId}`).once('value'),
            database.ref('crs/payments').orderByChild('hotelId').equalTo(hotelId).once('value'),
            database.ref('crs/subscriptions').orderByChild('hotelId').equalTo(hotelId).once('value')
        ]);
        const prop = propSnap.val() || {};
        const paymentsAll = paymentsSnap.val() || {};
        const unsettled = Object.values(paymentsAll).filter(p => p && !p.settlementId);

        const subEntries = Object.values(subSnap.val() || {});
        const pendingSubDue = subEntries
            .filter(s => s && s.status === 'DUE')
            .reduce((sum, s) => sum + Number(s.amount || 0), 0);

        const summary = computeHotelSettlement({
            payments: unsettled,
            subscriptionFeeDue: pendingSubDue,
            manualAdjustment: Number(request.data?.manualAdjustment || 0),
            payoutHold: prop.payoutHold === true
        });

        const settlementRef = database.ref('crs/settlements').push();
        const settlement = {
            id: settlementRef.key,
            hotelId,
            period,
            paymentCount: unsettled.length,
            paymentIds: unsettled.map(p => p.id),
            ...summary,
            payoutMethod: 'BANK_TRANSFER',
            utrReference: '',
            notes: String(request.data?.notes || '').slice(0, 400),
            createdBy: actor.uid,
            approvedBy: '',
            paidAt: 0,
            createdAt: Date.now(),
            updatedAt: Date.now()
        };

        const updates = { [`crs/settlements/${settlement.id}`]: settlement };
        for (const p of unsettled) {
            updates[`crs/payments/${p.id}/settlementId`] = settlement.id;
        }
        await database.ref().update(updates);

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: 'SETTLEMENT_GENERATED',
            targetPath: `crs/settlements/${settlement.id}`,
            after: { hotelId, period, netPayoutAmount: settlement.netPayoutAmount, status: settlement.status }
        });

        return { ok: true, settlement };
    });

    const updateSettlementStatus = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        const settlementId = String(request.data?.settlementId || '').trim();
        const nextStatus = String(request.data?.status || '').trim().toUpperCase();
        const reason = String(request.data?.reason || '').trim().slice(0, 400);
        const utrReference = String(request.data?.utrReference || '').trim().slice(0, 120);

        if (!settlementId || !SETTLEMENT_STATUSES.includes(nextStatus)) {
            throw new HttpsError('invalid-argument', 'Valid settlementId and status are required.');
        }
        if (nextStatus === 'ON_HOLD') {
            assertCrsPermission(actor, 'payouts.hold');
        } else {
            assertCrsPermission(actor, 'settlements.manage');
        }
        if (nextStatus === 'PAID' && !utrReference) {
            throw new HttpsError('invalid-argument', 'UTR / payout reference is required when marking PAID.');
        }

        const ref = database.ref(`crs/settlements/${settlementId}`);
        const snap = await ref.once('value');
        if (!snap.exists()) {
            throw new HttpsError('not-found', 'Settlement not found.');
        }
        const before = snap.val();
        const patch = {
            status: nextStatus,
            updatedAt: Date.now(),
            ...(reason ? { statusReason: reason } : {})
        };
        if (nextStatus === 'APPROVED') {
            patch.approvedBy = actor.uid;
            patch.approvedAt = Date.now();
        }
        if (nextStatus === 'PAID') {
            patch.utrReference = utrReference;
            patch.paidBy = actor.uid;
            patch.paidAt = Date.now();
        }
        await ref.update(patch);

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: `SETTLEMENT_${nextStatus}`,
            targetPath: `crs/settlements/${settlementId}`,
            reason,
            before: { status: before.status, utrReference: before.utrReference || '' },
            after: { status: nextStatus, utrReference: patch.utrReference || before.utrReference || '' }
        });

        return { ok: true, settlementId, status: nextStatus };
    });

    const toggleHotelPayoutHold = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'payouts.hold');

        const hotelId = String(request.data?.hotelId || '').trim();
        const hold = request.data?.payoutHold === true;
        const reason = String(request.data?.reason || '').trim().slice(0, 400);
        if (!/^[A-Za-z0-9_-]{1,80}$/.test(hotelId)) {
            throw new HttpsError('invalid-argument', 'Valid hotelId is required.');
        }
        if (!reason) {
            throw new HttpsError('invalid-argument', 'Reason is required for payout hold/release.');
        }

        const ref = database.ref(`crs/properties/${hotelId}`);
        const snap = await ref.once('value');
        const before = snap.val() || {};
        await ref.update({
            payoutHold: hold,
            payoutHoldReason: hold ? reason : '',
            updatedAt: Date.now(),
            updatedBy: actor.uid
        });

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: hold ? 'PAYOUT_HOLD_ENABLED' : 'PAYOUT_HOLD_RELEASED',
            targetPath: `crs/properties/${hotelId}`,
            reason,
            before: { payoutHold: before.payoutHold === true },
            after: { payoutHold: hold }
        });

        return { ok: true, hotelId, payoutHold: hold };
    });

    return {
        generateHotelSettlement,
        updateSettlementStatus,
        toggleHotelPayoutHold
    };
}

module.exports = {
    roundMoney,
    calculateBookingLedgerEntry,
    computeHotelSettlement,
    recordPaymentEntry,
    createSettlementCallables
};
