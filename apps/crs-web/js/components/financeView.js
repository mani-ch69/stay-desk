import { esc, formatINR, formatDateTime, badgeClassForStatus } from '../utils/crsUtils.js';
import { getAllPayments, getAllSettlements, getMergedProperties, can } from '../services/crsStore.js';
import { icon } from './icons.js';
import { emptyStateHtml } from './uiKit.js';

let activeSubTab = 'settlements'; // 'settlements' | 'payments' | 'calculator'

export function renderFinanceView() {
    const payments = getAllPayments();
    const settlements = getAllSettlements();
    const hotels = getMergedProperties();
    const hotelName = id => hotels.find(h => h.hotelId === id)?.hotelName || id;

    const totalGross = payments.filter(p => p.collectedBy === 'CRS').reduce((s, p) => s + Number(p.grossAmount || 0), 0);
    const totalComm = payments.reduce((s, p) => s + Number(p.commissionAmount || 0), 0);
    const totalPaidOut = settlements.filter(s => s.status === 'PAID').reduce((s, x) => s + Number(x.netPayoutAmount || 0), 0);
    const totalPending = settlements.filter(s => s.status === 'PENDING_APPROVAL' || s.status === 'APPROVED').reduce((s, x) => s + Number(x.netPayoutAmount || 0), 0);
    const totalHold = settlements.filter(s => s.status === 'ON_HOLD').reduce((s, x) => s + Number(x.netPayoutAmount || 0), 0);

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Central Payments &amp; Hotel Settlements</h1>
                <p class="page-hero-sub">Guest payments land in StayDesk CRS (Central Razorpay) first. Commission %, GST/TCS, monthly subscription fees, and Pay-at-Hotel dues are netted before payout release to hotel accounts.</p>
            </div>
            <div class="page-hero-actions">
                <button type="button" class="btn btn-secondary" data-export-finance>${icon('download', 16)}<span>Export CSV</span></button>
                ${can('settlements.manage') ? `<button type="button" class="btn btn-primary" data-open-generate-settlement>${icon('plus', 16)}<span>Generate Settlement</span></button>` : ''}
            </div>
        </div>

        <section class="kpi-grid">
            <div class="kpi-card">
                <div class="kpi-top"><span class="kpi-label">CRS Collected (Gross)</span><span class="kpi-icon-box">${icon('indian-rupee', 17)}</span></div>
                <div class="kpi-value">${esc(formatINR(totalGross))}</div>
                <div class="kpi-foot"><span>${payments.filter(p => p.collectedBy === 'CRS').length} online captures</span></div>
            </div>
            <div class="kpi-card accent-teal">
                <div class="kpi-top"><span class="kpi-label">StayDesk Commission</span><span class="kpi-icon-box" style="background:var(--accent-soft); color:var(--accent);">${icon('trending-up', 17)}</span></div>
                <div class="kpi-value">${esc(formatINR(totalComm))}</div>
                <div class="kpi-foot"><span>Both % &amp; subscription billing</span></div>
            </div>
            <div class="kpi-card accent-green">
                <div class="kpi-top"><span class="kpi-label">Paid to Hotels</span><span class="kpi-icon-box" style="background:var(--success-soft); color:var(--success);">${icon('check', 17)}</span></div>
                <div class="kpi-value">${esc(formatINR(totalPaidOut))}</div>
                <div class="kpi-foot"><span>UTR verified payouts</span></div>
            </div>
            <div class="kpi-card accent-amber">
                <div class="kpi-top"><span class="kpi-label">Pending Approval</span><span class="kpi-icon-box" style="background:var(--warning-soft); color:var(--warning);">${icon('clock', 17)}</span></div>
                <div class="kpi-value">${esc(formatINR(totalPending))}</div>
                <div class="kpi-foot"><span style="color:var(--danger); font-weight:700;">${esc(formatINR(totalHold))} on hold</span></div>
            </div>
        </section>

        <div class="panel">
            <div class="toolbar" style="justify-content:space-between;">
                <div class="segmented" role="tablist">
                    <button type="button" class="seg-btn ${activeSubTab === 'settlements' ? 'active' : ''}" data-fin-tab="settlements">Hotel Settlements (${settlements.length})</button>
                    <button type="button" class="seg-btn ${activeSubTab === 'payments' ? 'active' : ''}" data-fin-tab="payments">Payment Ledger (${payments.length})</button>
                    <button type="button" class="seg-btn ${activeSubTab === 'calculator' ? 'active' : ''}" data-fin-tab="calculator">Net Payout Simulator</button>
                </div>
            </div>

            ${activeSubTab === 'settlements' ? (settlements.length ? `
                <div class="table-wrap">
                    <table class="data-table">
                        <thead>
                            <tr><th>Hotel / Period</th><th>Online Gross</th><th>Comm. + Tax</th><th>Sub / PAH Offset</th><th>Net Payout</th><th>Status / UTR</th><th style="text-align:right;">Actions</th></tr>
                        </thead>
                        <tbody>
                            ${settlements.map(s => `
                                <tr>
                                    <td>
                                        <div class="cell-primary">${esc(hotelName(s.hotelId))}</div>
                                        <div class="cell-sub">${esc(s.period)} · ${s.paymentCount || 0} txns</div>
                                    </td>
                                    <td class="cell-money">${esc(formatINR(s.onlineGross))}</td>
                                    <td class="cell-money" style="color:var(--accent);">-${esc(formatINR(Number(s.commissionDeducted || 0) + Number(s.taxDeducted || 0)))}</td>
                                    <td class="cell-money" style="color:var(--warning);">-${esc(formatINR(Number(s.subscriptionAdjusted || 0) + Number(s.payAtHotelCommissionDue || 0)))}</td>
                                    <td class="cell-money" style="font-size:14px;">${esc(formatINR(s.netPayoutAmount))}</td>
                                    <td>
                                        <span class="badge ${badgeClassForStatus(s.status)}">${esc(s.status)}</span>
                                        ${s.utrReference ? `<div class="cell-sub">UTR: ${esc(s.utrReference)}</div>` : ''}
                                        ${s.statusReason ? `<div class="cell-sub" style="color:var(--danger);">${esc(s.statusReason)}</div>` : ''}
                                    </td>
                                    <td style="text-align:right; white-space:nowrap;">
                                        ${can('settlements.manage') && s.status === 'PENDING_APPROVAL' ? `<button type="button" class="btn btn-primary btn-sm" data-stl-action="APPROVED" data-stl-id="${esc(s.id)}">Approve</button>` : ''}
                                        ${can('settlements.manage') && (s.status === 'APPROVED' || s.status === 'PENDING_APPROVAL') ? `<button type="button" class="btn btn-success btn-sm" data-stl-action="PAID" data-stl-id="${esc(s.id)}">Mark Paid</button>` : ''}
                                        ${can('payouts.hold') && s.status !== 'PAID' && s.status !== 'ON_HOLD' ? `<button type="button" class="btn btn-secondary btn-sm" data-stl-action="ON_HOLD" data-stl-id="${esc(s.id)}">Hold</button>` : ''}
                                        ${can('payouts.hold') && s.status === 'ON_HOLD' ? `<button type="button" class="btn btn-secondary btn-sm" data-stl-action="PENDING_APPROVAL" data-stl-id="${esc(s.id)}">Release</button>` : ''}
                                    </td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table>
                </div>
            ` : emptyStateHtml('wallet', 'No settlements generated yet', 'Generate a settlement batch to calculate net payout after commission, GST/TCS, and subscription dues.')) : ''}

            ${activeSubTab === 'payments' ? (payments.length ? `
                <div class="table-wrap">
                    <table class="data-table">
                        <thead>
                            <tr><th>Booking / Guest</th><th>Hotel</th><th>Collector</th><th>Gross</th><th>Commission</th><th>Tax</th><th>Hotel Net / Due</th><th>Status</th><th>Date</th></tr>
                        </thead>
                        <tbody>
                            ${payments.map(p => `
                                <tr>
                                    <td><div class="cell-primary">#${esc(p.bookingNumber || p.bookingId || p.id)}</div><div class="cell-sub">${esc(p.guestName || 'Guest')} · ${esc(p.razorpayPaymentId || p.source || '')}</div></td>
                                    <td>${esc(hotelName(p.hotelId))}</td>
                                    <td><span class="badge ${p.collectedBy === 'CRS' ? 'badge-info' : 'badge-warning'}">${esc(p.collectedBy || 'CRS')}</span></td>
                                    <td class="cell-money">${esc(formatINR(p.grossAmount))}</td>
                                    <td class="cell-money">${esc(formatINR(p.commissionAmount))} <span class="cell-sub">(${p.commissionPercent ?? 0}%)</span></td>
                                    <td class="cell-money">${esc(formatINR(p.taxAmount))}</td>
                                    <td class="cell-money">${p.collectedBy === 'HOTEL' ? `<span style="color:var(--danger);">Due ${esc(formatINR(p.hotelCommissionDue))}</span>` : esc(formatINR(p.netHotelPayable))}</td>
                                    <td><span class="badge ${badgeClassForStatus(p.status)}">${esc(p.status)}</span></td>
                                    <td class="cell-sub">${esc(formatDateTime(p.createdAt))}</td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table>
                </div>
            ` : emptyStateHtml('indian-rupee', 'No payment records', 'Verified bookings from user-html and user-apk automatically populate this CRS ledger.')) : ''}

            ${activeSubTab === 'calculator' ? `
                <div class="panel-body">
                    <div class="form-grid" style="max-width:720px;">
                        <div class="field"><label for="sim-gross">CRS Online Gross Booking (₹)</label><input id="sim-gross" class="input" type="number" value="10000"></div>
                        <div class="field"><label for="sim-comm">Commission Rate (%)</label><input id="sim-comm" class="input" type="number" value="15"></div>
                        <div class="field"><label for="sim-gst">GST on Commission (%)</label><input id="sim-gst" class="input" type="number" value="18"></div>
                        <div class="field"><label for="sim-tcs">TCS (%)</label><input id="sim-tcs" class="input" type="number" value="0"></div>
                        <div class="field"><label for="sim-sub">Monthly Subscription Offset (₹)</label><input id="sim-sub" class="input" type="number" value="999"></div>
                        <div class="field"><label for="sim-pah">Pay-at-Hotel Commission Due (₹)</label><input id="sim-pah" class="input" type="number" value="0"></div>
                    </div>
                    <div id="sim-output" class="kpi-grid" style="margin-top:20px; margin-bottom:0;"></div>
                </div>
            ` : ''}
        </div>
    `;
}

export function bindFinanceViewEvents(rerender) {
    document.querySelectorAll('[data-fin-tab]').forEach(btn => {
        btn.addEventListener('click', () => {
            activeSubTab = btn.getAttribute('data-fin-tab');
            rerender();
        });
    });

    const updateSim = () => {
        const out = document.getElementById('sim-output');
        if (!out) return;
        const gross = Number(document.getElementById('sim-gross')?.value || 0);
        const commPct = Number(document.getElementById('sim-comm')?.value || 0);
        const gstPct = Number(document.getElementById('sim-gst')?.value || 0);
        const tcsPct = Number(document.getElementById('sim-tcs')?.value || 0);
        const sub = Number(document.getElementById('sim-sub')?.value || 0);
        const pah = Number(document.getElementById('sim-pah')?.value || 0);

        const comm = gross * (commPct / 100);
        const tax = comm * (gstPct / 100) + gross * (tcsPct / 100);
        const netRaw = gross - comm - tax - sub - pah;
        const stayDeskRevenue = comm + sub + pah;

        out.innerHTML = `
            <div class="kpi-card accent-teal"><div class="kpi-label">StayDesk Revenue</div><div class="kpi-value" style="margin-top:6px;">${esc(formatINR(stayDeskRevenue))}</div><div class="kpi-foot">Commission + Subscription + PAH</div></div>
            <div class="kpi-card"><div class="kpi-label">Taxes Deducted</div><div class="kpi-value" style="margin-top:6px;">${esc(formatINR(tax))}</div><div class="kpi-foot">GST on comm. + TCS</div></div>
            <div class="kpi-card accent-green"><div class="kpi-label">Net Payout to Hotel</div><div class="kpi-value" style="margin-top:6px;">${esc(formatINR(Math.max(0, netRaw)))}</div><div class="kpi-foot">${netRaw < 0 ? `Hotel owes ${formatINR(Math.abs(netRaw))}` : 'Ready for release'}</div></div>
        `;
    };
    ['sim-gross', 'sim-comm', 'sim-gst', 'sim-tcs', 'sim-sub', 'sim-pah'].forEach(id => {
        document.getElementById(id)?.addEventListener('input', updateSim);
    });
    updateSim();
}
