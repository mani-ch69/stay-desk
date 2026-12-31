'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const {
    DEPARTMENT_IDS,
    normalizeDepartmentMap,
    userHasPermission
} = require('./constants');
const {
    calculateBookingLedgerEntry,
    computeHotelSettlement
} = require('./settlementMath');
const { isSlaBreached, computeDefaultDueAt } = require('./tasksMath');
const { sanitizeAuditValue } = require('./auditLogger');

test('all 16 company departments are registered', () => {
    assert.equal(DEPARTMENT_IDS.length, 16);
    for (const req of ['SUPER_ADMIN', 'CALL_CENTER', 'PROJECT', 'FINANCE', 'MARKETING', 'IT_TECH', 'HR', 'LEGAL', 'PROCUREMENT']) {
        assert.ok(DEPARTMENT_IDS.includes(req), `Missing department: ${req}`);
    }
});

test('normalizeDepartmentMap supports array and map formats and filters invalid ids', () => {
    assert.deepEqual(normalizeDepartmentMap(['call_center', 'INVALID', 'FINANCE']), {
        CALL_CENTER: true,
        FINANCE: true
    });
    assert.deepEqual(normalizeDepartmentMap({ IT_TECH: true, HR: false, NOPE: true }), {
        IT_TECH: true
    });
});

test('RBAC isolates department permissions and respects custom overrides & inactive status', () => {
    const callCenter = { status: 'ACTIVE', departments: { CALL_CENTER: true } };
    assert.equal(userHasPermission(callCenter, 'bookings.manage'), true);
    assert.equal(userHasPermission(callCenter, 'settlements.manage'), false);
    assert.equal(userHasPermission(callCenter, 'platform.config'), false);

    const finance = { status: 'ACTIVE', departments: { FINANCE: true } };
    assert.equal(userHasPermission(finance, 'settlements.manage'), true);
    assert.equal(userHasPermission(finance, 'payouts.hold'), true);
    assert.equal(userHasPermission(finance, 'staff.manage'), false);

    const inactiveFinance = { status: 'INACTIVE', departments: { FINANCE: true } };
    assert.equal(userHasPermission(inactiveFinance, 'settlements.manage'), false);

    const overridden = { status: 'ACTIVE', departments: { FINANCE: true }, customPermissions: { 'payouts.hold': false, 'platform.config': true } };
    assert.equal(userHasPermission(overridden, 'payouts.hold'), false);
    assert.equal(userHasPermission(overridden, 'platform.config'), true);

    const superAdmin = { isSuperAdmin: true, status: 'INACTIVE', departments: {} };
    assert.equal(userHasPermission(superAdmin, 'staff.manage'), true);
});

test('calculateBookingLedgerEntry computes CRS-first commission, GST, TCS and net payable', () => {
    const entry = calculateBookingLedgerEntry({
        grossAmount: 5000,
        collectedBy: 'CRS',
        billingModel: 'BOTH',
        commissionPercent: 15,
        gstOnCommissionPercent: 18,
        tcsPercent: 1
    });
    assert.equal(entry.commissionAmount, 750);
    assert.equal(entry.gstOnCommission, 135);
    assert.equal(entry.tcsAmount, 50);
    assert.equal(entry.taxAmount, 185);
    assert.equal(entry.netHotelPayable, 4065);
    assert.equal(entry.hotelCommissionDue, 0);
});

test('calculateBookingLedgerEntry handles SUBSCRIPTION-only and Pay-at-Hotel models', () => {
    const subOnly = calculateBookingLedgerEntry({
        grossAmount: 4000,
        collectedBy: 'CRS',
        billingModel: 'SUBSCRIPTION',
        commissionPercent: 15
    });
    assert.equal(subOnly.commissionAmount, 0);
    assert.equal(subOnly.netHotelPayable, 4000);

    const payAtHotel = calculateBookingLedgerEntry({
        grossAmount: 2000,
        collectedBy: 'HOTEL',
        billingModel: 'COMMISSION',
        commissionPercent: 10,
        gstOnCommissionPercent: 18
    });
    assert.equal(payAtHotel.netHotelPayable, 0);
    assert.equal(payAtHotel.hotelCommissionDue, 236);
});

test('computeHotelSettlement nets online payouts, Pay-at-Hotel dues, subscriptions, and payoutHold', () => {
    const online = calculateBookingLedgerEntry({
        grossAmount: 10000,
        collectedBy: 'CRS',
        billingModel: 'BOTH',
        commissionPercent: 15,
        gstOnCommissionPercent: 18
    });
    const cash = calculateBookingLedgerEntry({
        grossAmount: 2000,
        collectedBy: 'HOTEL',
        billingModel: 'BOTH',
        commissionPercent: 15,
        gstOnCommissionPercent: 18
    });
    const settlement = computeHotelSettlement({
        payments: [
            { ...online, status: 'CAPTURED' },
            { ...cash, status: 'PAY_AT_HOTEL_DUE' }
        ],
        subscriptionFeeDue: 999,
        payoutHold: false
    });
    // online net = 10000 - 1500 - 270 = 8230
    // pay-at-hotel due = 300 + 54 = 354
    // subscription = 999
    // net payout = 8230 - 354 - 999 = 6877
    assert.equal(settlement.netPayoutAmount, 6877);
    assert.equal(settlement.outstandingHotelDue, 0);
    assert.equal(settlement.status, 'PENDING_APPROVAL');

    const held = computeHotelSettlement({
        payments: [{ ...online, status: 'CAPTURED' }],
        subscriptionFeeDue: 15000,
        payoutHold: true
    });
    assert.equal(held.netPayoutAmount, 0);
    assert.equal(held.outstandingHotelDue, 6770);
    assert.equal(held.status, 'ON_HOLD');
});

test('isSlaBreached and computeDefaultDueAt respect priority and DONE state', () => {
    const now = 1_700_000_000_000;
    const due = computeDefaultDueAt('URGENT', now);
    assert.equal(due - now, 2 * 3600 * 1000);
    assert.equal(isSlaBreached({ status: 'OPEN', dueAt: due }, due + 1000), true);
    assert.equal(isSlaBreached({ status: 'DONE', dueAt: due }, due + 1000), false);
});

test('sanitizeAuditValue redacts sensitive keys', () => {
    const clean = sanitizeAuditValue({
        hotelId: 'gh_1',
        razorpaySecret: 'super-secret',
        apiToken: 'tok_123',
        nested: { password: 'abc', commissionPercent: 15 }
    });
    assert.equal(clean.razorpaySecret, '[redacted]');
    assert.equal(clean.apiToken, '[redacted]');
    assert.equal(clean.nested.password, '[redacted]');
    assert.equal(clean.nested.commissionPercent, 15);
});
