/**
 * StayDesk CRS — Shared Domain Definitions (All 16 Company Departments, RBAC, Statuses, Configs).
 * Used as the contract across apps/crs-web, apps/admin-html, apps/user-html, and docs.
 * Note: Firebase Functions mirrors these values in firebase/functions/crs/constants.js (CommonJS).
 */

export const DEPARTMENT_GROUPS = Object.freeze([
    { id: 'COMMAND', label: 'Command & Control' },
    { id: 'OPS', label: 'Operations & Supply' },
    { id: 'MONEY', label: 'Money & Growth' },
    { id: 'TECH', label: 'Technology & Safety' },
    { id: 'CORP', label: 'Corporate Support' }
]);

export const DEPARTMENTS = Object.freeze([
    // Command
    {
        id: 'SUPER_ADMIN',
        name: 'Founder / Super Admin',
        shortName: 'Super Admin',
        group: 'COMMAND',
        icon: 'shield',
        description: 'Master HQ control, RBAC governance, kill-switches, and complete financial visibility.'
    },
    // Operations & Supply
    {
        id: 'CALL_CENTER',
        name: 'Call Center & Reservations',
        shortName: 'Call Center',
        group: 'OPS',
        icon: 'headphones',
        description: 'Inbound phone bookings, booking edits/cancellations, guest calls, and hotel coordination.'
    },
    {
        id: 'PROJECT',
        name: 'Project & Hotel Onboarding',
        shortName: 'Project & Onboarding',
        group: 'OPS',
        icon: 'clipboard-check',
        description: 'Lead-to-Live onboarding pipeline, KYC/photo checklist, training, and Go-Live approvals.'
    },
    {
        id: 'SUPPLY_BD',
        name: 'Supply / Business Dev',
        shortName: 'Supply / BD',
        group: 'OPS',
        icon: 'briefcase',
        description: 'Property acquisition, owner partnerships, contract negotiations, and city expansion.'
    },
    {
        id: 'GUEST_EXP',
        name: 'Guest Experience (L2)',
        shortName: 'Guest Experience',
        group: 'OPS',
        icon: 'heart-handshake',
        description: 'Escalated complaints, overbooking relocations, VIP handling, and bad-review recovery.'
    },
    {
        id: 'QA_AUDIT',
        name: 'QA & Property Audit',
        shortName: 'QA & Audit',
        group: 'OPS',
        icon: 'badge-check',
        description: 'Cleanliness inspections, amenity audits, photo authenticity checks, and quality scores.'
    },
    // Money & Growth
    {
        id: 'FINANCE',
        name: 'Finance & Settlements',
        shortName: 'Finance',
        group: 'MONEY',
        icon: 'wallet',
        description: 'Central Razorpay collections, commission & subscription netting, hotel payouts, holds, and taxes.'
    },
    {
        id: 'MARKETING',
        name: 'Marketing & Growth',
        shortName: 'Marketing',
        group: 'MONEY',
        icon: 'megaphone',
        description: 'Coupons, promos, homepage banners, featured listings, and WhatsApp/push campaigns.'
    },
    {
        id: 'REVENUE',
        name: 'Revenue & Pricing',
        shortName: 'Revenue & Pricing',
        group: 'MONEY',
        icon: 'trending-up',
        description: 'Dynamic pricing rules, festival/weekend surge, occupancy targets, and rate parity.'
    },
    {
        id: 'B2B_SALES',
        name: 'B2B / Corporate & Agents',
        shortName: 'B2B & Agents',
        group: 'MONEY',
        icon: 'building-2',
        description: 'Travel agent partners, corporate accounts, wedding/group blocks, and credit slabs.'
    },
    // Technology & Safety
    {
        id: 'IT_TECH',
        name: 'IT / Tech & DevOps',
        shortName: 'IT Department',
        group: 'TECH',
        icon: 'cpu',
        description: 'Remote config for all 4 apps, force updates, maintenance mode, iCal sync logs, and bug triage.'
    },
    {
        id: 'CONTENT',
        name: 'Content & Cataloging',
        shortName: 'Content & Catalog',
        group: 'TECH',
        icon: 'image',
        description: 'Property descriptions, room amenities tagging, image moderation, and translations.'
    },
    {
        id: 'SECURITY',
        name: 'Security & Fraud Desk',
        shortName: 'Security & Fraud',
        group: 'TECH',
        icon: 'lock',
        description: 'Suspicious logins, fake bookings, bank-detail change reviews, and account/IP locks.'
    },
    // Corporate Support
    {
        id: 'HR',
        name: 'HR & Staff Operations',
        shortName: 'HR & Staff',
        group: 'CORP',
        icon: 'users',
        description: 'Internal team directory, shift rosters, attendance tracking, and role change requests.'
    },
    {
        id: 'LEGAL',
        name: 'Legal & Compliance',
        shortName: 'Legal & Compliance',
        group: 'CORP',
        icon: 'scale',
        description: 'Hotel MOUs, KYC/Form-C readiness, GST/FSSAI docs, and DPDP privacy compliance.'
    },
    {
        id: 'PROCUREMENT',
        name: 'Procurement & Vendors',
        shortName: 'Procurement',
        group: 'CORP',
        icon: 'package',
        description: 'Third-party vendors (SMS, WhatsApp, cloud, linen/laundry), contracts, and AMC renewals.'
    }
]);

export const PERMISSION_KEYS = Object.freeze([
    { key: 'dashboard.view', label: 'View HQ Overview' },
    { key: 'properties.read', label: 'View Properties' },
    { key: 'properties.manage', label: 'Approve / Suspend / Edit Hotels' },
    { key: 'bookings.read', label: 'View All Bookings' },
    { key: 'bookings.manage', label: 'Create / Edit / Cancel Bookings' },
    { key: 'payments.read', label: 'View Payments & Ledger' },
    { key: 'settlements.manage', label: 'Generate & Approve Payouts' },
    { key: 'payouts.hold', label: 'Hold / Release Hotel Payouts' },
    { key: 'campaigns.manage', label: 'Manage Coupons & Campaigns' },
    { key: 'tasks.manage', label: 'Assign & Update Tasks/Tickets' },
    { key: 'platform.config', label: 'Control All 4 Apps Config' },
    { key: 'staff.manage', label: 'Manage Staff & RBAC Roles' },
    { key: 'audit.read', label: 'View Audit Logs' },
    { key: 'security.manage', label: 'Fraud Blocks & Bank Verification' }
]);

export const DEFAULT_ROLE_PERMISSIONS = Object.freeze({
    SUPER_ADMIN: PERMISSION_KEYS.reduce((acc, p) => { acc[p.key] = true; return acc; }, {}),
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

export const HOTEL_APPROVAL_STATUSES = Object.freeze(['LEAD', 'PENDING', 'LIVE', 'SUSPENDED', 'REJECTED']);
export const BILLING_MODELS = Object.freeze(['COMMISSION', 'SUBSCRIPTION', 'BOTH']);
export const TASK_STATUSES = Object.freeze(['OPEN', 'IN_PROGRESS', 'REVIEW', 'DONE']);
export const TASK_PRIORITIES = Object.freeze(['LOW', 'MEDIUM', 'HIGH', 'URGENT']);
export const SETTLEMENT_STATUSES = Object.freeze(['PENDING_APPROVAL', 'APPROVED', 'PAID', 'ON_HOLD']);
export const PLATFORM_APPS = Object.freeze([
    { id: 'admin_html', label: 'Admin Web Portal', tech: 'HTML / JS', type: 'WEB' },
    { id: 'admin_apk', label: 'Admin Android App', tech: 'Kotlin / Compose', type: 'APK' },
    { id: 'user_html', label: 'Guest Marketplace Web', tech: 'HTML / JS', type: 'WEB' },
    { id: 'user_apk', label: 'Guest Android App', tech: 'Kotlin / Compose', type: 'APK' }
]);
