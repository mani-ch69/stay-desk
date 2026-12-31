'use strict';

function roundMoney(value) {
    const num = Number(value);
    if (!Number.isFinite(num)) return 0;
    return Math.round((num + Number.EPSILON) * 100) / 100;
}

/**
 * Pure calculation for a single booking ledger entry under CRS-first collection.
 * Supports COMMISSION, SUBSCRIPTION, or BOTH billing models.
 */
function calculateBookingLedgerEntry({
    grossAmount = 0,
    collectedBy = 'CRS',
    billingModel = 'BOTH',
    commissionPercent = 15,
    gstOnCommissionPercent = 18,
    tcsPercent = 0,
    refundAmount = 0
}) {
    const gross = Math.max(0, roundMoney(grossAmount));
    const refund = Math.min(gross, Math.max(0, roundMoney(refundAmount)));
    const effectiveGross = Math.max(0, roundMoney(gross - refund));
    const commRate = billingModel === 'SUBSCRIPTION'
        ? 0
        : Math.max(0, Math.min(60, Number(commissionPercent) || 0));
    const gstRate = Math.max(0, Math.min(28, Number(gstOnCommissionPercent) || 0));
    const tcsRate = Math.max(0, Math.min(10, Number(tcsPercent) || 0));

    const commissionAmount = roundMoney((effectiveGross * commRate) / 100);
    const gstOnCommission = roundMoney((commissionAmount * gstRate) / 100);
    const tcsAmount = collectedBy === 'CRS'
        ? roundMoney((effectiveGross * tcsRate) / 100)
        : 0;
    const taxAmount = roundMoney(gstOnCommission + tcsAmount);

    const netHotelPayable = collectedBy === 'CRS'
        ? Math.max(0, roundMoney(effectiveGross - commissionAmount - taxAmount))
        : 0;
    const hotelCommissionDue = collectedBy === 'HOTEL'
        ? roundMoney(commissionAmount + gstOnCommission)
        : 0;

    return {
        grossAmount: gross,
        refundAmount: refund,
        effectiveGross,
        collectedBy,
        commissionPercent: commRate,
        commissionAmount,
        gstOnCommission,
        tcsAmount,
        taxAmount,
        netHotelPayable,
        hotelCommissionDue
    };
}

/**
 * Pure netting calculator for a hotel settlement period.
 * Combines CRS-collected online bookings, Pay-at-Hotel commission dues, and monthly subscription fee.
 */
function computeHotelSettlement({
    payments = [],
    subscriptionFeeDue = 0,
    manualAdjustment = 0,
    payoutHold = false
}) {
    let onlineGross = 0;
    let commissionDeducted = 0;
    let taxDeducted = 0;
    let refundTotal = 0;
    let payAtHotelCommissionDue = 0;
    let grossHotelEntitlement = 0;

    for (const p of payments) {
        if (!p || typeof p !== 'object') continue;
        if (p.collectedBy === 'HOTEL') {
            payAtHotelCommissionDue = roundMoney(payAtHotelCommissionDue + Number(p.hotelCommissionDue || 0));
            continue;
        }
        if (p.status !== 'CAPTURED' && p.status !== 'PARTIALLY_REFUNDED') continue;
        onlineGross = roundMoney(onlineGross + Number(p.grossAmount || 0));
        refundTotal = roundMoney(refundTotal + Number(p.refundAmount || 0));
        commissionDeducted = roundMoney(commissionDeducted + Number(p.commissionAmount || 0));
        taxDeducted = roundMoney(taxDeducted + Number(p.taxAmount || 0));
        grossHotelEntitlement = roundMoney(grossHotelEntitlement + Number(p.netHotelPayable || 0));
    }

    const subDue = Math.max(0, roundMoney(subscriptionFeeDue));
    const adjustment = roundMoney(manualAdjustment);
    const totalDeductionsAgainstPayout = roundMoney(payAtHotelCommissionDue + subDue);
    const netRaw = roundMoney(grossHotelEntitlement - totalDeductionsAgainstPayout + adjustment);

    return {
        onlineGross,
        refundTotal,
        commissionDeducted,
        taxDeducted,
        subscriptionAdjusted: Math.min(subDue, Math.max(0, grossHotelEntitlement)),
        subscriptionDueRemaining: Math.max(0, roundMoney(subDue - Math.max(0, grossHotelEntitlement))),
        payAtHotelCommissionDue,
        manualAdjustment: adjustment,
        netPayoutAmount: Math.max(0, netRaw),
        outstandingHotelDue: netRaw < 0 ? Math.abs(netRaw) : 0,
        status: payoutHold ? 'ON_HOLD' : 'PENDING_APPROVAL'
    };
}

module.exports = {
    roundMoney,
    calculateBookingLedgerEntry,
    computeHotelSettlement
};
