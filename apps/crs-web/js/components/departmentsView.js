import { DEPT_BY_ID, esc, formatINR, formatRelativeTime, badgeClassForStatus, isSlaBreached } from '../utils/crsUtils.js';
import { state, getAllTasks, getMergedProperties, getAllPayments, getAllSettlements, getAllUsers, can } from '../services/crsStore.js';
import { icon } from './icons.js';
import { emptyStateHtml } from './uiKit.js';

function renderDepartmentSpecialtyPanel(deptId) {
    const props = getMergedProperties();
    const payments = getAllPayments();
    const settlements = getAllSettlements();
    const campaigns = Object.values(state.campaigns || {});
    const vendors = Object.values(state.vendors || {});

    if (deptId === 'FINANCE') {
        const pending = settlements.filter(s => s.status !== 'PAID');
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('wallet', 17)}<span>Pending Hotel Settlements &amp; Central Ledger</span></div>
                    <button type="button" class="btn btn-primary btn-sm" data-nav-go="finance">Open Full Finance Desk</button>
                </div>
                <div class="panel-body">
                    <p class="cell-sub" style="margin-bottom:10px;">${payments.length} ledger payments · ${pending.length} unsettled batches ready for Finance action.</p>
                </div>
            </div>`;
    }
    if (deptId === 'IT_TECH') {
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('cpu', 17)}<span>4-App Remote Control &amp; System Health</span></div>
                    <button type="button" class="btn btn-primary btn-sm" data-nav-go="platform">Open Platform Control</button>
                </div>
                <div class="panel-body">
                    <p class="cell-sub">Toggle maintenance mode, announcement banners, APK force updates, and feature flags for <strong>admin-html</strong>, <strong>admin-apk</strong>, <strong>user-html</strong>, and <strong>user-apk</strong>.</p>
                </div>
            </div>`;
    }
    if (deptId === 'MARKETING' || deptId === 'REVENUE') {
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('megaphone', 17)}<span>Active Coupons, Banners &amp; Pricing Campaigns</span></div>
                    ${can('campaigns.manage') ? `<button type="button" class="btn btn-primary btn-sm" data-open-campaign-modal>${icon('plus', 15)}<span>New Campaign</span></button>` : ''}
                </div>
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr><th>Code</th><th>Title</th><th>Type</th><th>Discount</th><th>Status</th></tr></thead>
                        <tbody>
                            ${campaigns.map(c => `
                                <tr>
                                    <td class="cell-primary" style="font-family:monospace;">${esc(c.code)}</td>
                                    <td>${esc(c.title || c.code)}</td>
                                    <td><span class="badge badge-info">${esc(c.type || 'COUPON')}</span></td>
                                    <td class="cell-money">${Number(c.discountPercent || 0)}%</td>
                                    <td><span class="badge ${c.active ? 'badge-success' : 'badge-warning'}">${c.active ? 'ACTIVE' : 'PAUSED'}</span></td>
                                </tr>
                            `).join('') || `<tr><td colspan="5" style="text-align:center; padding:22px; color:var(--text-muted);">No active campaigns yet.</td></tr>`}
                        </tbody>
                    </table>
                </div>
            </div>`;
    }
    if (deptId === 'PROJECT' || deptId === 'SUPPLY_BD' || deptId === 'QA_AUDIT' || deptId === 'CONTENT') {
        const pipe = props.filter(p => p.approvalStatus === 'LEAD' || p.approvalStatus === 'PENDING' || !p.bankVerified);
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('clipboard-check', 17)}<span>Onboarding &amp; Quality Pipeline (${pipe.length})</span></div>
                    <button type="button" class="btn btn-secondary btn-sm" data-nav-go="properties">Open All Hotels</button>
                </div>
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr><th>Hotel</th><th>City</th><th>Stage</th><th>Bank KYC</th><th>Rooms</th></tr></thead>
                        <tbody>
                            ${pipe.map(h => `
                                <tr class="is-clickable" data-open-hotel="${esc(h.hotelId)}">
                                    <td class="cell-primary">${esc(h.hotelName)}</td>
                                    <td>${esc(h.city)}</td>
                                    <td><span class="badge ${badgeClassForStatus(h.approvalStatus)}">${esc(h.approvalStatus)}</span></td>
                                    <td><span class="badge ${h.bankVerified ? 'badge-success' : 'badge-warning'}">${h.bankVerified ? 'Verified' : 'Pending'}</span></td>
                                    <td>${h.roomsCount || 0}</td>
                                </tr>
                            `).join('') || `<tr><td colspan="5" style="text-align:center; padding:22px; color:var(--text-muted);">All hotels are live &amp; verified!</td></tr>`}
                        </tbody>
                    </table>
                </div>
            </div>`;
    }
    if (deptId === 'SECURITY') {
        const flagged = props.filter(p => p.payoutHold || !p.bankVerified || p.approvalStatus === 'SUSPENDED');
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('lock', 17)}<span>Risk, KYC &amp; Payout Hold Watchlist (${flagged.length})</span></div>
                    <button type="button" class="btn btn-secondary btn-sm" data-nav-go="audit">Audit Logs</button>
                </div>
                <div class="panel-body">
                    ${flagged.map(h => `
                        <div style="display:flex; align-items:center; justify-content:space-between; padding:10px 0; border-bottom:1px solid var(--border); cursor:pointer;" data-open-hotel="${esc(h.hotelId)}">
                            <div><div class="cell-primary">${esc(h.hotelName)}</div><div class="cell-sub">${esc(h.payoutHoldReason || h.bankSummary || 'Verification required')}</div></div>
                            <span class="badge badge-danger">${h.payoutHold ? 'PAYOUT HOLD' : h.approvalStatus}</span>
                        </div>
                    `).join('') || `<p class="cell-sub">Zero flagged hotels right now.</p>`}
                </div>
            </div>`;
    }
    if (deptId === 'PROCUREMENT') {
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('package', 17)}<span>Vendor &amp; Infrastructure Contracts (${vendors.length})</span></div>
                </div>
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr><th>Vendor</th><th>Category</th><th>Monthly Cost</th><th>Renewal</th></tr></thead>
                        <tbody>
                            ${vendors.map(v => `
                                <tr>
                                    <td class="cell-primary">${esc(v.name)}</td>
                                    <td>${esc(v.category)}</td>
                                    <td class="cell-money">${esc(formatINR(v.monthlyCost || 0))}</td>
                                    <td><span class="badge ${badgeClassForStatus(v.renewalStatus === 'DUE_SOON' ? 'PENDING' : 'ACTIVE')}">${esc(v.renewalStatus || 'ACTIVE')}</span></td>
                                </tr>
                            `).join('') || `<tr><td colspan="4" style="text-align:center; padding:22px; color:var(--text-muted);">No vendor contracts tracked yet.</td></tr>`}
                        </tbody>
                    </table>
                </div>
            </div>`;
    }
    if (deptId === 'HR') {
        const users = getAllUsers();
        return `
            <div class="panel">
                <div class="panel-header">
                    <div class="panel-title">${icon('users', 17)}<span>Team Roster (${users.length} Staff)</span></div>
                    <button type="button" class="btn btn-secondary btn-sm" data-nav-go="staff">Manage RBAC</button>
                </div>
                <div class="panel-body">
                    <p class="cell-sub">${users.filter(u => u.status === 'ACTIVE').length} active employees across StayDesk HQ departments.</p>
                </div>
            </div>`;
    }
    return '';
}

export function renderDepartmentView(deptId) {
    const dept = DEPT_BY_ID[deptId] || DEPT_BY_ID.CALL_CENTER;
    const tasks = getAllTasks().filter(t => t.department === dept.id);
    const staff = getAllUsers().filter(u => u.deptList.includes(dept.id) || u.deptList.includes('SUPER_ADMIN'));
    const openCnt = tasks.filter(t => t.status !== 'DONE').length;
    const breached = tasks.filter(isSlaBreached).length;

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">
                    <span class="dept-icon">${icon(dept.icon, 20)}</span>
                    <span>${esc(dept.name)}</span>
                    <span class="badge badge-info">${esc(dept.id)}</span>
                </h1>
                <p class="page-hero-sub">${esc(dept.description)}</p>
            </div>
            <div class="page-hero-actions">
                <button type="button" class="btn btn-secondary" data-nav-go="tasks">${icon('kanban', 16)}<span>All Tasks Board</span></button>
                <button type="button" class="btn btn-primary" data-open-create-task data-preset-dept="${esc(dept.id)}">${icon('plus', 16)}<span>Assign ${esc(dept.shortName)} Task</span></button>
            </div>
        </div>

        <section class="kpi-grid">
            <div class="kpi-card">
                <div class="kpi-top"><span class="kpi-label">Open Queue</span><span class="kpi-icon-box">${icon('inbox', 17)}</span></div>
                <div class="kpi-value">${openCnt}</div>
                <div class="kpi-foot"><span>${tasks.length} total tasks</span></div>
            </div>
            <div class="kpi-card ${breached ? 'accent-red' : 'accent-green'}">
                <div class="kpi-top"><span class="kpi-label">SLA Breached</span><span class="kpi-icon-box" style="background:${breached ? 'var(--danger-soft)' : 'var(--success-soft)'}; color:${breached ? 'var(--danger)' : 'var(--success)'};">${icon('clock', 17)}</span></div>
                <div class="kpi-value">${breached}</div>
                <div class="kpi-foot"><span>${breached ? 'Immediate escalation needed' : 'All tasks on schedule'}</span></div>
            </div>
            <div class="kpi-card accent-teal">
                <div class="kpi-top"><span class="kpi-label">Assigned Team</span><span class="kpi-icon-box" style="background:var(--accent-soft); color:var(--accent);">${icon('users', 17)}</span></div>
                <div class="kpi-value">${staff.length}</div>
                <div class="kpi-foot"><span>Including Super Admins</span></div>
            </div>
        </section>

        ${renderDepartmentSpecialtyPanel(dept.id)}

        <div class="panel">
            <div class="panel-header">
                <div>
                    <div class="panel-title">${icon('clipboard-check', 17)}<span>${esc(dept.shortName)} Task Queue</span></div>
                    <div class="panel-sub">Click any row to open details, update status, reassign, or add comments</div>
                </div>
            </div>
            ${tasks.length ? `
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr><th>Task</th><th>Priority</th><th>Status</th><th>Hotel</th><th>SLA Due</th></tr></thead>
                        <tbody>
                            ${tasks.map(t => {
                                const late = isSlaBreached(t);
                                return `
                                    <tr class="is-clickable" data-open-task="${esc(t.id)}">
                                        <td><div class="cell-primary">${esc(t.title)}</div><div class="cell-sub">${esc(t.description || '')}</div></td>
                                        <td><span class="badge ${badgeClassForStatus(t.priority)}">${esc(t.priority)}</span></td>
                                        <td><span class="badge ${badgeClassForStatus(t.status)}">${esc(t.status)}</span></td>
                                        <td class="cell-sub">${esc(t.relatedHotelId || 'HQ')}</td>
                                        <td style="${late ? 'color:var(--danger); font-weight:700;' : ''}">${late ? 'BREACHED · ' : ''}${esc(formatRelativeTime(t.dueAt))}</td>
                                    </tr>
                                `;
                            }).join('')}
                        </tbody>
                    </table>
                </div>
            ` : emptyStateHtml('inbox', `No tasks assigned to ${dept.shortName}`, 'Assign work directly to this department using the button above.', `<button type="button" class="btn btn-primary btn-sm" data-open-create-task data-preset-dept="${esc(dept.id)}">+ Assign Task</button>`)}
        </div>
    `;
}
