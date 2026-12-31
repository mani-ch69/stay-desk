'use strict';

/**
 * Immutable audit log writer for StayDesk CRS.
 * Clients cannot write to /crs/audit_logs directly (database rules enforce .write: false).
 */
function sanitizeAuditValue(value, depth = 0) {
    if (depth > 4) return '[depth-limit]';
    if (value === null || value === undefined) return null;
    if (typeof value === 'boolean' || typeof value === 'number') return value;
    if (typeof value === 'string') return value.slice(0, 500);
    if (Array.isArray(value)) return value.slice(0, 25).map(item => sanitizeAuditValue(item, depth + 1));
    if (typeof value === 'object') {
        const out = {};
        let count = 0;
        for (const [k, v] of Object.entries(value)) {
            if (count >= 40) break;
            // Never log secrets or keys
            if (/secret|password|token|privateKey|apikey/i.test(k)) {
                out[k] = '[redacted]';
            } else {
                out[k] = sanitizeAuditValue(v, depth + 1);
            }
            count += 1;
        }
        return out;
    }
    return String(value).slice(0, 200);
}

async function writeAuditLog(database, {
    actorUid = 'SYSTEM',
    actorEmail = '',
    actorDept = 'SYSTEM',
    action,
    targetPath = '',
    before = null,
    after = null,
    reason = ''
}) {
    const cleanAction = String(action || 'UNKNOWN_ACTION').trim().slice(0, 80);
    const ref = database.ref('crs/audit_logs').push();
    const entry = {
        id: ref.key,
        actorUid: String(actorUid || 'SYSTEM').slice(0, 128),
        actorEmail: String(actorEmail || '').slice(0, 160),
        actorDept: String(actorDept || 'SYSTEM').slice(0, 40),
        action: cleanAction,
        targetPath: String(targetPath || '').slice(0, 200),
        reason: String(reason || '').slice(0, 400),
        before: sanitizeAuditValue(before),
        after: sanitizeAuditValue(after),
        timestamp: Date.now()
    };
    await ref.set(entry);
    return entry;
}

module.exports = {
    sanitizeAuditValue,
    writeAuditLog
};
