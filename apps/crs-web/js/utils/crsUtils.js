// Shared formatters, escaping, department definitions, and CSV export helpers for StayDesk CRS.

export const DEPARTMENT_GROUPS = Object.freeze([
    { id: 'COMMAND', label: 'Command & Control' },
    { id: 'OPS', label: 'Operations & Supply' },
    { id: 'MONEY', label: 'Money & Growth' },
    { id: 'TECH', label: 'Technology & Safety' },
    { id: 'CORP', label: 'Corporate Support' }
]);

export const DEPARTMENTS = Object.freeze([
    { id: 'SUPER_ADMIN', name: 'Founder / Super Admin', shortName: 'Super Admin', group: 'COMMAND', icon: 'shield', description: 'Master HQ control, RBAC governance, kill-switches, and complete financial visibility.' },
    { id: 'CALL_CENTER', name: 'Call Center & Reservations', shortName: 'Call Center', group: 'OPS', icon: 'headphones', description: 'Inbound phone bookings, booking edits/cancellations, guest calls, and hotel coordination.' },
    { id: 'PROJECT', name: 'Project & Hotel Onboarding', shortName: 'Project & Onboarding', group: 'OPS', icon: 'clipboard-check', description: 'Lead-to-Live onboarding pipeline, KYC/photo checklist, training, and Go-Live approvals.' },
    { id: 'SUPPLY_BD', name: 'Supply / Business Dev', shortName: 'Supply / BD', group: 'OPS', icon: 'briefcase', description: 'Property acquisition, owner partnerships, contract negotiations, and city expansion.' },
    { id: 'GUEST_EXP', name: 'Guest Experience (L2)', shortName: 'Guest Experience', group: 'OPS', icon: 'heart-handshake', description: 'Escalated complaints, overbooking relocations, VIP handling, and bad-review recovery.' },
    { id: 'QA_AUDIT', name: 'QA & Property Audit', shortName: 'QA & Audit', group: 'OPS', icon: 'badge-check', description: 'Cleanliness inspections, amenity audits, photo authenticity checks, and quality scores.' },
    { id: 'FINANCE', name: 'Finance & Settlements', shortName: 'Finance', group: 'MONEY', icon: 'wallet', description: 'Central Razorpay collections, commission & subscription netting, hotel payouts, holds, and taxes.' },
    { id: 'MARKETING', name: 'Marketing & Growth', shortName: 'Marketing', group: 'MONEY', icon: 'megaphone', description: 'Coupons, promos, homepage banners, featured listings, and WhatsApp/push campaigns.' },
    { id: 'REVENUE', name: 'Revenue & Pricing', shortName: 'Revenue & Pricing', group: 'MONEY', icon: 'trending-up', description: 'Dynamic pricing rules, festival/weekend surge, occupancy targets, and rate parity.' },
    { id: 'B2B_SALES', name: 'B2B / Corporate & Agents', shortName: 'B2B & Agents', group: 'MONEY', icon: 'building-2', description: 'Travel agent partners, corporate accounts, wedding/group blocks, and credit slabs.' },
    { id: 'IT_TECH', name: 'IT / Tech & DevOps', shortName: 'IT Department', group: 'TECH', icon: 'cpu', description: 'Remote config for all 4 apps, force updates, maintenance mode, iCal sync logs, and bug triage.' },
    { id: 'CONTENT', name: 'Content & Cataloging', shortName: 'Content & Catalog', group: 'TECH', icon: 'image', description: 'Property descriptions, room amenities tagging, image moderation, and translations.' },
    { id: 'SECURITY', name: 'Security & Fraud Desk', shortName: 'Security & Fraud', group: 'TECH', icon: 'lock', description: 'Suspicious logins, fake bookings, bank-detail change reviews, and account/IP locks.' },
    { id: 'HR', name: 'HR & Staff Operations', shortName: 'HR & Staff', group: 'CORP', icon: 'users', description: 'Internal team directory, shift rosters, attendance tracking, and role change requests.' },
    { id: 'LEGAL', name: 'Legal & Compliance', shortName: 'Legal & Compliance', group: 'CORP', icon: 'scale', description: 'Hotel MOUs, KYC/Form-C readiness, GST/FSSAI docs, and DPDP privacy compliance.' },
    { id: 'PROCUREMENT', name: 'Procurement & Vendors', shortName: 'Procurement', group: 'CORP', icon: 'package', description: 'Third-party vendors (SMS, WhatsApp, cloud, linen/laundry), contracts, and AMC renewals.' }
]);

export const DEPT_BY_ID = Object.freeze(Object.fromEntries(DEPARTMENTS.map(d => [d.id, d])));

export const PERMISSION_KEYS = Object.freeze([
    { key: 'dashboard.view', label: 'View HQ Overview' },
    { key: 'properties.read', label: 'View Properties' },
    { key: 'properties.manage', label: 'Approve / Edit Hotels' },
    { key: 'bookings.read', label: 'View Bookings' },
    { key: 'bookings.manage', label: 'Edit / Cancel Bookings' },
    { key: 'payments.read', label: 'View Central Payments' },
    { key: 'settlements.manage', label: 'Approve / Pay Settlements' },
    { key: 'payouts.hold', label: 'Hold / Release Payouts' },
    { key: 'campaigns.manage', label: 'Coupons & Campaigns' },
    { key: 'tasks.manage', label: 'Assign / Update Tasks' },
    { key: 'platform.config', label: 'Control All 4 Apps' },
    { key: 'staff.manage', label: 'Manage Staff & RBAC' },
    { key: 'audit.read', label: 'Read Audit Logs' },
    { key: 'security.manage', label: 'Security & Bank Verify' }
]);

export const DEFAULT_ROLE_PERMISSIONS = Object.freeze({
    SUPER_ADMIN: Object.fromEntries(PERMISSION_KEYS.map(p => [p.key, true])),
    CALL_CENTER: { 'dashboard.view': true, 'properties.read': true, 'bookings.read': true, 'bookings.manage': true, 'tasks.manage': true },
    PROJECT: { 'dashboard.view': true, 'properties.read': true, 'properties.manage': true, 'tasks.manage': true },
    SUPPLY_BD: { 'dashboard.view': true, 'properties.read': true, 'tasks.manage': true },
    GUEST_EXP: { 'dashboard.view': true, 'properties.read': true, 'bookings.read': true, 'bookings.manage': true, 'tasks.manage': true },
    QA_AUDIT: { 'dashboard.view': true, 'properties.read': true, 'properties.manage': true, 'tasks.manage': true },
    FINANCE: { 'dashboard.view': true, 'properties.read': true, 'bookings.read': true, 'payments.read': true, 'settlements.manage': true, 'payouts.hold': true, 'tasks.manage': true, 'audit.read': true },
    MARKETING: { 'dashboard.view': true, 'properties.read': true, 'campaigns.manage': true, 'tasks.manage': true },
    REVENUE: { 'dashboard.view': true, 'properties.read': true, 'bookings.read': true, 'campaigns.manage': true, 'tasks.manage': true },
    B2B_SALES: { 'dashboard.view': true, 'properties.read': true, 'bookings.read': true, 'bookings.manage': true, 'tasks.manage': true },
    IT_TECH: { 'dashboard.view': true, 'properties.read': true, 'platform.config': true, 'tasks.manage': true, 'audit.read': true },
    CONTENT: { 'dashboard.view': true, 'properties.read': true, 'properties.manage': true, 'tasks.manage': true },
    SECURITY: { 'dashboard.view': true, 'properties.read': true, 'bookings.read': true, 'payments.read': true, 'payouts.hold': true, 'audit.read': true, 'security.manage': true, 'tasks.manage': true },
    HR: { 'dashboard.view': true, 'tasks.manage': true },
    LEGAL: { 'dashboard.view': true, 'properties.read': true, 'payments.read': true, 'audit.read': true, 'tasks.manage': true },
    PROCUREMENT: { 'dashboard.view': true, 'payments.read': true, 'tasks.manage': true }
});

export const PLATFORM_APPS = Object.freeze([
    { id: 'admin_html', label: 'Admin Web Portal', tech: 'HTML / CSS / JS', type: 'WEB' },
    { id: 'admin_apk', label: 'Admin Android App', tech: 'Kotlin / Compose', type: 'APK' },
    { id: 'user_html', label: 'Guest Marketplace Web', tech: 'HTML / CSS / JS', type: 'WEB' },
    { id: 'user_apk', label: 'Guest Android App', tech: 'Kotlin / Compose', type: 'APK' }
]);

export function esc(value) {
    return String(value ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

export function formatINR(amount) {
    const num = Number(amount || 0);
    if (!Number.isFinite(num)) return '₹0';
    return new Intl.NumberFormat('en-IN', {
        style: 'currency',
        currency: 'INR',
        maximumFractionDigits: num % 1 === 0 ? 0 : 2
    }).format(num);
}

export function formatDateTime(ts) {
    const n = Number(ts || 0);
    if (!n) return '—';
    return new Intl.DateTimeFormat('en-IN', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit'
    }).format(new Date(n));
}

export function formatRelativeTime(ts) {
    const n = Number(ts || 0);
    if (!n) return '—';
    const diff = Date.now() - n;
    const min = Math.round(diff / 60000);
    if (Math.abs(min) < 1) return 'Just now';
    if (min > 0 && min < 60) return `${min}m ago`;
    if (min > 0 && min < 1440) return `${Math.round(min / 60)}h ago`;
    if (min < 0 && Math.abs(min) < 60) return `In ${Math.abs(min)}m`;
    if (min < 0 && Math.abs(min) < 1440) return `In ${Math.round(Math.abs(min) / 60)}h`;
    return formatDateTime(n);
}

export function normalizeDeptList(raw) {
    if (Array.isArray(raw)) {
        return raw.map(v => String(v || '').trim().toUpperCase()).filter(v => DEPT_BY_ID[v]);
    }
    if (raw && typeof raw === 'object') {
        return Object.entries(raw)
            .filter(([k, v]) => v === true && DEPT_BY_ID[String(k).toUpperCase()])
            .map(([k]) => String(k).toUpperCase());
    }
    return [];
}

export function toDeptMap(list) {
    const out = {};
    for (const id of normalizeDeptList(list)) out[id] = true;
    return out;
}

export function badgeClassForStatus(status) {
    const s = String(status || '').toUpperCase();
    if (['LIVE', 'ACTIVE', 'CAPTURED', 'PAID', 'DONE', 'APPROVED', 'CONFIRMED', 'CHECKED_IN'].includes(s)) return 'badge-success';
    if (['PENDING', 'PENDING_APPROVAL', 'REVIEW', 'IN_PROGRESS', 'PAY_AT_HOTEL_DUE', 'LEAD'].includes(s)) return 'badge-warning';
    if (['SUSPENDED', 'REJECTED', 'ON_HOLD', 'INACTIVE', 'CANCELLED', 'URGENT', 'FAILED'].includes(s)) return 'badge-danger';
    if (['HIGH', 'OPEN', 'BOOKED'].includes(s)) return 'badge-info';
    if (['BOTH', 'SUPER_ADMIN'].includes(s)) return 'badge-purple';
    return '';
}

export function isSlaBreached(task) {
    if (!task || task.status === 'DONE' || task.status === 'CLOSED') return false;
    return Number(task.dueAt || 0) > 0 && Date.now() > Number(task.dueAt);
}

export function initials(name) {
    const clean = String(name || 'HQ').trim();
    const parts = clean.split(/\s+/).filter(Boolean);
    return ((parts[0]?.[0] || '') + (parts[1]?.[0] || parts[0]?.[1] || '')).toUpperCase() || 'HQ';
}

export function downloadCsv(filename, headers, rows) {
    const escapeCell = cell => `"${String(cell ?? '').replace(/"/g, '""')}"`;
    const lines = [
        headers.map(escapeCell).join(','),
        ...rows.map(row => row.map(escapeCell).join(','))
    ];
    const blob = new Blob([lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
}
