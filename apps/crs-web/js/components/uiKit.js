import { esc, DEPARTMENTS } from '../utils/crsUtils.js';
import { icon } from './icons.js';

export function showToast(message, type = 'info') {
    const root = document.getElementById('crs-toast-root');
    if (!root) return;
    const el = document.createElement('div');
    el.className = `toast is-${type}`;
    el.innerHTML = `${icon(type === 'success' ? 'check' : type === 'error' ? 'alert-triangle' : 'shield', 16)}<span>${esc(message)}</span>`;
    root.appendChild(el);
    setTimeout(() => {
        el.style.opacity = '0';
        el.style.transform = 'translateY(8px)';
        el.style.transition = 'all 180ms ease';
        setTimeout(() => el.remove(), 200);
    }, 3600);
}

export function openDrawer({ title, subtitle = '', bodyHtml = '', footerHtml = '', onMount }) {
    const root = document.getElementById('crs-drawer-root');
    if (!root) return;
    root.innerHTML = `
        <div class="drawer-overlay" data-drawer-backdrop>
            <aside class="drawer-panel" role="dialog" aria-modal="true" aria-label="${esc(title)}">
                <div class="drawer-header">
                    <div>
                        <div class="drawer-title">${esc(title)}</div>
                        ${subtitle ? `<div class="cell-sub">${esc(subtitle)}</div>` : ''}
                    </div>
                    <button type="button" class="btn-icon" data-drawer-close aria-label="Close drawer">${icon('x', 17)}</button>
                </div>
                <div class="drawer-body">${bodyHtml}</div>
                ${footerHtml ? `<div class="drawer-footer">${footerHtml}</div>` : ''}
            </aside>
        </div>
    `;
    const close = () => { root.innerHTML = ''; };
    root.querySelector('[data-drawer-close]')?.addEventListener('click', close);
    root.querySelector('[data-drawer-backdrop]')?.addEventListener('click', e => {
        if (e.target.hasAttribute('data-drawer-backdrop')) close();
    });
    if (typeof onMount === 'function') onMount(root, close);
    return close;
}

export function closeDrawer() {
    const root = document.getElementById('crs-drawer-root');
    if (root) root.innerHTML = '';
}

export function openModal({ title, bodyHtml = '', confirmLabel = 'Confirm', confirmClass = 'btn-primary', onConfirm, onMount }) {
    const root = document.getElementById('crs-modal-root');
    if (!root) return;
    root.innerHTML = `
        <div class="modal-overlay" data-modal-backdrop>
            <div class="modal-card" role="dialog" aria-modal="true" aria-label="${esc(title)}">
                <div class="modal-head">
                    <div class="drawer-title">${esc(title)}</div>
                    <button type="button" class="btn-icon" data-modal-close aria-label="Close modal">${icon('x', 17)}</button>
                </div>
                <div class="modal-body">${bodyHtml}</div>
                <div class="modal-foot">
                    <button type="button" class="btn btn-secondary" data-modal-close>Cancel</button>
                    <button type="button" class="btn ${confirmClass}" data-modal-confirm>${esc(confirmLabel)}</button>
                </div>
            </div>
        </div>
    `;
    const close = () => { root.innerHTML = ''; };
    root.querySelectorAll('[data-modal-close]').forEach(b => b.addEventListener('click', close));
    root.querySelector('[data-modal-backdrop]')?.addEventListener('click', e => {
        if (e.target.hasAttribute('data-modal-backdrop')) close();
    });
    root.querySelector('[data-modal-confirm]')?.addEventListener('click', async () => {
        if (typeof onConfirm === 'function') {
            const shouldClose = await onConfirm(root, close);
            if (shouldClose !== false) close();
        } else {
            close();
        }
    });
    if (typeof onMount === 'function') onMount(root, close);
}

/**
 * Confirmation modal with mandatory audit reason for sensitive CRS actions.
 */
export function confirmWithReason({ title, message, confirmLabel = 'Confirm', danger = false, placeholder = 'Reason (saved in Audit Log)', extraHtml = '' }) {
    return new Promise(resolve => {
        let resolved = false;
        const done = val => {
            if (!resolved) {
                resolved = true;
                resolve(val);
            }
        };
        openModal({
            title,
            confirmLabel,
            confirmClass: danger ? 'btn-danger' : 'btn-primary',
            bodyHtml: `
                <p style="font-size:13.5px; color:var(--text-secondary); margin-bottom:14px;">${esc(message)}</p>
                ${extraHtml}
                <div class="field" style="margin-top:12px;">
                    <label for="crs-reason-input">Audit Reason (required)</label>
                    <textarea id="crs-reason-input" class="textarea" placeholder="${esc(placeholder)}"></textarea>
                </div>
            `,
            onConfirm: root => {
                const reason = root.querySelector('#crs-reason-input')?.value.trim() || '';
                if (!reason) {
                    showToast('Please enter a reason for the audit log.', 'warning');
                    return false;
                }
                const utr = root.querySelector('#crs-utr-input')?.value.trim() || '';
                done({ confirmed: true, reason, utr });
                return true;
            }
        });
        document.querySelectorAll('#crs-modal-root [data-modal-close]').forEach(btn => {
            btn.addEventListener('click', () => done({ confirmed: false }), { once: true });
        });
    });
}

export function openCommandPalette({ properties = [], tasks = [], users = [], onNavigate }) {
    const root = document.getElementById('crs-cmd-root');
    if (!root) return;

    const baseItems = [
        { label: 'Executive Overview', sub: 'Command & Control', route: 'overview', ico: 'layout-dashboard' },
        { label: 'All Hotels & Marketplace Control', sub: 'Approve, suspend, commission, flags', route: 'properties', ico: 'building' },
        { label: 'Payments & Hotel Settlements', sub: 'Central Razorpay ledger & payouts', route: 'finance', ico: 'wallet' },
        { label: 'Unified Task & Ticket Board', sub: 'Kanban & table across 16 departments', route: 'tasks', ico: 'kanban' },
        { label: 'Platform Control (All 4 Apps)', sub: 'admin-html, admin-apk, user-html, user-apk', route: 'platform', ico: 'sliders' },
        { label: 'Staff & RBAC Permission Matrix', sub: 'Departments & granular permissions', route: 'staff', ico: 'users' },
        { label: 'Immutable Audit Logs', sub: 'Before/after diffs & actors', route: 'audit', ico: 'file-text' },
        ...DEPARTMENTS.map(d => ({ label: d.name, sub: `${d.id} workspace`, route: `dept:${d.id}`, ico: d.icon })),
        ...properties.map(p => ({ label: p.hotelName, sub: `Hotel · ${p.city} · ${p.approvalStatus}`, route: `properties`, ico: 'building' })),
        ...tasks.slice(0, 12).map(t => ({ label: t.title, sub: `Task · ${t.department} · ${t.status}`, route: `tasks`, ico: 'clipboard-check' })),
        ...users.slice(0, 12).map(u => ({ label: u.name || u.email, sub: `Staff · ${u.deptList.join(', ')}`, route: `staff`, ico: 'users' }))
    ];

    root.innerHTML = `
        <div class="cmd-overlay" data-cmd-backdrop>
            <div class="cmd-dialog" role="dialog" aria-modal="true" aria-label="Command palette">
                <div class="cmd-input-row">
                    ${icon('search', 18)}
                    <input id="crs-cmd-input" class="cmd-input" type="text" placeholder="Jump to any department, hotel, task, or setting…">
                    <span class="crs-cmd-kbd">ESC</span>
                </div>
                <div id="crs-cmd-list" class="cmd-list"></div>
            </div>
        </div>
    `;

    const close = () => { root.innerHTML = ''; };
    const input = root.querySelector('#crs-cmd-input');
    const list = root.querySelector('#crs-cmd-list');

    const renderList = query => {
        const q = String(query || '').trim().toLowerCase();
        const matches = q
            ? baseItems.filter(it => `${it.label} ${it.sub}`.toLowerCase().includes(q))
            : baseItems.slice(0, 16);
        if (!matches.length) {
            list.innerHTML = `<div class="empty-state" style="padding:28px;">No matching command or record.</div>`;
            return;
        }
        list.innerHTML = matches.slice(0, 20).map((it, i) => `
            <button type="button" class="cmd-item ${i === 0 ? 'active' : ''}" data-cmd-route="${esc(it.route)}">
                ${icon(it.ico, 17)}
                <div style="min-width:0;">
                    <div class="cell-primary" style="font-size:13px;">${esc(it.label)}</div>
                    <div class="cell-sub">${esc(it.sub)}</div>
                </div>
            </button>
        `).join('');
        list.querySelectorAll('[data-cmd-route]').forEach(btn => {
            btn.addEventListener('click', () => {
                onNavigate(btn.getAttribute('data-cmd-route'));
                close();
            });
        });
    };

    renderList('');
    input?.focus();
    input?.addEventListener('input', e => renderList(e.target.value));
    input?.addEventListener('keydown', e => {
        if (e.key === 'Escape') close();
        if (e.key === 'Enter') {
            list.querySelector('.cmd-item')?.click();
        }
    });
    root.querySelector('[data-cmd-backdrop]')?.addEventListener('click', e => {
        if (e.target.hasAttribute('data-cmd-backdrop')) close();
    });
}

export function emptyStateHtml(icoName, title, subtitle, actionHtml = '') {
    return `
        <div class="empty-state">
            <div class="empty-state-icon">${icon(icoName, 22)}</div>
            <h3>${esc(title)}</h3>
            <p style="font-size:13px; max-width:420px; margin:0 auto 14px;">${esc(subtitle)}</p>
            ${actionHtml}
        </div>
    `;
}

export function skeletonGridHtml(count = 4) {
    return `<div class="kpi-grid">${Array.from({ length: count }).map(() => `
        <div class="kpi-card">
            <div class="skeleton" style="width:55%; height:12px; margin-bottom:14px;"></div>
            <div class="skeleton" style="width:72%; height:28px; margin-bottom:10px;"></div>
            <div class="skeleton" style="width:45%; height:12px;"></div>
        </div>`).join('')}</div>`;
}
