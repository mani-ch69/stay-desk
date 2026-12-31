import { DEPARTMENTS, PERMISSION_KEYS, DEFAULT_ROLE_PERMISSIONS, esc, badgeClassForStatus, initials } from '../utils/crsUtils.js';
import { getAllUsers, can } from '../services/crsStore.js';
import { icon } from './icons.js';

let subTab = 'staff'; // 'staff' | 'matrix'

export function renderStaffRbacView() {
    const users = getAllUsers();
    const editable = can('staff.manage');

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Staff Directory &amp; RBAC Matrix</h1>
                <p class="page-hero-sub">Assign one or multiple company departments to each employee with server-enforced Firebase Auth Custom Claims and RTDB security rules.</p>
            </div>
            <div class="page-hero-actions">
                <div class="segmented">
                    <button type="button" class="seg-btn ${subTab === 'staff' ? 'active' : ''}" data-staff-tab="staff">Staff (${users.length})</button>
                    <button type="button" class="seg-btn ${subTab === 'matrix' ? 'active' : ''}" data-staff-tab="matrix">Permission Matrix (16×14)</button>
                </div>
                ${editable ? `<button type="button" class="btn btn-primary" data-open-staff-modal>${icon('plus', 16)}<span>Assign Staff</span></button>` : ''}
            </div>
        </div>

        ${subTab === 'staff' ? `
            <div class="panel">
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr><th>Staff Member</th><th>Firebase UID</th><th>Assigned Departments</th><th>Status</th><th style="text-align:right;">Actions</th></tr></thead>
                        <tbody>
                            ${users.map(u => `
                                <tr>
                                    <td>
                                        <div style="display:flex; align-items:center; gap:10px;">
                                            <div class="crs-avatar" style="width:32px; height:32px; font-size:11.5px;">${esc(initials(u.name || u.email))}</div>
                                            <div>
                                                <div class="cell-primary">${esc(u.name || u.email || u.uid)}</div>
                                                <div class="cell-sub">${esc(u.email || '—')} ${u.phone ? `· ${esc(u.phone)}` : ''}</div>
                                            </div>
                                        </div>
                                    </td>
                                    <td class="cell-sub" style="font-family:monospace;">${esc(u.uid)}</td>
                                    <td>
                                        <div style="display:flex; gap:5px; flex-wrap:wrap;">
                                            ${u.deptList.map(d => `<span class="badge ${d === 'SUPER_ADMIN' ? 'badge-purple' : 'badge-info'}">${esc(d)}</span>`).join('') || '<span class="cell-sub">None</span>'}
                                        </div>
                                    </td>
                                    <td><span class="badge ${badgeClassForStatus(u.status || 'ACTIVE')}">${esc(u.status || 'ACTIVE')}</span></td>
                                    <td style="text-align:right; white-space:nowrap;">
                                        ${editable ? `
                                            <button type="button" class="btn btn-secondary btn-sm" data-edit-staff="${esc(u.uid)}">Edit Roles</button>
                                            ${u.status !== 'INACTIVE' ? `<button type="button" class="btn btn-ghost btn-sm" style="color:var(--danger);" data-revoke-staff="${esc(u.uid)}">Revoke</button>` : ''}
                                        ` : '<span class="cell-sub">Read-only</span>'}
                                    </td>
                                </tr>
                            `).join('') || `<tr><td colspan="5" style="text-align:center; padding:32px; color:var(--text-muted);">No CRS staff assigned yet. Click "Assign Staff" to add department leads.</td></tr>`}
                        </tbody>
                    </table>
                </div>
            </div>
        ` : `
            <div class="panel">
                <div class="panel-header">
                    <div>
                        <div class="panel-title">${icon('shield-check', 17)}<span>Default 16-Department × 14-Permission Matrix</span></div>
                        <div class="panel-sub">Enforced in firebase/functions/crs/constants.js and firebase/database.rules.json</div>
                    </div>
                </div>
                <div class="table-wrap">
                    <table class="data-table">
                        <thead>
                            <tr>
                                <th>Department</th>
                                ${PERMISSION_KEYS.map(p => `<th title="${esc(p.key)}" style="text-align:center;">${esc(p.label.split(' ')[0])}</th>`).join('')}
                            </tr>
                        </thead>
                        <tbody>
                            ${DEPARTMENTS.map(d => {
                                const perms = DEFAULT_ROLE_PERMISSIONS[d.id] || {};
                                return `
                                    <tr>
                                        <td><div class="cell-primary">${esc(d.shortName)}</div><div class="cell-sub">${esc(d.id)}</div></td>
                                        ${PERMISSION_KEYS.map(p => `<td style="text-align:center;">${perms[p.key] ? `<span style="color:var(--success); font-weight:800;">●</span>` : `<span style="color:var(--border-strong);">—</span>`}</td>`).join('')}
                                    </tr>
                                `;
                            }).join('')}
                        </tbody>
                    </table>
                </div>
            </div>
        `}
    `;
}

export function bindStaffRbacEvents(rerender) {
    document.querySelectorAll('[data-staff-tab]').forEach(btn => {
        btn.addEventListener('click', () => {
            subTab = btn.getAttribute('data-staff-tab');
            rerender();
        });
    });
}
