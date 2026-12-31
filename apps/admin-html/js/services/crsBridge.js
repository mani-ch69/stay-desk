// StayDesk CRS Control Bridge for apps/admin-html (NOT public/).
// Connects Hotel Admin Web Portal to StayDesk HQ Remote Config, Property Control,
// Central Settlements/Payouts statements, and in-app CRS Support Tickets.

let activeUnsubs = [];
let bridgeState = {
    hotelId: '',
    user: null,
    platformConfig: {},
    hotelControl: {},
    settlements: [],
    tickets: []
};

function esc(val) {
    return String(val ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

function inr(val) {
    const n = Number(val || 0);
    if (!Number.isFinite(n)) return '₹0';
    return new Intl.NumberFormat('en-IN', {
        style: 'currency',
        currency: 'INR',
        maximumFractionDigits: n % 1 === 0 ? 0 : 2
    }).format(n);
}

function injectBridgeStyles() {
    if (document.getElementById('crs-bridge-styles')) return;
    const style = document.createElement('style');
    style.id = 'crs-bridge-styles';
    style.textContent = `
        #crs-top-banner {
            position: fixed;
            top: 0;
            left: 0;
            right: 0;
            z-index: 9500;
            padding: 8px 18px;
            font-family: 'Plus Jakarta Sans', sans-serif;
            font-size: 12.5px;
            font-weight: 700;
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
            background: linear-gradient(90deg, #1E3A8A, #0D9488);
            color: #fff;
            box-shadow: 0 2px 10px rgba(15, 23, 42, 0.18);
        }
        #crs-top-banner.is-warn { background: linear-gradient(90deg, #B45309, #D97706); }
        #crs-top-banner.is-danger { background: linear-gradient(90deg, #991B1B, #DC2626); }
        #crs-maint-overlay {
            position: fixed;
            inset: 0;
            z-index: 12000;
            background: rgba(15, 23, 42, 0.88);
            backdrop-filter: blur(10px);
            display: flex;
            align-items: center;
            justify-content: center;
            padding: 20px;
        }
        .crs-maint-card {
            max-width: 460px;
            width: 100%;
            background: #FFFFFF;
            color: #0F172A;
            border-radius: 20px;
            padding: 32px;
            text-align: center;
            box-shadow: 0 24px 60px rgba(0, 0, 0, 0.45);
            font-family: 'Plus Jakarta Sans', sans-serif;
        }
        #crs-support-fab {
            position: fixed;
            right: 20px;
            bottom: 20px;
            z-index: 8000;
            height: 44px;
            padding: 0 16px;
            border-radius: 999px;
            border: 1px solid rgba(255, 255, 255, 0.35);
            background: linear-gradient(135deg, #1E3A8A, #2563EB);
            color: #fff;
            font-family: 'Plus Jakarta Sans', sans-serif;
            font-size: 13px;
            font-weight: 700;
            display: inline-flex;
            align-items: center;
            gap: 8px;
            box-shadow: 0 10px 26px rgba(30, 58, 138, 0.32);
            cursor: pointer;
            transition: transform 0.15s ease;
        }
        #crs-support-fab:hover { transform: translateY(-2px); }
        #crs-settlements-card {
            margin: 18px 0;
            background: #FFFFFF;
            border: 1px solid #E2E8F0;
            border-radius: 16px;
            padding: 18px 20px;
            box-shadow: 0 4px 16px -4px rgba(15, 23, 42, 0.06);
        }
        .crs-stl-head {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 12px;
            flex-wrap: wrap;
            margin-bottom: 12px;
        }
        .crs-stl-pill {
            display: inline-flex;
            align-items: center;
            padding: 3px 9px;
            border-radius: 999px;
            font-size: 11px;
            font-weight: 700;
            background: #EFF6FF;
            color: #1E3A8A;
            border: 1px solid #BFDBFE;
        }
        .crs-stl-pill.is-paid { background: #F0FDF4; color: #16A34A; border-color: #BBF7D0; }
        .crs-stl-pill.is-hold { background: #FEF2F2; color: #DC2626; border-color: #FECACA; }
        .crs-stl-pill.is-warn { background: #FFFBEB; color: #D97706; border-color: #FDE68A; }
        .crs-stl-table { width: 100%; border-collapse: collapse; font-size: 12.5px; }
        .crs-stl-table th, .crs-stl-table td {
            padding: 9px 10px;
            border-bottom: 1px solid #E2E8F0;
            text-align: left;
            font-variant-numeric: tabular-nums;
        }
        .crs-stl-table th { font-size: 11px; text-transform: uppercase; color: #64748B; background: #F8FAFC; }
        #crs-ticket-modal {
            position: fixed;
            inset: 0;
            z-index: 10500;
            background: rgba(15, 23, 42, 0.55);
            backdrop-filter: blur(4px);
            display: flex;
            align-items: center;
            justify-content: center;
            padding: 16px;
        }
        .crs-ticket-card {
            width: min(560px, 100%);
            max-height: 88vh;
            overflow-y: auto;
            background: #FFFFFF;
            border-radius: 18px;
            padding: 22px;
            box-shadow: 0 24px 60px rgba(15, 23, 42, 0.3);
            font-family: 'Plus Jakarta Sans', sans-serif;
        }
        @media (max-width: 768px) {
            #crs-support-fab { bottom: 78px; right: 14px; }
        }
    `;
    document.head.appendChild(style);
}

function renderBannerAndMaintenance() {
    const cfg = bridgeState.platformConfig || {};
    const hc = bridgeState.hotelControl || {};

    // Maintenance Overlay
    let maintEl = document.getElementById('crs-maint-overlay');
    if (cfg.maintenanceMode === true) {
        if (!maintEl) {
            maintEl = document.createElement('div');
            maintEl.id = 'crs-maint-overlay';
            document.body.appendChild(maintEl);
        }
        maintEl.innerHTML = `
            <div class="crs-maint-card">
                <div style="width:54px; height:54px; border-radius:16px; background:#FEF2F2; color:#DC2626; display:grid; place-items:center; margin:0 auto 14px; font-weight:800; font-size:22px;">!</div>
                <h2 style="margin:0 0 8px; font-size:20px; font-weight:800;">Portal Under Maintenance</h2>
                <p style="margin:0; font-size:13.5px; color:#475569; line-height:1.5;">
                    ${esc(cfg.bannerText || 'StayDesk HQ is performing scheduled maintenance. Please check back shortly.')}
                </p>
            </div>`;
    } else if (maintEl) {
        maintEl.remove();
    }

    // Top Notice Banner (announcement OR hotel suspended OR payout hold)
    const bannerParts = [];
    let bannerClass = '';
    if (hc.approvalStatus === 'SUSPENDED') {
        bannerParts.push('Property Suspended by StayDesk CRS — contact HQ Support.');
        bannerClass = 'is-danger';
    } else if (hc.approvalStatus === 'PENDING' || hc.approvalStatus === 'LEAD') {
        bannerParts.push(`Onboarding Status: ${hc.approvalStatus} — Marketplace live booking awaits CRS approval.`);
        bannerClass = 'is-warn';
    }
    if (hc.payoutHold === true) {
        bannerParts.push(`Payout Hold Active${hc.payoutHoldReason ? `: ${hc.payoutHoldReason}` : ''}`);
        if (bannerClass !== 'is-danger') bannerClass = 'is-danger';
    }
    if (cfg.bannerText) {
        bannerParts.push(cfg.bannerText);
    }

    let bannerEl = document.getElementById('crs-top-banner');
    if (bannerParts.length) {
        if (!bannerEl) {
            bannerEl = document.createElement('div');
            bannerEl.id = 'crs-top-banner';
            document.body.prepend(bannerEl);
        }
        bannerEl.className = bannerClass;
        bannerEl.textContent = bannerParts.join('  •  ');
    } else if (bannerEl) {
        bannerEl.remove();
    }

    // Apply per-app feature flags non-destructively
    const appFlags = cfg.featureFlags || {};
    const supportBtn = document.getElementById('crs-support-fab');
    if (supportBtn) {
        supportBtn.style.display = appFlags.supportTickets === false ? 'none' : 'inline-flex';
    }
}

function renderSettlementsCard() {
    const finTab = document.getElementById('tab-finance');
    if (!finTab) return;
    let card = document.getElementById('crs-settlements-card');
    if (!card) {
        card = document.createElement('div');
        card.id = 'crs-settlements-card';
        finTab.prepend(card);
    }
    const hc = bridgeState.hotelControl || {};
    const list = bridgeState.settlements || [];
    const pillCls = st => st === 'PAID' ? 'is-paid' : (st === 'ON_HOLD' ? 'is-hold' : 'is-warn');

    card.innerHTML = `
        <div class="crs-stl-head">
            <div>
                <h3 style="margin:0; font-size:15px; font-weight:800; color:#0F172A;">StayDesk CRS Payouts &amp; Settlements</h3>
                <div style="font-size:12px; color:#64748B; margin-top:2px;">
                    Billing: <strong>${esc(hc.billingModel || 'BOTH')}</strong> ·
                    Commission: <strong>${Number(hc.commissionPercent ?? 15)}%</strong> ·
                    Subscription: <strong>${esc(inr(hc.monthlySubscriptionInr || 0))}/mo</strong>
                </div>
            </div>
            <div style="display:flex; gap:6px; flex-wrap:wrap;">
                <span class="crs-stl-pill ${hc.bankVerified ? 'is-paid' : 'is-warn'}">${hc.bankVerified ? 'Bank Verified' : 'Bank KYC Pending'}</span>
                ${hc.payoutHold ? `<span class="crs-stl-pill is-hold">Payout Hold</span>` : ''}
            </div>
        </div>
        ${list.length ? `
            <div style="overflow-x:auto;">
                <table class="crs-stl-table">
                    <thead><tr><th>Period</th><th>Online Gross</th><th>Comm. + Tax</th><th>Sub / PAH Offset</th><th>Net Payout</th><th>Status / UTR</th></tr></thead>
                    <tbody>
                        ${list.map(s => `
                            <tr>
                                <td><strong>${esc(s.period)}</strong></td>
                                <td>${esc(inr(s.onlineGross))}</td>
                                <td>-${esc(inr(Number(s.commissionDeducted || 0) + Number(s.taxDeducted || 0)))}</td>
                                <td>-${esc(inr(Number(s.subscriptionAdjusted || 0) + Number(s.payAtHotelCommissionDue || 0)))}</td>
                                <td><strong>${esc(inr(s.netPayoutAmount))}</strong></td>
                                <td>
                                    <span class="crs-stl-pill ${pillCls(s.status)}">${esc(s.status)}</span>
                                    ${s.utrReference ? `<div style="font-size:11px; color:#475569; margin-top:2px;">UTR: ${esc(s.utrReference)}</div>` : ''}
                                </td>
                            </tr>
                        `).join('')}
                    </tbody>
                </table>
            </div>
        ` : `<p style="margin:0; font-size:12.5px; color:#64748B;">No CRS settlement statements yet. Online guest bookings collected by StayDesk CRS will appear here after each settlement cycle.</p>`}
    `;
}

function ensureSupportFab(db) {
    if (document.getElementById('crs-support-fab')) return;
    const btn = document.createElement('button');
    btn.id = 'crs-support-fab';
    btn.type = 'button';
    btn.innerHTML = `<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3"/></svg><span>HQ Support</span>`;
    btn.onclick = () => openTicketModal(db);
    document.body.appendChild(btn);
}

function openTicketModal(db) {
    document.getElementById('crs-ticket-modal')?.remove();
    const wrap = document.createElement('div');
    wrap.id = 'crs-ticket-modal';
    const tickets = bridgeState.tickets || [];

    wrap.innerHTML = `
        <div class="crs-ticket-card" role="dialog" aria-modal="true" aria-label="StayDesk CRS Support">
            <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:14px;">
                <div>
                    <h3 style="margin:0; font-size:17px; font-weight:800; color:#0F172A;">StayDesk CRS Support</h3>
                    <div style="font-size:12px; color:#64748B;">Directly creates a ticket inside HQ department queue</div>
                </div>
                <button type="button" id="crs-tk-close" style="border:none; background:#F1F5F9; width:32px; height:32px; border-radius:8px; cursor:pointer; font-size:18px;">×</button>
            </div>
            <form id="crs-tk-form" style="display:grid; gap:10px; margin-bottom:18px;">
                <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px;">
                    <select id="crs-tk-dept" class="form-input-text">
                        <option value="CALL_CENTER">Call Center / Bookings</option>
                        <option value="FINANCE">Finance / Payouts</option>
                        <option value="IT_TECH">IT / Technical Bug</option>
                        <option value="PROJECT">Onboarding / Rooms</option>
                        <option value="MARKETING">Marketing / Coupons</option>
                        <option value="SECURITY">Security / Bank KYC</option>
                    </select>
                    <select id="crs-tk-priority" class="form-input-text">
                        <option value="MEDIUM">Normal (24h SLA)</option>
                        <option value="HIGH">High (6h SLA)</option>
                        <option value="URGENT">Urgent (2h SLA)</option>
                    </select>
                </div>
                <input id="crs-tk-title" class="form-input-text" placeholder="Short subject (e.g. Settlement UTR delay)" required>
                <textarea id="crs-tk-desc" class="form-input-text" rows="3" placeholder="Describe your issue or booking number..." required></textarea>
                <div style="display:flex; justify-content:flex-end; gap:8px;">
                    <span id="crs-tk-msg" style="font-size:12px; color:#16A34A; align-self:center;"></span>
                    <button type="submit" class="btn btn-primary btn-sm">Submit Ticket to CRS</button>
                </div>
            </form>
            <div style="border-top:1px solid #E2E8F0; padding-top:12px;">
                <div style="font-size:12px; font-weight:800; color:#475569; margin-bottom:8px; text-transform:uppercase;">Your Recent Tickets (${tickets.length})</div>
                ${tickets.slice(0, 6).map(t => `
                    <div style="padding:9px 10px; border:1px solid #E2E8F0; border-radius:10px; margin-bottom:7px; display:flex; justify-content:space-between; gap:10px;">
                        <div>
                            <div style="font-size:13px; font-weight:700; color:#0F172A;">${esc(t.title)}</div>
                            <div style="font-size:11.5px; color:#64748B;">${esc(t.department)} · ${esc(t.priority)}</div>
                        </div>
                        <span class="crs-stl-pill ${t.status === 'DONE' ? 'is-paid' : 'is-warn'}">${esc(t.status || 'OPEN')}</span>
                    </div>
                `).join('') || `<p style="font-size:12.5px; color:#64748B; margin:0;">No support tickets raised yet.</p>`}
            </div>
        </div>
    `;
    document.body.appendChild(wrap);
    wrap.querySelector('#crs-tk-close').onclick = () => wrap.remove();
    wrap.onclick = e => { if (e.target === wrap) wrap.remove(); };
    wrap.querySelector('#crs-tk-form').onsubmit = async e => {
        e.preventDefault();
        const msg = wrap.querySelector('#crs-tk-msg');
        try {
            const ref = db.ref('crs/tickets').push();
            await ref.set({
                id: ref.key,
                source: 'ADMIN_HTML',
                hotelId: bridgeState.hotelId,
                department: wrap.querySelector('#crs-tk-dept').value,
                priority: wrap.querySelector('#crs-tk-priority').value,
                title: wrap.querySelector('#crs-tk-title').value.trim().slice(0, 160),
                description: wrap.querySelector('#crs-tk-desc').value.trim().slice(0, 2000),
                status: 'OPEN',
                createdByUid: bridgeState.user?.uid || '',
                createdAt: Date.now(),
                updatedAt: Date.now()
            });
            msg.style.color = '#16A34A';
            msg.textContent = 'Sent to StayDesk CRS!';
            wrap.querySelector('#crs-tk-form').reset();
            setTimeout(() => wrap.remove(), 900);
        } catch (err) {
            msg.style.color = '#DC2626';
            msg.textContent = err?.message || 'Failed to submit ticket.';
        }
    };
}

export function stopCrsBridge() {
    for (const fn of activeUnsubs) {
        try { fn(); } catch { /* ignore */ }
    }
    activeUnsubs = [];
    document.getElementById('crs-top-banner')?.remove();
    document.getElementById('crs-maint-overlay')?.remove();
    document.getElementById('crs-support-fab')?.remove();
}

export function initCrsBridge({ db, user, hotelId }) {
    stopCrsBridge();
    if (!db || !hotelId) return;
    bridgeState = {
        hotelId,
        user,
        platformConfig: {},
        hotelControl: {},
        settlements: [],
        tickets: []
    };
    injectBridgeStyles();
    ensureSupportFab(db);

    const watch = (ref, cb) => {
        const handler = snap => cb(snap.val());
        ref.on('value', handler, err => console.warn('CRS bridge read skipped:', err.message));
        activeUnsubs.push(() => ref.off('value', handler));
    };

    watch(db.ref('crs/platform_config/admin_html'), val => {
        bridgeState.platformConfig = val || {};
        renderBannerAndMaintenance();
    });
    watch(db.ref(`crs/properties/${hotelId}`), val => {
        bridgeState.hotelControl = val || {};
        renderBannerAndMaintenance();
        renderSettlementsCard();
    });
    watch(db.ref('crs/settlements').orderByChild('hotelId').equalTo(hotelId), val => {
        bridgeState.settlements = Object.values(val || {}).sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
        renderSettlementsCard();
    });
    watch(db.ref('crs/tickets').orderByChild('hotelId').equalTo(hotelId), val => {
        bridgeState.tickets = Object.values(val || {}).sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));
    });
}
