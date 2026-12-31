import { esc, formatDateTime, badgeClassForStatus } from '../utils/crsUtils.js';
import { getAllAuditLogs } from '../services/crsStore.js';
import { icon } from './icons.js';
import { emptyStateHtml } from './uiKit.js';

let searchText = '';

export function renderAuditLogsView() {
    const all = getAllAuditLogs();
    const filtered = searchText
        ? all.filter(l => `${l.action} ${l.actorEmail} ${l.actorUid} ${l.actorDept} ${l.targetPath} ${l.reason}`.toLowerCase().includes(searchText.toLowerCase()))
        : all;

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Immutable Audit Logs</h1>
                <p class="page-hero-sub">Every role change, hotel approval, payout hold/release, UTR payment, and platform config toggle is recorded server-side (clients cannot edit or delete logs).</p>
            </div>
            <div class="page-hero-actions">
                <button type="button" class="btn btn-secondary" data-export-audit>${icon('download', 16)}<span>Export CSV</span></button>
            </div>
        </div>

        <div class="panel">
            <div class="toolbar">
                <div class="search-input-wrap">
                    ${icon('search', 15)}
                    <input id="audit-search-input" class="input" type="search" placeholder="Filter by action, email, department, hotel path, or reason…" value="${esc(searchText)}">
                </div>
                <span class="cell-sub">${filtered.length} entries</span>
            </div>
            ${filtered.length ? `
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr><th>Timestamp</th><th>Action</th><th>Actor</th><th>Department</th><th>Target</th><th>Reason</th></tr></thead>
                        <tbody>
                            ${filtered.map(l => `
                                <tr class="is-clickable" data-open-audit="${esc(l.id)}">
                                    <td class="cell-sub">${esc(formatDateTime(l.timestamp))}</td>
                                    <td><span class="badge ${badgeClassForStatus(l.action.includes('HOLD') || l.action.includes('REVOKE') ? 'ON_HOLD' : 'OPEN')}">${esc(l.action)}</span></td>
                                    <td class="cell-primary">${esc(l.actorEmail || l.actorUid)}</td>
                                    <td><span class="badge">${esc(l.actorDept || 'SYSTEM')}</span></td>
                                    <td class="cell-sub" style="font-family:monospace;">${esc(l.targetPath)}</td>
                                    <td class="cell-sub">${esc(l.reason || '—')}</td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table>
                </div>
            ` : emptyStateHtml('file-text', 'No audit logs yet', 'Actions performed via CRS Cloud Functions are logged automatically here.')}
        </div>
    `;
}

export function bindAuditLogsEvents(rerender) {
    document.getElementById('audit-search-input')?.addEventListener('input', e => {
        searchText = e.target.value;
        rerender();
        const el = document.getElementById('audit-search-input');
        if (el) { el.focus(); el.setSelectionRange(searchText.length, searchText.length); }
    });
}
