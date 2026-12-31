import { esc, formatINR, badgeClassForStatus } from '../utils/crsUtils.js';
import { getMergedProperties, can } from '../services/crsStore.js';
import { icon } from './icons.js';
import { emptyStateHtml } from './uiKit.js';

let filterText = '';
let filterStatus = 'ALL';

export function renderPropertiesView() {
    const all = getMergedProperties();
    const filtered = all.filter(p => {
        if (filterStatus !== 'ALL' && p.approvalStatus !== filterStatus) return false;
        if (!filterText) return true;
        return `${p.hotelName} ${p.hotelId} ${p.city} ${p.tier}`.toLowerCase().includes(filterText.toLowerCase());
    });

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Multi-Hotel Marketplace Control</h1>
                <p class="page-hero-sub">Approve or suspend properties, configure Commission % and Monthly Subscription fees, control per-hotel feature flags, bank verification, and payout holds.</p>
            </div>
            <div class="page-hero-actions">
                <button type="button" class="btn btn-secondary" data-export-properties>${icon('download', 16)}<span>Export CSV</span></button>
                <button type="button" class="btn btn-primary" data-open-create-task data-preset-dept="PROJECT">${icon('plus', 16)}<span>New Onboarding Task</span></button>
            </div>
        </div>

        <div class="panel">
            <div class="toolbar">
                <div class="search-input-wrap">
                    ${icon('search', 15)}
                    <input id="prop-search-input" class="input" type="search" placeholder="Search hotel name, ID, or city…" value="${esc(filterText)}">
                </div>
                <select id="prop-status-filter" class="select" aria-label="Filter by status">
                    <option value="ALL" ${filterStatus === 'ALL' ? 'selected' : ''}>All Statuses (${all.length})</option>
                    <option value="LIVE" ${filterStatus === 'LIVE' ? 'selected' : ''}>LIVE</option>
                    <option value="PENDING" ${filterStatus === 'PENDING' ? 'selected' : ''}>PENDING</option>
                    <option value="LEAD" ${filterStatus === 'LEAD' ? 'selected' : ''}>LEAD</option>
                    <option value="SUSPENDED" ${filterStatus === 'SUSPENDED' ? 'selected' : ''}>SUSPENDED</option>
                    <option value="REJECTED" ${filterStatus === 'REJECTED' ? 'selected' : ''}>REJECTED</option>
                </select>
            </div>

            ${filtered.length ? `
                <div class="table-wrap">
                    <table class="data-table">
                        <thead>
                            <tr>
                                <th>Property</th>
                                <th>Approval</th>
                                <th>Billing Model</th>
                                <th>Commission / Sub</th>
                                <th>Bank / Payout</th>
                                <th>Flags</th>
                                <th style="text-align:right;">Action</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${filtered.map(h => `
                                <tr class="is-clickable" data-open-hotel="${esc(h.hotelId)}">
                                    <td>
                                        <div class="cell-primary">${esc(h.hotelName)} ${h.featured ? `<span class="badge badge-teal" style="margin-left:4px;">Featured</span>` : ''}</div>
                                        <div class="cell-sub">${esc(h.hotelId)} · ${esc(h.city)} · ${h.roomsCount || 0} rooms</div>
                                    </td>
                                    <td><span class="badge ${badgeClassForStatus(h.approvalStatus)}">${esc(h.approvalStatus)}</span></td>
                                    <td><span class="badge badge-purple">${esc(h.billingModel || 'BOTH')}</span></td>
                                    <td>
                                        <div class="cell-money">${Number(h.commissionPercent ?? 15)}%</div>
                                        <div class="cell-sub">${esc(formatINR(h.monthlySubscriptionInr || 0))}/mo</div>
                                    </td>
                                    <td>
                                        <div style="display:flex; gap:5px; flex-wrap:wrap;">
                                            <span class="badge ${h.bankVerified ? 'badge-success' : 'badge-warning'}">${h.bankVerified ? 'Bank Verified' : 'KYC Pending'}</span>
                                            ${h.payoutHold ? `<span class="badge badge-danger">HOLD</span>` : ''}
                                        </div>
                                        <div class="cell-sub">${esc(h.bankSummary || '—')}</div>
                                    </td>
                                    <td>
                                        <div style="display:flex; gap:4px; flex-wrap:wrap;">
                                            <span class="badge ${h.featureFlags?.onlineBooking ? 'badge-success' : ''}">Online</span>
                                            <span class="badge ${h.featureFlags?.payAtHotel ? 'badge-info' : ''}">PAH</span>
                                            <span class="badge ${h.featureFlags?.icalSync ? 'badge-teal' : ''}">iCal</span>
                                        </div>
                                    </td>
                                    <td style="text-align:right;">
                                        <button type="button" class="btn btn-secondary btn-sm" data-open-hotel="${esc(h.hotelId)}">${can('properties.manage') ? 'Manage' : 'View'}</button>
                                    </td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table>
                </div>
            ` : emptyStateHtml('building', 'No matching hotels', 'Adjust your filters or wait for properties to register via admin-html / admin-apk.')}
        </div>
    `;
}

export function bindPropertiesViewEvents(rerender) {
    document.getElementById('prop-search-input')?.addEventListener('input', e => {
        filterText = e.target.value;
        rerender();
        const input = document.getElementById('prop-search-input');
        if (input) { input.focus(); input.setSelectionRange(filterText.length, filterText.length); }
    });
    document.getElementById('prop-status-filter')?.addEventListener('change', e => {
        filterStatus = e.target.value;
        rerender();
    });
}
