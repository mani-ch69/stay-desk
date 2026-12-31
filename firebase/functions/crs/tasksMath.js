'use strict';

const SLA_HOURS_BY_PRIORITY = Object.freeze({
    URGENT: 2,
    HIGH: 6,
    MEDIUM: 24,
    LOW: 72
});

function isSlaBreached(item, nowMs = Date.now()) {
    if (!item || item.status === 'DONE' || item.status === 'CLOSED') return false;
    const dueAt = Number(item.dueAt || 0);
    return dueAt > 0 && nowMs > dueAt;
}

function computeDefaultDueAt(priority = 'MEDIUM', nowMs = Date.now()) {
    const hours = SLA_HOURS_BY_PRIORITY[priority] || 24;
    return nowMs + hours * 3600 * 1000;
}

module.exports = {
    SLA_HOURS_BY_PRIORITY,
    isSlaBreached,
    computeDefaultDueAt
};
