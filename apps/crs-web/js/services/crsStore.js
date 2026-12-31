import { DEFAULT_ROLE_PERMISSIONS, normalizeDeptList } from '../utils/crsUtils.js';

export const state = {
    mode: 'LIVE', // 'LIVE' | 'PREVIEW'
    loading: true,
    route: 'overview',
    actor: null, // { uid, name, email, isSuperAdmin, departments[], customPermissions{} }
    rawHotels: {},
    properties: {},
    payments: {},
    settlements: {},
    subscriptions: {},
    tasks: {},
    tickets: {},
    users: {},
    campaigns: {},
    vendors: {},
    platform_config: {},
    audit_logs: {},
    taskViewMode: 'kanban', // 'kanban' | 'table'
    taskDeptFilter: 'ALL',
    theme: (() => {
        try { return localStorage.getItem('staydesk_crs_theme') || 'light'; } catch { return 'light'; }
    })()
};

const listeners = new Set();

export function subscribeStore(fn) {
    listeners.add(fn);
    return () => listeners.delete(fn);
}

export function notifyStore() {
    for (const fn of listeners) {
        try { fn(state); } catch (err) { console.error('Store listener error:', err); }
    }
}

export function hasDept(deptId) {
    if (!state.actor) return false;
    if (state.actor.isSuperAdmin) return true;
    return state.actor.departments.includes(deptId);
}

export function can(permissionKey) {
    if (!state.actor) return false;
    if (state.actor.isSuperAdmin) return true;
    const custom = state.actor.customPermissions || {};
    if (custom[permissionKey] === false) return false;
    if (custom[permissionKey] === true) return true;
    for (const dept of state.actor.departments) {
        if (dept === 'SUPER_ADMIN') return true;
        if (DEFAULT_ROLE_PERMISSIONS[dept]?.[permissionKey] === true) return true;
    }
    return false;
}

/**
 * Merge raw /hotels metadata with /crs/properties control records so every existing StayDesk hotel
 * appears automatically inside CRS even before a control record is saved.
 */
export function getMergedProperties() {
    const merged = {};
    for (const [hotelId, rawHotel] of Object.entries(state.rawHotels || {})) {
        if (!rawHotel || typeof rawHotel !== 'object') continue;
        const details = rawHotel.business_details || {};
        const fin = rawHotel.finance_settings || {};
        const roomsObj = rawHotel.rooms && typeof rawHotel.rooms === 'object' ? rawHotel.rooms : {};
        merged[hotelId] = {
            hotelId,
            hotelName: details.hotelName || hotelId,
            city: details.city || details.state || '—',
            approvalStatus: 'LIVE',
            tier: 'STANDARD',
            billingModel: 'BOTH',
            commissionPercent: 15,
            monthlySubscriptionInr: 0,
            bankVerified: false,
            payoutHold: false,
            featured: false,
            roomsCount: Object.keys(roomsObj).length,
            bankSummary: [fin.bankName, fin.accountNumber ? `****${String(fin.accountNumber).slice(-4)}` : '', fin.upiId]
                .filter(Boolean).join(' · ') || 'Not submitted',
            featureFlags: { onlineBooking: true, payAtHotel: true, icalSync: true, roomService: false }
        };
    }
    for (const [hotelId, ctrl] of Object.entries(state.properties || {})) {
        if (!ctrl || typeof ctrl !== 'object') continue;
        merged[hotelId] = {
            ...(merged[hotelId] || {
                hotelId,
                hotelName: ctrl.hotelName || hotelId,
                city: ctrl.city || '—',
                roomsCount: 0,
                bankSummary: 'Not submitted',
                featureFlags: { onlineBooking: true, payAtHotel: true, icalSync: true, roomService: false }
            }),
            ...ctrl,
            hotelId,
            hotelName: ctrl.hotelName || merged[hotelId]?.hotelName || hotelId
        };
    }
    return Object.values(merged).sort((a, b) => String(a.hotelName).localeCompare(String(b.hotelName)));
}

export function getAllTasks() {
    return Object.entries(state.tasks || {})
        .map(([id, t]) => ({ id, ...t }))
        .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
}

export function getAllTickets() {
    return Object.entries(state.tickets || {})
        .map(([id, t]) => ({ id, ...t }))
        .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
}

export function getAllPayments() {
    return Object.entries(state.payments || {})
        .map(([id, p]) => ({ id, ...p }))
        .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
}

export function getAllSettlements() {
    return Object.entries(state.settlements || {})
        .map(([id, s]) => ({ id, ...s }))
        .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
}

export function getAllUsers() {
    return Object.entries(state.users || {})
        .map(([uid, u]) => ({ uid, ...u, deptList: normalizeDeptList(u.departments) }))
        .sort((a, b) => String(a.name || a.email || '').localeCompare(String(b.name || b.email || '')));
}

export function getAllAuditLogs() {
    return Object.entries(state.audit_logs || {})
        .map(([id, l]) => ({ id, ...l }))
        .sort((a, b) => Number(b.timestamp || 0) - Number(a.timestamp || 0));
}

export function getDashboardMetrics() {
    const props = getMergedProperties();
    const payments = getAllPayments();
    const settlements = getAllSettlements();
    const tasks = getAllTasks();

    const onlineCaptured = payments.filter(p => p.collectedBy === 'CRS' && (p.status === 'CAPTURED' || p.status === 'PARTIALLY_REFUNDED'));
    const gmvOnline = onlineCaptured.reduce((s, p) => s + Number(p.grossAmount || 0), 0);
    const commissionEarned = payments.reduce((s, p) => s + Number(p.commissionAmount || 0), 0);
    const pendingPayouts = settlements
        .filter(s => s.status === 'PENDING_APPROVAL' || s.status === 'APPROVED')
        .reduce((s, x) => s + Number(x.netPayoutAmount || 0), 0);
    const heldPayouts = settlements
        .filter(s => s.status === 'ON_HOLD')
        .reduce((s, x) => s + Number(x.netPayoutAmount || 0), 0);

    const openTasks = tasks.filter(t => t.status !== 'DONE').length;
    const breachedSla = tasks.filter(t => t.status !== 'DONE' && Number(t.dueAt || 0) > 0 && Date.now() > Number(t.dueAt)).length;
    const liveHotels = props.filter(p => p.approvalStatus === 'LIVE').length;
    const pendingHotels = props.filter(p => p.approvalStatus === 'PENDING' || p.approvalStatus === 'LEAD').length;

    return {
        totalHotels: props.length,
        liveHotels,
        pendingHotels,
        gmvOnline,
        commissionEarned,
        pendingPayouts,
        heldPayouts,
        openTasks,
        breachedSla,
        totalStaff: getAllUsers().filter(u => u.status === 'ACTIVE').length
    };
}
