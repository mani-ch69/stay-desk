import {
    DEPARTMENTS,
    DEPARTMENT_GROUPS,
    DEPT_BY_ID,
    PERMISSION_KEYS,
    PLATFORM_APPS,
    esc,
    formatINR,
    formatDateTime,
    normalizeDeptList,
    toDeptMap,
    initials,
    downloadCsv,
    badgeClassForStatus
} from './utils/crsUtils.js';
import { buildPreviewSnapshot } from './utils/previewData.js';
import {
    ensureFirebase,
    signInEmail,
    signInGoogle,
    signOutCrs,
    onAuthChanged,
    resolveCrsAccess,
    subscribePath,
    callCrsFunction,
    getDb
} from './services/crsFirebase.js';
import {
    state,
    getMergedProperties,
    getAllTasks,
    getAllPayments,
    getAllSettlements,
    getAllUsers,
    getAllAuditLogs,
    can
} from './services/crsStore.js';
import { icon } from './components/icons.js';
import {
    showToast,
    openDrawer,
    openModal,
    confirmWithReason,
    openCommandPalette
} from './components/uiKit.js';
import { renderOverviewView } from './components/overviewView.js';
import { renderPropertiesView, bindPropertiesViewEvents } from './components/propertiesView.js';
import { renderFinanceView, bindFinanceViewEvents } from './components/financeView.js';
import { renderTasksBoardView, bindTasksViewEvents } from './components/tasksBoardView.js';
import { renderPlatformControlView } from './components/platformControlView.js';
import { renderStaffRbacView, bindStaffRbacEvents } from './components/staffRbacView.js';
import { renderAuditLogsView, bindAuditLogsEvents } from './components/auditLogsView.js';
import { renderDepartmentView } from './components/departmentsView.js';

let unsubs = [];

function clearRealtimeSubscriptions() {
    for (const u of unsubs) { try { u(); } catch { /* ignore */ } }
    unsubs = [];
}

function applyTheme(theme) {
    state.theme = theme === 'dark' ? 'dark' : 'light';
    document.documentElement.setAttribute('data-theme', state.theme);
    try { localStorage.setItem('staydesk_crs_theme', state.theme); } catch { /* ignore */ }
    const btn = document.getElementById('crs-theme-toggle');
    if (btn) btn.innerHTML = icon(state.theme === 'dark' ? 'sun' : 'moon', 17);
}

function showScreen(screenId) {
    ['crs-auth-screen', 'crs-denied-screen', 'crs-app-shell'].forEach(id => {
        document.getElementById(id)?.classList.toggle('hidden', id !== screenId);
    });
}

function navigate(route) {
    state.route = route || 'overview';
    document.getElementById('crs-app-shell')?.classList.remove('mobile-nav-open');
    renderApp();
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

function renderSidebar() {
    const nav = document.getElementById('crs-sidebar-nav');
    if (!nav) return;
    const tasks = getAllTasks();
    const openTotal = tasks.filter(t => t.status !== 'DONE').length;
    const openByDept = {};
    for (const t of tasks) {
        if (t.status !== 'DONE') openByDept[t.department] = (openByDept[t.department] || 0) + 1;
    }

    const coreLinks = [
        { route: 'overview', label: 'Executive Overview', ico: 'layout-dashboard' },
        { route: 'properties', label: 'Hotels & Marketplace', ico: 'building', badge: getMergedProperties().length },
        { route: 'finance', label: 'Payments & Settlements', ico: 'wallet' },
        { route: 'tasks', label: 'Task & Ticket Board', ico: 'kanban', badge: openTotal, alert: tasks.some(t => t.status !== 'DONE' && t.dueAt && Date.now() > t.dueAt) },
        { route: 'platform', label: 'Platform Control (4 Apps)', ico: 'sliders' },
        { route: 'staff', label: 'Staff & RBAC Matrix', ico: 'users' },
        { route: 'audit', label: 'Audit Logs', ico: 'file-text' }
    ];

    nav.innerHTML = `
        <div class="crs-nav-group">
            <div class="crs-nav-group-label">HQ Control Plane</div>
            ${coreLinks.map(l => `
                <button type="button" class="crs-nav-item ${state.route === l.route ? 'active' : ''}" data-nav-go="${esc(l.route)}">
                    ${icon(l.ico, 17)}
                    <span class="crs-nav-label">${esc(l.label)}</span>
                    ${l.badge !== undefined && l.badge > 0 ? `<span class="crs-nav-badge ${l.alert ? 'is-alert' : ''}">${l.badge}</span>` : ''}
                </button>
            `).join('')}
        </div>
        ${DEPARTMENT_GROUPS.map(grp => {
            const list = DEPARTMENTS.filter(d => d.group === grp.id);
            return `
                <div class="crs-nav-group">
                    <div class="crs-nav-group-label">${esc(grp.label)}</div>
                    ${list.map(d => {
                        const cnt = openByDept[d.id] || 0;
                        const route = `dept:${d.id}`;
                        return `
                            <button type="button" class="crs-nav-item ${state.route === route ? 'active' : ''}" data-nav-go="${esc(route)}" title="${esc(d.name)}">
                                ${icon(d.icon, 16)}
                                <span class="crs-nav-label">${esc(d.shortName)}</span>
                                ${cnt > 0 ? `<span class="crs-nav-badge">${cnt}</span>` : ''}
                            </button>
                        `;
                    }).join('')}
                </div>
            `;
        }).join('')}
    `;
}

function updateTopbarMeta() {
    const titleEl = document.getElementById('crs-page-title');
    const crumbEl = document.getElementById('crs-breadcrumb');
    const anyMaint = PLATFORM_APPS.some(a => state.platform_config?.[a.id]?.maintenanceMode === true);
    const pill = document.getElementById('crs-system-pill');
    const pillTxt = document.getElementById('crs-system-pill-text');
    if (pill && pillTxt) {
        pill.classList.toggle('is-warn', anyMaint);
        pillTxt.textContent = anyMaint ? 'MAINTENANCE' : 'ALL LIVE';
    }

    if (state.actor) {
        document.getElementById('crs-user-avatar').textContent = initials(state.actor.name || state.actor.email);
        document.getElementById('crs-user-name').textContent = state.actor.name || state.actor.email || 'HQ User';
        document.getElementById('crs-user-role').textContent = state.actor.isSuperAdmin
            ? 'Super Admin (Founder)'
            : (state.actor.departments.join(' · ') || 'CRS Staff');
    }

    document.getElementById('crs-demo-banner')?.classList.toggle('hidden', state.mode !== 'PREVIEW');

    const map = {
        overview: ['StayDesk HQ / Command', 'Executive Overview'],
        properties: ['StayDesk HQ / Marketplace', 'Hotels & Property Control'],
        finance: ['StayDesk HQ / Finance', 'Payments & Hotel Settlements'],
        tasks: ['StayDesk HQ / Operations', 'Unified Task & Ticket Board'],
        platform: ['StayDesk HQ / IT Department', 'Platform Control (4 Apps)'],
        staff: ['StayDesk HQ / Governance', 'Staff & RBAC Matrix'],
        audit: ['StayDesk HQ / Compliance', 'Immutable Audit Logs']
    };
    let [crumb, title] = map[state.route] || ['StayDesk HQ', 'Overview'];
    if (state.route.startsWith('dept:')) {
        const dId = state.route.slice(5);
        const dept = DEPT_BY_ID[dId];
        crumb = `StayDesk HQ / Department / ${dId}`;
        title = dept?.name || dId;
    }
    if (crumbEl) crumbEl.textContent = crumb;
    if (titleEl) titleEl.textContent = title;
}

function renderWorkspace() {
    const root = document.getElementById('crs-workspace');
    if (!root) return;
    let html = '';
    if (state.route === 'overview') html = renderOverviewView();
    else if (state.route === 'properties') html = renderPropertiesView();
    else if (state.route === 'finance') html = renderFinanceView();
    else if (state.route === 'tasks') html = renderTasksBoardView();
    else if (state.route === 'platform') html = renderPlatformControlView();
    else if (state.route === 'staff') html = renderStaffRbacView();
    else if (state.route === 'audit') html = renderAuditLogsView();
    else if (state.route.startsWith('dept:')) html = renderDepartmentView(state.route.slice(5));
    else html = renderOverviewView();

    root.innerHTML = html;

    if (state.route === 'properties') bindPropertiesViewEvents(renderWorkspaceAndBind);
    if (state.route === 'finance') bindFinanceViewEvents(renderWorkspaceAndBind);
    if (state.route === 'tasks') bindTasksViewEvents(renderWorkspaceAndBind);
    if (state.route === 'staff') bindStaffRbacEvents(renderWorkspaceAndBind);
    if (state.route === 'audit') bindAuditLogsEvents(renderWorkspaceAndBind);
    bindWorkspaceActions();
}

function renderWorkspaceAndBind() {
    renderSidebar();
    updateTopbarMeta();
    renderWorkspace();
    bindNavLinks();
}

function renderApp() {
    renderWorkspaceAndBind();
}

function bindNavLinks() {
    document.querySelectorAll('[data-nav-go]').forEach(el => {
        el.onclick = () => navigate(el.getAttribute('data-nav-go'));
    });
}

// ---- PERSISTENCE HELPERS (Preview in-memory vs Live Cloud Function / RTDB) ----
async function persistWithFallback(fnName, payload, previewApply, liveFallback) {
    if (state.mode === 'PREVIEW') {
        previewApply();
        renderApp();
        showToast('Updated in Local Preview Mode (not saved to Firebase).', 'success');
        return;
    }
    try {
        await callCrsFunction(fnName, payload);
        showToast('Saved & logged in CRS.', 'success');
    } catch (err) {
        if (typeof liveFallback === 'function' && state.actor?.isSuperAdmin) {
            await liveFallback();
            showToast('Saved directly via Super Admin RTDB access (deploy Cloud Functions for full audit logs).', 'warning');
        } else {
            showToast(err?.message || 'Action failed.', 'error');
        }
    }
}

// ---- DRAWERS & MODALS ----
function openHotelDrawer(hotelId) {
    const h = getMergedProperties().find(x => x.hotelId === hotelId);
    if (!h) return;
    const editable = can('properties.manage');
    const flags = h.featureFlags || {};

    openDrawer({
        title: h.hotelName,
        subtitle: `${h.hotelId} · ${h.city}`,
        bodyHtml: `
            <div style="display:grid; gap:16px;">
                <div style="display:flex; gap:8px; flex-wrap:wrap;">
                    <span class="badge ${badgeClassForStatus(h.approvalStatus)}">${esc(h.approvalStatus)}</span>
                    <span class="badge badge-purple">${esc(h.billingModel || 'BOTH')}</span>
                    <span class="badge ${h.bankVerified ? 'badge-success' : 'badge-warning'}">${h.bankVerified ? 'Bank Verified' : 'KYC Pending'}</span>
                    ${h.payoutHold ? `<span class="badge badge-danger">PAYOUT HOLD</span>` : ''}
                </div>
                <div class="json-box"><strong>Saved Bank / UPI:</strong> ${esc(h.bankSummary || 'Not submitted')}</div>
                <div class="form-grid">
                    <div class="field">
                        <label>Approval Status</label>
                        <select id="hd-status" class="select" ${editable ? '' : 'disabled'}>
                            ${['LEAD', 'PENDING', 'LIVE', 'SUSPENDED', 'REJECTED'].map(s => `<option value="${s}" ${h.approvalStatus === s ? 'selected' : ''}>${s}</option>`).join('')}
                        </select>
                    </div>
                    <div class="field">
                        <label>Billing Model</label>
                        <select id="hd-billing" class="select" ${editable ? '' : 'disabled'}>
                            ${['BOTH', 'COMMISSION', 'SUBSCRIPTION'].map(s => `<option value="${s}" ${h.billingModel === s ? 'selected' : ''}>${s}</option>`).join('')}
                        </select>
                    </div>
                    <div class="field">
                        <label>Commission (%)</label>
                        <input id="hd-comm" class="input" type="number" min="0" max="60" value="${Number(h.commissionPercent ?? 15)}" ${editable ? '' : 'disabled'}>
                    </div>
                    <div class="field">
                        <label>Monthly Subscription (₹)</label>
                        <input id="hd-sub" class="input" type="number" min="0" value="${Number(h.monthlySubscriptionInr || 0)}" ${editable ? '' : 'disabled'}>
                    </div>
                </div>
                <div style="display:grid; gap:10px; padding-top:8px; border-top:1px solid var(--border);">
                    <label style="display:flex; justify-content:space-between; align-items:center; font-weight:600;">
                        <span>Featured on Marketplace</span>
                        <input id="hd-featured" type="checkbox" ${h.featured ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                    </label>
                    <label style="display:flex; justify-content:space-between; align-items:center; font-weight:600;">
                        <span>Bank Details Verified</span>
                        <input id="hd-bank" type="checkbox" ${h.bankVerified ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                    </label>
                    <label style="display:flex; justify-content:space-between; align-items:center; font-weight:600;">
                        <span>Feature: Online Booking</span>
                        <input id="hd-fl-online" type="checkbox" ${flags.onlineBooking !== false ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                    </label>
                    <label style="display:flex; justify-content:space-between; align-items:center; font-weight:600;">
                        <span>Feature: Pay at Hotel</span>
                        <input id="hd-fl-pah" type="checkbox" ${flags.payAtHotel !== false ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                    </label>
                    <label style="display:flex; justify-content:space-between; align-items:center; font-weight:600;">
                        <span>Feature: iCal OTA Sync</span>
                        <input id="hd-fl-ical" type="checkbox" ${flags.icalSync !== false ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                    </label>
                    <label style="display:flex; justify-content:space-between; align-items:center; font-weight:600;">
                        <span>Feature: Room Service</span>
                        <input id="hd-fl-rs" type="checkbox" ${flags.roomService === true ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                    </label>
                </div>
            </div>
        `,
        footerHtml: `
            ${can('payouts.hold') ? `<button type="button" class="btn ${h.payoutHold ? 'btn-success' : 'btn-danger'} btn-sm" id="hd-toggle-hold">${h.payoutHold ? 'Release Payout Hold' : 'Hold Payout'}</button>` : ''}
            ${editable ? `<button type="button" class="btn btn-primary btn-sm" id="hd-save">Save Changes</button>` : ''}
        `,
        onMount: (root, close) => {
            root.querySelector('#hd-save')?.addEventListener('click', async () => {
                const patch = {
                    approvalStatus: root.querySelector('#hd-status').value,
                    billingModel: root.querySelector('#hd-billing').value,
                    commissionPercent: Number(root.querySelector('#hd-comm').value || 0),
                    monthlySubscriptionInr: Number(root.querySelector('#hd-sub').value || 0),
                    featured: root.querySelector('#hd-featured').checked,
                    bankVerified: root.querySelector('#hd-bank').checked,
                    featureFlags: {
                        onlineBooking: root.querySelector('#hd-fl-online').checked,
                        payAtHotel: root.querySelector('#hd-fl-pah').checked,
                        icalSync: root.querySelector('#hd-fl-ical').checked,
                        roomService: root.querySelector('#hd-fl-rs').checked
                    }
                };
                await persistWithFallback(
                    'updateHotelControl',
                    { hotelId, patch, reason: 'Updated from CRS Hotels Control Drawer' },
                    () => { state.properties[hotelId] = { ...(state.properties[hotelId] || h), ...patch }; },
                    () => getDb().ref(`crs/properties/${hotelId}`).update({ ...patch, updatedAt: Date.now() })
                );
                close();
            });
            root.querySelector('#hd-toggle-hold')?.addEventListener('click', async () => {
                const nextHold = !h.payoutHold;
                const res = await confirmWithReason({
                    title: nextHold ? 'Hold Hotel Payouts' : 'Release Hotel Payout Hold',
                    message: `${nextHold ? 'Freeze' : 'Release'} settlements for ${h.hotelName}?`,
                    confirmLabel: nextHold ? 'Enable Hold' : 'Release Hold',
                    danger: nextHold
                });
                if (!res.confirmed) return;
                await persistWithFallback(
                    'toggleHotelPayoutHold',
                    { hotelId, payoutHold: nextHold, reason: res.reason },
                    () => { state.properties[hotelId] = { ...(state.properties[hotelId] || h), payoutHold: nextHold, payoutHoldReason: nextHold ? res.reason : '' }; },
                    () => getDb().ref(`crs/properties/${hotelId}`).update({ payoutHold: nextHold, payoutHoldReason: nextHold ? res.reason : '' })
                );
                close();
            });
        }
    });
}

function openCreateTaskModal(presetDept = 'CALL_CENTER') {
    const hotels = getMergedProperties();
    const users = getAllUsers();
    openModal({
        title: 'Assign New Department Task',
        confirmLabel: 'Create & Assign',
        bodyHtml: `
            <div class="form-grid">
                <div class="field span-2"><label>Task Title</label><input id="nt-title" class="input" placeholder="e.g. Verify hotel KYC documents"></div>
                <div class="field"><label>Department (All 16)</label><select id="nt-dept" class="select">${DEPARTMENTS.map(d => `<option value="${d.id}" ${d.id === presetDept ? 'selected' : ''}>${esc(d.name)}</option>`).join('')}</select></div>
                <div class="field"><label>Priority</label><select id="nt-priority" class="select"><option value="LOW">LOW (72h SLA)</option><option value="MEDIUM" selected>MEDIUM (24h SLA)</option><option value="HIGH">HIGH (6h SLA)</option><option value="URGENT">URGENT (2h SLA)</option></select></div>
                <div class="field"><label>Assignee</label><select id="nt-assignee" class="select"><option value="">Unassigned</option>${users.map(u => `<option value="${esc(u.uid)}">${esc(u.name || u.email)}</option>`).join('')}</select></div>
                <div class="field"><label>Related Hotel</label><select id="nt-hotel" class="select"><option value="">General HQ</option>${hotels.map(h => `<option value="${esc(h.hotelId)}">${esc(h.hotelName)}</option>`).join('')}</select></div>
                <div class="field span-2"><label>Description</label><textarea id="nt-desc" class="textarea" placeholder="Instructions, booking #, or context…"></textarea></div>
            </div>
        `,
        onConfirm: async root => {
            const title = root.querySelector('#nt-title').value.trim();
            if (!title) { showToast('Task title is required.', 'warning'); return false; }
            const payload = {
                title,
                department: root.querySelector('#nt-dept').value,
                priority: root.querySelector('#nt-priority').value,
                assigneeUid: root.querySelector('#nt-assignee').value,
                relatedHotelId: root.querySelector('#nt-hotel').value,
                description: root.querySelector('#nt-desc').value.trim()
            };
            const slaHours = { URGENT: 2, HIGH: 6, MEDIUM: 24, LOW: 72 }[payload.priority] || 24;
            const localTask = { id: `tsk_${Date.now()}`, ...payload, status: 'OPEN', createdAt: Date.now(), dueAt: Date.now() + slaHours * 3600000 };
            await persistWithFallback(
                'createCrsTask',
                payload,
                () => { state.tasks[localTask.id] = localTask; },
                () => getDb().ref(`crs/tasks/${localTask.id}`).set(localTask)
            );
            return true;
        }
    });
}

function openTaskDrawer(taskId) {
    const t = getAllTasks().find(x => x.id === taskId);
    if (!t) return;
    const users = getAllUsers();
    const comments = Object.values(t.comments || {}).sort((a, b) => Number(a.createdAt || 0) - Number(b.createdAt || 0));

    openDrawer({
        title: t.title,
        subtitle: `${t.department} · ${t.priority} · Due ${formatDateTime(t.dueAt)}`,
        bodyHtml: `
            <div style="display:grid; gap:16px;">
                <p style="font-size:13.5px; color:var(--text-secondary);">${esc(t.description || 'No description provided.')}</p>
                <div class="form-grid">
                    <div class="field"><label>Status</label><select id="td-status" class="select">${['OPEN', 'IN_PROGRESS', 'REVIEW', 'DONE'].map(s => `<option value="${s}" ${t.status === s ? 'selected' : ''}>${s}</option>`).join('')}</select></div>
                    <div class="field"><label>Assignee</label><select id="td-assignee" class="select"><option value="">Unassigned</option>${users.map(u => `<option value="${esc(u.uid)}" ${t.assigneeUid === u.uid ? 'selected' : ''}>${esc(u.name || u.email)}</option>`).join('')}</select></div>
                </div>
                <div class="field"><label>Add Update / Comment</label><textarea id="td-comment" class="textarea" placeholder="Write handoff note or resolution…"></textarea></div>
                ${comments.length ? `
                    <div style="padding-top:12px; border-top:1px solid var(--border); display:grid; gap:8px;">
                        <div class="cell-primary" style="font-size:12px; text-transform:uppercase; color:var(--text-muted);">Timeline</div>
                        ${comments.map(c => `<div class="json-box"><strong>${esc(c.authorName || c.authorUid)}</strong> (${esc(c.authorDept || '')}) · ${esc(formatDateTime(c.createdAt))}\n${esc(c.text)}</div>`).join('')}
                    </div>
                ` : ''}
            </div>
        `,
        footerHtml: `<button type="button" class="btn btn-primary btn-sm" id="td-save">Save Task Update</button>`,
        onMount: (root, close) => {
            root.querySelector('#td-save')?.addEventListener('click', async () => {
                const status = root.querySelector('#td-status').value;
                const assigneeUid = root.querySelector('#td-assignee').value;
                const comment = root.querySelector('#td-comment').value.trim();
                await persistWithFallback(
                    'updateCrsTaskStatus',
                    { taskId, status, assigneeUid, comment },
                    () => {
                        state.tasks[taskId].status = status;
                        state.tasks[taskId].assigneeUid = assigneeUid;
                        if (comment) {
                            state.tasks[taskId].comments = { ...(state.tasks[taskId].comments || {}), [`c_${Date.now()}`]: { authorName: state.actor.name, authorDept: 'SUPER_ADMIN', text: comment, createdAt: Date.now() } };
                        }
                    },
                    () => getDb().ref(`crs/tasks/${taskId}`).update({ status, assigneeUid, updatedAt: Date.now() })
                );
                close();
            });
        }
    });
}

function openStaffModal(editUid = '') {
    const existing = editUid ? getAllUsers().find(u => u.uid === editUid) : null;
    const selected = new Set(existing?.deptList || []);
    openModal({
        title: existing ? `Edit Roles — ${existing.name || existing.email}` : 'Assign CRS Staff & Departments',
        confirmLabel: 'Save Staff Access',
        bodyHtml: `
            <div class="form-grid">
                <div class="field span-2"><label>Firebase Auth UID</label><input id="sm-uid" class="input" value="${esc(existing?.uid || '')}" ${existing ? 'readonly' : ''} placeholder="Paste user UID from Firebase Authentication"></div>
                <div class="field"><label>Full Name</label><input id="sm-name" class="input" value="${esc(existing?.name || '')}" placeholder="Staff name"></div>
                <div class="field"><label>Email</label><input id="sm-email" class="input" type="email" value="${esc(existing?.email || '')}" placeholder="staff@staydesk.in"></div>
                <div class="field span-2">
                    <label>Departments (select one or more)</label>
                    <div style="display:grid; grid-template-columns:repeat(2, minmax(0,1fr)); gap:6px; max-height:220px; overflow-y:auto; padding:8px; border:1px solid var(--border); border-radius:10px; background:var(--bg-subtle);">
                        ${DEPARTMENTS.map(d => `<label style="display:flex; align-items:center; gap:7px; font-size:12px; font-weight:600;"><input type="checkbox" data-sm-dept="${d.id}" ${selected.has(d.id) ? 'checked' : ''}>${esc(d.shortName)}</label>`).join('')}
                    </div>
                </div>
            </div>
        `,
        onConfirm: async root => {
            const uid = root.querySelector('#sm-uid').value.trim();
            const name = root.querySelector('#sm-name').value.trim();
            const email = root.querySelector('#sm-email').value.trim();
            const depts = Array.from(root.querySelectorAll('[data-sm-dept]:checked')).map(el => el.getAttribute('data-sm-dept'));
            if (!uid || !depts.length) { showToast('UID and at least 1 department are required.', 'warning'); return false; }
            const deptMap = toDeptMap(depts);
            await persistWithFallback(
                'assignCrsStaff',
                { uid, name, email, departments: deptMap, status: 'ACTIVE' },
                () => { state.users[uid] = { uid, name: name || email, email, departments: deptMap, status: 'ACTIVE' }; },
                () => getDb().ref(`crs/users/${uid}`).set({ uid, name: name || email, email, departments: deptMap, status: 'ACTIVE', updatedAt: Date.now() })
            );
            return true;
        }
    });
}

function openGenerateSettlementModal() {
    const hotels = getMergedProperties();
    openModal({
        title: 'Generate Hotel Settlement Batch',
        confirmLabel: 'Generate Settlement',
        bodyHtml: `
            <div class="form-grid">
                <div class="field span-2"><label>Hotel</label><select id="gs-hotel" class="select">${hotels.map(h => `<option value="${esc(h.hotelId)}">${esc(h.hotelName)} (${esc(h.city)})</option>`).join('')}</select></div>
                <div class="field"><label>Period Code</label><input id="gs-period" class="input" value="2026-W53"></div>
                <div class="field"><label>Manual Adjustment (₹)</label><input id="gs-adj" class="input" type="number" value="0"></div>
                <div class="field span-2"><label>Notes</label><textarea id="gs-notes" class="textarea" placeholder="Weekly settlement batch…"></textarea></div>
            </div>
        `,
        onConfirm: async root => {
            const hotelId = root.querySelector('#gs-hotel').value;
            const period = root.querySelector('#gs-period').value.trim();
            const manualAdjustment = Number(root.querySelector('#gs-adj').value || 0);
            const notes = root.querySelector('#gs-notes').value.trim();
            await persistWithFallback(
                'generateHotelSettlement',
                { hotelId, period, manualAdjustment, notes },
                () => {
                    const id = `stl_${Date.now()}`;
                    const hotel = hotels.find(h => h.hotelId === hotelId);
                    state.settlements[id] = { id, hotelId, period, paymentCount: 0, onlineGross: 0, commissionDeducted: 0, taxDeducted: 0, subscriptionAdjusted: hotel?.monthlySubscriptionInr || 0, payAtHotelCommissionDue: 0, netPayoutAmount: 0, status: hotel?.payoutHold ? 'ON_HOLD' : 'PENDING_APPROVAL', createdAt: Date.now() };
                }
            );
            return true;
        }
    });
}

function openCampaignModal() {
    openModal({
        title: 'Create Marketing Campaign / Coupon',
        confirmLabel: 'Launch Campaign',
        bodyHtml: `
            <div class="form-grid">
                <div class="field"><label>Code</label><input id="cm-code" class="input" placeholder="WELCOME10"></div>
                <div class="field"><label>Type</label><select id="cm-type" class="select"><option value="COUPON">COUPON</option><option value="BANNER">BANNER</option></select></div>
                <div class="field span-2"><label>Title</label><input id="cm-title" class="input" placeholder="Flat 10% off first booking"></div>
                <div class="field"><label>Discount (%)</label><input id="cm-disc" class="input" type="number" min="0" max="80" value="10"></div>
            </div>
        `,
        onConfirm: async root => {
            const code = root.querySelector('#cm-code').value.trim().toUpperCase();
            if (!code) { showToast('Code required.', 'warning'); return false; }
            const entry = {
                id: `cmp_${Date.now()}`,
                code,
                type: root.querySelector('#cm-type').value,
                title: root.querySelector('#cm-title').value.trim() || code,
                discountPercent: Number(root.querySelector('#cm-disc').value || 0),
                active: true,
                createdAt: Date.now()
            };
            if (state.mode === 'PREVIEW') {
                state.campaigns[entry.id] = entry;
                renderApp();
                showToast('Campaign added in Preview Mode.', 'success');
            } else {
                await getDb().ref(`crs/campaigns/${entry.id}`).set(entry);
                showToast('Campaign saved.', 'success');
            }
            return true;
        }
    });
}

// ---- WORKSPACE ACTION BINDINGS ----
function bindWorkspaceActions() {
    bindNavLinks();
    document.querySelectorAll('[data-open-hotel]').forEach(el => {
        el.onclick = e => { e.stopPropagation(); openHotelDrawer(el.getAttribute('data-open-hotel')); };
    });
    document.querySelectorAll('[data-open-create-task]').forEach(el => {
        el.onclick = () => openCreateTaskModal(el.getAttribute('data-preset-dept') || 'CALL_CENTER');
    });
    document.querySelectorAll('[data-open-task]').forEach(el => {
        el.onclick = () => openTaskDrawer(el.getAttribute('data-open-task'));
    });
    document.querySelectorAll('[data-open-staff-modal]').forEach(el => {
        el.onclick = () => openStaffModal();
    });
    document.querySelectorAll('[data-edit-staff]').forEach(el => {
        el.onclick = () => openStaffModal(el.getAttribute('data-edit-staff'));
    });
    document.querySelectorAll('[data-revoke-staff]').forEach(el => {
        el.onclick = async () => {
            const uid = el.getAttribute('data-revoke-staff');
            const res = await confirmWithReason({ title: 'Revoke Staff Access', message: `Immediately deactivate CRS access for ${uid}?`, confirmLabel: 'Revoke Access', danger: true });
            if (!res.confirmed) return;
            await persistWithFallback(
                'revokeCrsStaff',
                { uid, reason: res.reason },
                () => { if (state.users[uid]) state.users[uid].status = 'INACTIVE'; },
                () => getDb().ref(`crs/users/${uid}`).update({ status: 'INACTIVE', updatedAt: Date.now() })
            );
        };
    });
    document.querySelectorAll('[data-open-generate-settlement]').forEach(el => {
        el.onclick = () => openGenerateSettlementModal();
    });
    document.querySelectorAll('[data-open-campaign-modal]').forEach(el => {
        el.onclick = () => openCampaignModal();
    });
    document.querySelectorAll('[data-stl-action]').forEach(btn => {
        btn.onclick = async () => {
            const id = btn.getAttribute('data-stl-id');
            const nextStatus = btn.getAttribute('data-stl-action');
            const isPaid = nextStatus === 'PAID';
            const res = await confirmWithReason({
                title: `Update Settlement → ${nextStatus}`,
                message: `Confirm moving settlement ${id} to ${nextStatus}?`,
                confirmLabel: `Mark ${nextStatus}`,
                danger: nextStatus === 'ON_HOLD',
                extraHtml: isPaid ? `<div class="field"><label for="crs-utr-input">UTR / Bank Payout Reference (required)</label><input id="crs-utr-input" class="input" placeholder="e.g. UTR63659820144"></div>` : ''
            });
            if (!res.confirmed) return;
            if (isPaid && !res.utr) { showToast('UTR reference is required to mark Paid.', 'warning'); return; }
            await persistWithFallback(
                'updateSettlementStatus',
                { settlementId: id, status: nextStatus, reason: res.reason, utrReference: res.utr },
                () => {
                    state.settlements[id].status = nextStatus;
                    state.settlements[id].statusReason = res.reason;
                    if (isPaid) { state.settlements[id].utrReference = res.utr; state.settlements[id].paidAt = Date.now(); }
                },
                () => getDb().ref(`crs/settlements/${id}`).update({ status: nextStatus, statusReason: res.reason, ...(isPaid ? { utrReference: res.utr, paidAt: Date.now() } : {}) })
            );
        };
    });
    document.querySelectorAll('[data-save-platform]').forEach(btn => {
        btn.onclick = async () => {
            const appId = btn.getAttribute('data-save-platform');
            const card = document.querySelector(`[data-platform-card="${appId}"]`);
            if (!card) return;
            const patch = { ...(state.platform_config?.[appId] || {}) };
            card.querySelectorAll('[data-pc-field]').forEach(inp => {
                const key = inp.getAttribute('data-pc-field');
                if (inp.type === 'checkbox') patch[key] = inp.checked;
                else if (inp.type === 'number') patch[key] = Number(inp.value || 1);
                else patch[key] = inp.value;
            });
            card.querySelectorAll('[data-pc-pay]').forEach(inp => {
                patch.paymentModes = { ...(patch.paymentModes || {}), [inp.getAttribute('data-pc-pay')]: inp.checked };
            });
            card.querySelectorAll('[data-pc-flag]').forEach(inp => {
                patch.featureFlags = { ...(patch.featureFlags || {}), [inp.getAttribute('data-pc-flag')]: inp.checked };
            });
            await persistWithFallback(
                'updatePlatformConfig',
                { appId, config: patch, reason: `Updated ${appId} settings from CRS Platform Control` },
                () => { state.platform_config[appId] = patch; },
                () => getDb().ref(`crs/platform_config/${appId}`).set({ ...patch, updatedAt: Date.now() })
            );
        };
    });
    document.querySelectorAll('[data-open-audit]').forEach(el => {
        el.onclick = () => {
            const log = getAllAuditLogs().find(l => l.id === el.getAttribute('data-open-audit'));
            if (!log) return;
            openDrawer({
                title: log.action,
                subtitle: `${log.actorEmail || log.actorUid} · ${formatDateTime(log.timestamp)}`,
                bodyHtml: `
                    <div style="display:grid; gap:14px;">
                        <div><span class="badge">${esc(log.actorDept || 'SYSTEM')}</span> <span class="cell-sub">${esc(log.targetPath)}</span></div>
                        ${log.reason ? `<div class="json-box"><strong>Reason:</strong> ${esc(log.reason)}</div>` : ''}
                        <div><div class="cell-primary" style="margin-bottom:6px;">Before</div><pre class="json-box">${esc(JSON.stringify(log.before ?? null, null, 2))}</pre></div>
                        <div><div class="cell-primary" style="margin-bottom:6px;">After</div><pre class="json-box">${esc(JSON.stringify(log.after ?? null, null, 2))}</pre></div>
                    </div>
                `
            });
        };
    });
    document.querySelector('[data-export-properties]')?.addEventListener('click', () => {
        downloadCsv('staydesk-hotels.csv', ['Hotel ID', 'Name', 'City', 'Status', 'Billing', 'Commission %', 'Subscription INR', 'Payout Hold'], getMergedProperties().map(h => [h.hotelId, h.hotelName, h.city, h.approvalStatus, h.billingModel, h.commissionPercent, h.monthlySubscriptionInr, h.payoutHold]));
    });
    document.querySelector('[data-export-finance]')?.addEventListener('click', () => {
        downloadCsv('staydesk-settlements.csv', ['ID', 'Hotel', 'Period', 'Online Gross', 'Commission', 'Tax', 'Sub/PAH Offset', 'Net Payout', 'Status', 'UTR'], getAllSettlements().map(s => [s.id, s.hotelId, s.period, s.onlineGross, s.commissionDeducted, s.taxDeducted, Number(s.subscriptionAdjusted || 0) + Number(s.payAtHotelCommissionDue || 0), s.netPayoutAmount, s.status, s.utrReference]));
    });
    document.querySelector('[data-export-audit]')?.addEventListener('click', () => {
        downloadCsv('staydesk-audit-logs.csv', ['Time', 'Action', 'Actor', 'Department', 'Target', 'Reason'], getAllAuditLogs().map(l => [formatDateTime(l.timestamp), l.action, l.actorEmail || l.actorUid, l.actorDept, l.targetPath, l.reason]));
    });
}

// ---- LIVE FIREBASE SYNC ----
function startLiveSync() {
    clearRealtimeSubscriptions();
    const paths = [
        ['hotels', 'rawHotels'],
        ['crs/properties', 'properties'],
        ['crs/payments', 'payments'],
        ['crs/settlements', 'settlements'],
        ['crs/subscriptions', 'subscriptions'],
        ['crs/tasks', 'tasks'],
        ['crs/tickets', 'tickets'],
        ['crs/users', 'users'],
        ['crs/campaigns', 'campaigns'],
        ['crs/vendors', 'vendors'],
        ['crs/platform_config', 'platform_config'],
        ['crs/audit_logs', 'audit_logs']
    ];
    for (const [dbPath, key] of paths) {
        unsubs.push(subscribePath(dbPath, val => {
            state[key] = val;
            renderApp();
        }, err => {
            console.warn(`CRS read denied/error for ${dbPath}:`, err.message);
        }));
    }
}

function enterPreviewMode() {
    clearRealtimeSubscriptions();
    const snap = buildPreviewSnapshot();
    state.mode = 'PREVIEW';
    state.actor = { uid: 'preview_founder', name: 'Founder (Preview)', email: 'founder@staydesk.in', isSuperAdmin: true, departments: ['SUPER_ADMIN'], customPermissions: {} };
    Object.assign(state, snap, { rawHotels: {} });
    showScreen('crs-app-shell');
    renderApp();
}

// ---- BOOTSTRAP ----
function init() {
    applyTheme(state.theme);
    ensureFirebase();

    document.getElementById('crs-theme-toggle')?.addEventListener('click', () => {
        applyTheme(state.theme === 'dark' ? 'light' : 'dark');
    });
    document.getElementById('crs-sidebar-collapse')?.addEventListener('click', () => {
        document.getElementById('crs-app-shell')?.classList.toggle('sidebar-collapsed');
    });
    document.getElementById('crs-brand-home')?.addEventListener('click', () => {
        const shell = document.getElementById('crs-app-shell');
        if (shell?.classList.contains('sidebar-collapsed')) shell.classList.remove('sidebar-collapsed');
        else navigate('overview');
    });
    document.getElementById('crs-mobile-menu')?.addEventListener('click', () => {
        document.getElementById('crs-app-shell')?.classList.toggle('mobile-nav-open');
    });
    document.getElementById('crs-sidebar-backdrop')?.addEventListener('click', () => {
        document.getElementById('crs-app-shell')?.classList.remove('mobile-nav-open');
    });
    document.getElementById('crs-quick-task-btn')?.addEventListener('click', () => openCreateTaskModal());
    document.getElementById('crs-system-pill')?.addEventListener('click', () => navigate('platform'));
    document.getElementById('crs-cmd-open')?.addEventListener('click', () => {
        openCommandPalette({ properties: getMergedProperties(), tasks: getAllTasks(), users: getAllUsers(), onNavigate: navigate });
    });
    window.addEventListener('keydown', e => {
        if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
            e.preventDefault();
            if (!document.getElementById('crs-app-shell')?.classList.contains('hidden')) {
                openCommandPalette({ properties: getMergedProperties(), tasks: getAllTasks(), users: getAllUsers(), onNavigate: navigate });
            }
        }
    });

    const errBox = document.getElementById('auth-error');
    const showAuthErr = msg => {
        if (!errBox) return;
        errBox.textContent = msg;
        errBox.classList.remove('hidden');
    };

    document.getElementById('crs-login-form')?.addEventListener('submit', async e => {
        e.preventDefault();
        errBox?.classList.add('hidden');
        try {
            await signInEmail(document.getElementById('crs-email').value.trim(), document.getElementById('crs-password').value);
        } catch (err) {
            showAuthErr(err.message || 'Sign in failed.');
        }
    });
    document.getElementById('crs-btn-google-login')?.addEventListener('click', async () => {
        errBox?.classList.add('hidden');
        try { await signInGoogle(); } catch (err) { showAuthErr(err.message || 'Google sign-in failed.'); }
    });
    document.getElementById('crs-btn-demo-mode')?.addEventListener('click', enterPreviewMode);
    document.getElementById('crs-exit-demo')?.addEventListener('click', () => {
        state.mode = 'LIVE';
        showScreen('crs-auth-screen');
    });
    document.getElementById('crs-btn-signout')?.addEventListener('click', async () => {
        clearRealtimeSubscriptions();
        if (state.mode === 'PREVIEW') { state.mode = 'LIVE'; showScreen('crs-auth-screen'); return; }
        await signOutCrs();
    });
    document.getElementById('crs-btn-denied-signout')?.addEventListener('click', () => signOutCrs());
    document.getElementById('crs-btn-copy-uid')?.addEventListener('click', () => {
        const uid = document.getElementById('denied-uid-box')?.textContent || '';
        navigator.clipboard?.writeText(uid).then(() => showToast('UID copied!', 'success'));
    });

    onAuthChanged(async user => {
        if (state.mode === 'PREVIEW') return;
        if (!user) {
            clearRealtimeSubscriptions();
            state.actor = null;
            showScreen('crs-auth-screen');
            return;
        }
        try {
            const access = await resolveCrsAccess(user);
            if (!access.allowed) {
                clearRealtimeSubscriptions();
                document.getElementById('denied-uid-box').textContent = user.uid;
                showScreen('crs-denied-screen');
                return;
            }
            state.mode = 'LIVE';
            state.actor = {
                uid: user.uid,
                name: access.profile?.name || user.displayName || user.email || 'HQ User',
                email: user.email || access.profile?.email || '',
                isSuperAdmin: access.isSuperAdmin,
                departments: normalizeDeptList(access.profile?.departments),
                customPermissions: access.profile?.customPermissions || {}
            };
            showScreen('crs-app-shell');
            startLiveSync();
            renderApp();
        } catch (err) {
            showAuthErr(err.message || 'Unable to verify CRS access.');
            showScreen('crs-auth-screen');
        }
    });
}

init();
