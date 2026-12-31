'use strict';

const REGION = 'asia-southeast1';

const DEPARTMENT_IDS = Object.freeze([
    'SUPER_ADMIN',
    'CALL_CENTER',
    'PROJECT',
    'SUPPLY_BD',
    'GUEST_EXP',
    'QA_AUDIT',
    'FINANCE',
    'MARKETING',
    'REVENUE',
    'B2B_SALES',
    'IT_TECH',
    'CONTENT',
    'SECURITY',
    'HR',
    'LEGAL',
    'PROCUREMENT'
]);

const PLATFORM_APP_IDS = Object.freeze([
    'admin_html',
    'admin_apk',
    'user_html',
    'user_apk'
]);

const HOTEL_APPROVAL_STATUSES = Object.freeze(['LEAD', 'PENDING', 'LIVE', 'SUSPENDED', 'REJECTED']);
const BILLING_MODELS = Object.freeze(['COMMISSION', 'SUBSCRIPTION', 'BOTH']);
const TASK_STATUSES = Object.freeze(['OPEN', 'IN_PROGRESS', 'REVIEW', 'DONE']);
const TASK_PRIORITIES = Object.freeze(['LOW', 'MEDIUM', 'HIGH', 'URGENT']);
const SETTLEMENT_STATUSES = Object.freeze(['PENDING_APPROVAL', 'APPROVED', 'PAID', 'ON_HOLD']);

const DEFAULT_ROLE_PERMISSIONS = Object.freeze({
    SUPER_ADMIN: {
        'dashboard.view': true,
        'properties.read': true,
        'properties.manage': true,
        'bookings.read': true,
        'bookings.manage': true,
        'payments.read': true,
        'settlements.manage': true,
        'payouts.hold': true,
        'campaigns.manage': true,
        'tasks.manage': true,
        'platform.config': true,
        'staff.manage': true,
        'audit.read': true,
        'security.manage': true
    },
    CALL_CENTER: {
        'dashboard.view': true,
        'properties.read': true,
        'bookings.read': true,
        'bookings.manage': true,
        'tasks.manage': true
    },
    PROJECT: {
        'dashboard.view': true,
        'properties.read': true,
        'properties.manage': true,
        'tasks.manage': true
    },
    SUPPLY_BD: {
        'dashboard.view': true,
        'properties.read': true,
        'tasks.manage': true
    },
    GUEST_EXP: {
        'dashboard.view': true,
        'properties.read': true,
        'bookings.read': true,
        'bookings.manage': true,
        'tasks.manage': true
    },
    QA_AUDIT: {
        'dashboard.view': true,
        'properties.read': true,
        'properties.manage': true,
        'tasks.manage': true
    },
    FINANCE: {
        'dashboard.view': true,
        'properties.read': true,
        'bookings.read': true,
        'payments.read': true,
        'settlements.manage': true,
        'payouts.hold': true,
        'tasks.manage': true,
        'audit.read': true
    },
    MARKETING: {
        'dashboard.view': true,
        'properties.read': true,
        'campaigns.manage': true,
        'tasks.manage': true
    },
    REVENUE: {
        'dashboard.view': true,
        'properties.read': true,
        'bookings.read': true,
        'campaigns.manage': true,
        'tasks.manage': true
    },
    B2B_SALES: {
        'dashboard.view': true,
        'properties.read': true,
        'bookings.read': true,
        'bookings.manage': true,
        'tasks.manage': true
    },
    IT_TECH: {
        'dashboard.view': true,
        'properties.read': true,
        'platform.config': true,
        'tasks.manage': true,
        'audit.read': true
    },
    CONTENT: {
        'dashboard.view': true,
        'properties.read': true,
        'properties.manage': true,
        'tasks.manage': true
    },
    SECURITY: {
        'dashboard.view': true,
        'properties.read': true,
        'bookings.read': true,
        'payments.read': true,
        'payouts.hold': true,
        'audit.read': true,
        'security.manage': true,
        'tasks.manage': true
    },
    HR: {
        'dashboard.view': true,
        'tasks.manage': true
    },
    LEGAL: {
        'dashboard.view': true,
        'properties.read': true,
        'payments.read': true,
        'audit.read': true,
        'tasks.manage': true
    },
    PROCUREMENT: {
        'dashboard.view': true,
        'payments.read': true,
        'tasks.manage': true
    }
});

/**
 * Normalize department membership whether stored as map { CALL_CENTER: true } or array ['CALL_CENTER'].
 */
function normalizeDepartmentMap(raw) {
    const map = {};
    if (Array.isArray(raw)) {
        for (const dept of raw) {
            const key = String(dept || '').trim().toUpperCase();
            if (DEPARTMENT_IDS.includes(key)) map[key] = true;
        }
    } else if (raw && typeof raw === 'object') {
        for (const [keyRaw, val] of Object.entries(raw)) {
            const key = String(keyRaw || '').trim().toUpperCase();
            if (val === true && DEPARTMENT_IDS.includes(key)) map[key] = true;
        }
    }
    return map;
}

/**
 * Pure RBAC permission evaluator.
 */
function userHasPermission({ isSuperAdmin = false, status = 'ACTIVE', departments = {}, customPermissions = {} }, permissionKey) {
    if (isSuperAdmin === true) return true;
    if (status !== 'ACTIVE') return false;
    if (customPermissions && customPermissions[permissionKey] === false) return false;
    if (customPermissions && customPermissions[permissionKey] === true) return true;
    const deptMap = normalizeDepartmentMap(departments);
    if (deptMap.SUPER_ADMIN) return true;
    for (const deptId of Object.keys(deptMap)) {
        const perms = DEFAULT_ROLE_PERMISSIONS[deptId];
        if (perms && perms[permissionKey] === true) return true;
    }
    return false;
}

module.exports = {
    REGION,
    DEPARTMENT_IDS,
    PLATFORM_APP_IDS,
    HOTEL_APPROVAL_STATUSES,
    BILLING_MODELS,
    TASK_STATUSES,
    TASK_PRIORITIES,
    SETTLEMENT_STATUSES,
    DEFAULT_ROLE_PERMISSIONS,
    normalizeDepartmentMap,
    userHasPermission
};
