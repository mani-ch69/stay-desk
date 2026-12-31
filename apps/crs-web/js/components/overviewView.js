import {
    DEPARTMENTS,
    DEPARTMENT_GROUPS,
    esc,
    formatINR,
    formatRelativeTime,
    badgeClassForStatus
} from '../utils/crsUtils.js';
import {
    getDashboardMetrics,
    getMergedProperties,
    getAllPayments,
    getAllSettlements,
    getAllTasks,
    getAllAuditLogs
} from '../services/crsStore.js';
import { icon } from './icons.js';

export function renderOverviewView() {
    const m = getDashboardMetrics();
    const props = getMergedProperties();
    const payments = getAllPayments();
    const settlements = getAllSettlements();
    const tasks = getAllTasks();
    const logs = getAllAuditLogs();

    const taskCountByDept = {};
    for (const t of tasks) {
        if (t.status !== 'DONE') {
            taskCountByDept[t.department] = (taskCountByDept[t.department] || 0) + 1;
        }
    }

    const attentionHotels = props.filter(p => p.approvalStatus !== 'LIVE' || p.payoutHold || !p.bankVerified).slice(0, 5);
    const pendingSettlements = settlements.filter(s => s.status === 'PENDING_APPROVAL' || s.status === 'ON_HOLD').slice(0, 4);

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Executive HQ Overview</h1>
                <p class="page-hero-sub">Real-time control across StayDesk's multi-hotel marketplace, central Razorpay collections, hotel payouts, all 16 company departments, and 4 client apps.</p>
            </div>
            <div class="page-hero-actions">
                <button type="button" class="btn btn-secondary" data-nav-go="finance">${icon('wallet', 16)}<span>Settlements Desk</span></button>
                <button type="button" class="btn btn-primary" data-open-create-task>${icon('plus', 16)}<span>Assign Dept Task</span></button>
            </div>
        </div>

        <section class="kpi-grid">
            <div class="kpi-card">
                <div class="kpi-top">
                    <span class="kpi-label">CRS Online GMV</span>
                    <span class="kpi-icon-box">${icon('indian-rupee', 17)}</span>
                </div>
                <div class="kpi-value">${esc(formatINR(m.gmvOnline))}</div>
                <div class="kpi-foot"><span>Collected via central Razorpay</span></div>
            </div>
            <div class="kpi-card accent-teal">
                <div class="kpi-top">
                    <span class="kpi-label">Commission Earned</span>
                    <span class="kpi-icon-box" style="background:var(--accent-soft); color:var(--accent);">${icon('trending-up', 17)}</span>
                </div>
                <div class="kpi-value">${esc(formatINR(m.commissionEarned))}</div>
                <div class="kpi-foot"><span>Online + Pay-at-Hotel dues</span></div>
            </div>
            <div class="kpi-card accent-amber">
                <div class="kpi-top">
                    <span class="kpi-label">Pending Hotel Payouts</span>
                    <span class="kpi-icon-box" style="background:var(--warning-soft); color:var(--warning);">${icon('wallet', 17)}</span>
                </div>
                <div class="kpi-value">${esc(formatINR(m.pendingPayouts))}</div>
                <div class="kpi-foot"><span>${esc(formatINR(m.heldPayouts))} currently on hold</span></div>
            </div>
            <div class="kpi-card accent-green">
                <div class="kpi-top">
                    <span class="kpi-label">Marketplace Hotels</span>
                    <span class="kpi-icon-box" style="background:var(--success-soft); color:var(--success);">${icon('building', 17)}</span>
                </div>
                <div class="kpi-value">${m.liveHotels} <span style="font-size:15px; color:var(--text-muted); font-weight:700;">/ ${m.totalHotels}</span></div>
                <div class="kpi-foot"><span>${m.pendingHotels} onboarding / pending review</span></div>
            </div>
            <div class="kpi-card ${m.breachedSla > 0 ? 'accent-red' : ''}">
                <div class="kpi-top">
                    <span class="kpi-label">Open Dept Tasks</span>
                    <span class="kpi-icon-box" style="background:${m.breachedSla > 0 ? 'var(--danger-soft)' : 'var(--info-soft)'}; color:${m.breachedSla > 0 ? 'var(--danger)' : 'var(--info)'};">${icon('kanban', 17)}</span>
                </div>
                <div class="kpi-value">${m.openTasks}</div>
                <div class="kpi-foot"><span class="${m.breachedSla > 0 ? 'kpi-delta is-down' : ''}">${m.breachedSla} SLA breached</span> · ${m.totalStaff} active staff</div>
            </div>
        </section>

        <div class="grid-asymmetric">
            <div class="panel">
                <div class="panel-header">
                    <div>
                        <div class="panel-title">${icon('wallet', 17)}<span>Central Payments (Recent)</span></div>
                        <div class="panel-sub">Guest → StayDesk CRS → Commission/Tax Deduction → Hotel Settlement</div>
                    </div>
                    <button type="button" class="btn btn-secondary btn-sm" data-nav-go="finance">View Ledger</button>
                </div>
                <div class="table-wrap">
                    <table class="data-table">
                        <thead>
                            <tr><th>Booking / Guest</th><th>Source</th><th>Gross</th><th>Commission</th><th>Hotel Net</th><th>Status</th></tr>
                        </thead>
                        <tbody>
                            ${payments.slice(0, 6).map(p => `
                                <tr class="is-clickable" data-nav-go="finance">
                                    <td><div class="cell-primary">${esc(p.guestName || 'Guest')}</div><div class="cell-sub">#${esc(p.bookingNumber || p.bookingId || p.id)}</div></td>
                                    <td><span class="badge">${esc(p.collectedBy || 'CRS')} · ${esc(p.source || 'WEB')}</span></td>
                                    <td class="cell-money">${esc(formatINR(p.grossAmount))}</td>
                                    <td class="cell-money" style="color:var(--accent);">${esc(formatINR(p.commissionAmount))}</td>
                                    <td class="cell-money">${esc(formatINR(p.netHotelPayable))}</td>
                                    <td><span class="badge ${badgeClassForStatus(p.status)}">${esc(p.status)}</span></td>
                                </tr>
                            `).join('') || `<tr><td colspan="6" style="text-align:center; padding:28px; color:var(--text-muted);">No payments recorded yet.</td></tr>`}
                        </tbody>
                    </table>
                </div>
            </div>

            <div style="display:flex; flex-direction:column; gap:18px;">
                <div class="panel" style="margin-bottom:0;">
                    <div class="panel-header">
                        <div>
                            <div class="panel-title">${icon('alert-triangle', 17)}<span>Action Required</span></div>
                            <div class="panel-sub">Hotels needing onboarding, KYC, or payout review</div>
                        </div>
                        <button type="button" class="btn btn-secondary btn-sm" data-nav-go="properties">All Hotels</button>
                    </div>
                    <div class="panel-body" style="padding:10px 16px;">
                        ${attentionHotels.length ? attentionHotels.map(h => `
                            <div style="display:flex; align-items:center; justify-content:space-between; gap:10px; padding:10px 4px; border-bottom:1px solid var(--border); cursor:pointer;" data-open-hotel="${esc(h.hotelId)}">
                                <div style="min-width:0;">
                                    <div class="cell-primary">${esc(h.hotelName)}</div>
                                    <div class="cell-sub">${esc(h.city)} · ${h.bankVerified ? 'Bank Verified' : 'KYC Pending'}</div>
                                </div>
                                <div style="display:flex; gap:6px; flex-wrap:wrap; justify-content:flex-end;">
                                    ${h.payoutHold ? `<span class="badge badge-danger">HOLD</span>` : ''}
                                    <span class="badge ${badgeClassForStatus(h.approvalStatus)}">${esc(h.approvalStatus)}</span>
                                </div>
                            </div>
                        `).join('') : `<p style="padding:16px; text-align:center; color:var(--text-muted); font-size:13px;">All properties are live and verified.</p>`}
                    </div>
                </div>

                <div class="panel" style="margin-bottom:0;">
                    <div class="panel-header">
                        <div class="panel-title">${icon('clock', 17)}<span>Settlement Queue</span></div>
                        <button type="button" class="btn btn-secondary btn-sm" data-nav-go="finance">Manage</button>
                    </div>
                    <div class="panel-body" style="padding:10px 16px;">
                        ${pendingSettlements.length ? pendingSettlements.map(s => `
                            <div style="display:flex; align-items:center; justify-content:space-between; gap:10px; padding:10px 4px; border-bottom:1px solid var(--border);">
                                <div>
                                    <div class="cell-primary">${esc(s.hotelId)}</div>
                                    <div class="cell-sub">${esc(s.period)} · ${s.paymentCount || 0} txns</div>
                                </div>
                                <div style="text-align:right;">
                                    <div class="cell-money">${esc(formatINR(s.netPayoutAmount))}</div>
                                    <span class="badge ${badgeClassForStatus(s.status)}">${esc(s.status)}</span>
                                </div>
                            </div>
                        `).join('') : `<p style="padding:16px; text-align:center; color:var(--text-muted); font-size:13px;">No pending settlements.</p>`}
                    </div>
                </div>
            </div>
        </div>

        <div class="panel">
            <div class="panel-header">
                <div>
                    <div class="panel-title">${icon('users', 17)}<span>All 16 Company Departments</span></div>
                    <div class="panel-sub">Click any department to open its workspace, queues, and tasks</div>
                </div>
                <button type="button" class="btn btn-secondary btn-sm" data-nav-go="staff">RBAC Matrix</button>
            </div>
            <div class="panel-body">
                ${DEPARTMENT_GROUPS.map(grp => {
                    const list = DEPARTMENTS.filter(d => d.group === grp.id);
                    return `
                        <div style="margin-bottom:18px;">
                            <div style="font-size:11px; font-weight:800; text-transform:uppercase; letter-spacing:0.06em; color:var(--text-muted); margin-bottom:10px;">${esc(grp.label)}</div>
                            <div class="grid-3">
                                ${list.map(d => {
                                    const openCnt = taskCountByDept[d.id] || 0;
                                    return `
                                        <div class="dept-card" data-nav-go="dept:${esc(d.id)}">
                                            <div class="dept-card-head">
                                                <div class="dept-icon">${icon(d.icon, 18)}</div>
                                                <div style="min-width:0; flex:1;">
                                                    <div class="cell-primary" style="font-size:13.5px;">${esc(d.shortName)}</div>
                                                    <div class="cell-sub">${esc(d.id)}</div>
                                                </div>
                                                ${openCnt ? `<span class="badge badge-info">${openCnt} open</span>` : `<span class="badge">0</span>`}
                                            </div>
                                            <p style="font-size:12px; color:var(--text-muted); line-height:1.45;">${esc(d.description)}</p>
                                        </div>
                                    `;
                                }).join('')}
                            </div>
                        </div>
                    `;
                }).join('')}
            </div>
        </div>

        <div class="panel">
            <div class="panel-header">
                <div class="panel-title">${icon('file-text', 17)}<span>Recent HQ Audit Activity</span></div>
                <button type="button" class="btn btn-secondary btn-sm" data-nav-go="audit">Full Audit Log</button>
            </div>
            <div class="panel-body" style="padding:8px 20px;">
                ${logs.slice(0, 5).map(l => `
                    <div style="display:flex; align-items:center; justify-content:space-between; gap:12px; padding:10px 0; border-bottom:1px solid var(--border); flex-wrap:wrap;">
                        <div>
                            <span class="badge badge-info" style="margin-right:6px;">${esc(l.action)}</span>
                            <strong style="font-size:13px;">${esc(l.actorEmail || l.actorUid)}</strong>
                            <span style="color:var(--text-muted); font-size:12px;"> (${esc(l.actorDept)}) → ${esc(l.targetPath)}</span>
                        </div>
                        <span class="cell-sub">${esc(formatRelativeTime(l.timestamp))}</span>
                    </div>
                `).join('') || `<p style="padding:18px; text-align:center; color:var(--text-muted);">No audit entries yet.</p>`}
            </div>
        </div>
    `;
}
