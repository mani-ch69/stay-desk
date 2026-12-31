import {
    initGuestFirebase,
    ensureGuestSession,
    callGuestFn,
    watchGuestConfig,
    watchActiveCampaigns,
    submitGuestCallbackTicket
} from './userFirebase.js';

const state = {
    platformConfig: {
        maintenanceMode: false,
        marketplaceEnabled: true,
        bannerText: '',
        paymentModes: { onlineRazorpay: true, payAtHotel: true }
    },
    campaigns: [],
    hotels: [],
    rooms: [],
    appliedCoupon: null,
    selectedHotelId: '',
    selectedRoomId: '',
    checkIn: '',
    checkOut: '',
    adults: 2,
    children: 0,
    roomQty: 1,
    paymentChoice: 'ONLINE_RAZORPAY',
    isPreviewFallback: false
};

const esc = v => String(v ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const inr = v => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(Number(v || 0));

function initDates() {
    const today = new Date();
    const tmr = new Date(today.getTime() + 86400000);
    const fmt = d => d.toISOString().slice(0, 10);
    state.checkIn = fmt(today);
    state.checkOut = fmt(tmr);
    const ci = document.getElementById('srch-checkin');
    const co = document.getElementById('srch-checkout');
    if (ci) ci.value = state.checkIn;
    if (co) co.value = state.checkOut;
}

function getNights() {
    const a = new Date(state.checkIn).getTime();
    const b = new Date(state.checkOut).getTime();
    if (!Number.isFinite(a) || !Number.isFinite(b) || b <= a) return 1;
    return Math.max(1, Math.round((b - a) / 86400000));
}

function applyRemoteConfig(cfg) {
    state.platformConfig = {
        maintenanceMode: cfg.maintenanceMode === true,
        marketplaceEnabled: cfg.marketplaceEnabled !== false,
        bannerText: cfg.bannerText || '',
        paymentModes: {
            onlineRazorpay: cfg.paymentModes?.onlineRazorpay !== false,
            payAtHotel: cfg.paymentModes?.payAtHotel !== false
        }
    };
    const banner = document.getElementById('crs-banner');
    if (banner) {
        if (state.platformConfig.bannerText) {
            banner.textContent = state.platformConfig.bannerText;
            banner.classList.remove('hidden');
        } else {
            banner.classList.add('hidden');
        }
    }
    const maint = document.getElementById('maint-overlay');
    if (maint) maint.classList.toggle('hidden', !state.platformConfig.maintenanceMode);
    if (!state.platformConfig.marketplaceEnabled) {
        const grid = document.getElementById('hotels-grid');
        if (grid) grid.innerHTML = `<div style="grid-column:1/-1; text-align:center; padding:48px; color:#64748B;"><strong>Marketplace listings are temporarily paused by StayDesk HQ.</strong></div>`;
    }
}

function renderCoupons() {
    const el = document.getElementById('coupons-row');
    if (!el) return;
    const coupons = state.campaigns.filter(c => c.active && (!c.type || c.type === 'COUPON'));
    if (!coupons.length) {
        el.classList.add('hidden');
        return;
    }
    el.classList.remove('hidden');
    el.innerHTML = coupons.map(c => `
        <button type="button" class="coupon-chip" data-copy-coupon="${esc(c.code)}">
            <span class="coupon-code">${esc(c.code)}</span>
            <div style="text-align:left;">
                <div style="font-size:12.5px; font-weight:700; color:#0F172A;">${esc(c.title || `${c.discountPercent}% OFF`)}</div>
                <div style="font-size:11px; color:#64748B;">Tap to apply on checkout</div>
            </div>
        </button>
    `).join('');
    el.querySelectorAll('[data-copy-coupon]').forEach(btn => {
        btn.onclick = () => {
            const code = btn.getAttribute('data-copy-coupon');
            state.appliedCoupon = coupons.find(c => c.code === code) || null;
            navigator.clipboard?.writeText(code).catch(() => {});
            btn.style.borderColor = '#16A34A';
            document.getElementById('status-note').textContent = `Coupon ${code} selected — applied automatically during checkout!`;
        };
    });
}

function computeStartingPrice(hotelId) {
    const hotelRooms = state.rooms.filter(r => r.hotelId === hotelId && r.isAvailable !== false);
    const prices = hotelRooms.map(r => Number(r.basePrice ?? r.price)).filter(n => Number.isFinite(n) && n > 0);
    return prices.length ? Math.min(...prices) : 0;
}

function renderHotels() {
    const grid = document.getElementById('hotels-grid');
    if (!grid || !state.platformConfig.marketplaceEnabled) return;

    const q = (document.getElementById('srch-query')?.value || '').trim().toLowerCase();
    const list = state.hotels.filter(h => {
        if (h.isPropertyOpen === false) return false;
        if (!q) return true;
        return `${h.hotelName} ${h.hotelCity} ${h.hotelAddress}`.toLowerCase().includes(q);
    });

    const countEl = document.getElementById('results-count');
    if (countEl) countEl.textContent = `${list.length} verified ${list.length === 1 ? 'property' : 'properties'}`;

    if (!list.length) {
        grid.innerHTML = `<div style="grid-column:1/-1; background:#fff; border:1px solid #E2E8F0; border-radius:16px; padding:48px; text-align:center; color:#64748B;">
            <h3 style="color:#0F172A; margin-bottom:6px;">No matching properties found</h3>
            <p>Try clearing your city search or request help from our 24/7 Call Center.</p>
        </div>`;
        return;
    }

    grid.innerHTML = list.map(h => {
        const startPrice = computeStartingPrice(h.hotelId);
        const photoUrl = h.propertyPhotos?.[0]?.url || '';
        const roomCount = state.rooms.filter(r => r.hotelId === h.hotelId && r.isAvailable !== false).length;
        const amenities = Object.entries(h.roomAmenities || {}).filter(([, v]) => v === true).slice(0, 3).map(([k]) => k.replace(/([A-Z])/g, ' $1'));

        return `
            <article class="hotel-card">
                <div class="hotel-photo">
                    ${photoUrl ? `<img src="${esc(photoUrl)}" alt="${esc(h.hotelName)}" loading="lazy">` : `<div style="height:100%; display:grid; place-items:center; color:#1E3A8A; font-weight:800; font-size:20px;">StayDesk</div>`}
                    <span class="hotel-tag">${esc(h.hotelCity || 'Verified Stay')}</span>
                </div>
                <div class="hotel-body">
                    <div class="hotel-name">${esc(h.hotelName)}</div>
                    <div class="hotel-loc">${esc(h.hotelAddress || h.hotelCity || 'StayDesk Verified Property')}</div>
                    <div class="amenity-row">
                        <span class="amenity-pill">${roomCount} room type${roomCount === 1 ? '' : 's'}</span>
                        ${amenities.map(a => `<span class="amenity-pill">${esc(a)}</span>`).join('')}
                    </div>
                    <div class="hotel-foot">
                        <div>
                            <div class="price-big tabular">${startPrice > 0 ? esc(inr(startPrice)) : 'Check Rates'}</div>
                            <div class="price-unit">per night · taxes extra</div>
                        </div>
                        <button type="button" class="btn btn-primary btn-sm" data-book-hotel="${esc(h.hotelId)}">Select Room</button>
                    </div>
                </div>
            </article>
        `;
    }).join('');

    grid.querySelectorAll('[data-book-hotel]').forEach(btn => {
        btn.onclick = () => openBookingModal(btn.getAttribute('data-book-hotel'));
    });
}

function openBookingModal(hotelId) {
    state.selectedHotelId = hotelId;
    const hotel = state.hotels.find(h => h.hotelId === hotelId);
    const rooms = state.rooms.filter(r => r.hotelId === hotelId && r.isAvailable !== false);
    if (!hotel || !rooms.length) return;
    state.selectedRoomId = rooms[0].roomCategoryId || rooms[0].roomNumber;

    const modal = document.getElementById('booking-modal');
    modal.classList.remove('hidden');

    const renderBody = () => {
        const room = rooms.find(r => (r.roomCategoryId || r.roomNumber) === state.selectedRoomId) || rooms[0];
        const nights = getNights();
        const base = Number(room.basePrice ?? room.price ?? 0) * nights * state.roomQty;
        const discount = state.appliedCoupon ? Math.min(Math.round(base * (Number(state.appliedCoupon.discountPercent || 0) / 100)), Number(state.appliedCoupon.maxDiscountInr || 5000)) : 0;
        const taxRate = (base / (nights * state.roomQty)) >= 7500 ? 0.18 : 0.12;
        const tax = hotel.taxSettings?.priceIncludesTax ? 0 : Math.round((base - discount) * taxRate);
        const total = Math.max(0, base - discount + tax);

        const allowOnline = state.platformConfig.paymentModes.onlineRazorpay !== false;
        const allowPah = state.platformConfig.paymentModes.payAtHotel !== false;
        if (!allowOnline && allowPah) state.paymentChoice = 'PAY_AT_HOTEL';

        modal.innerHTML = `
            <div class="modal-card" role="dialog" aria-modal="true">
                <div class="modal-head">
                    <div>
                        <h3 style="font-size:17px; font-weight:800;">${esc(hotel.hotelName)}</h3>
                        <div style="font-size:12px; color:#64748B;">${esc(state.checkIn)} → ${esc(state.checkOut)} · ${nights} night${nights > 1 ? 's' : ''} · ${state.adults} guest${state.adults > 1 ? 's' : ''}</div>
                    </div>
                    <button type="button" id="bm-close" class="btn btn-outline btn-sm">Close</button>
                </div>
                <div class="modal-body">
                    <div style="font-size:12px; font-weight:800; color:#475569; text-transform:uppercase;">1. Choose Room</div>
                    ${rooms.map(r => {
                        const rid = r.roomCategoryId || r.roomNumber;
                        const active = rid === state.selectedRoomId;
                        return `
                            <div class="room-option ${active ? 'selected' : ''}" data-pick-room="${esc(rid)}">
                                <div>
                                    <div style="font-weight:800; font-size:14px;">${esc(r.roomType || 'Standard Room')}</div>
                                    <div style="font-size:12px; color:#64748B;">Max ${r.capacity || 2} guests</div>
                                </div>
                                <div class="price-big tabular" style="font-size:16px;">${esc(inr(r.basePrice ?? r.price ?? 0))}<span class="price-unit">/nt</span></div>
                            </div>`;
                    }).join('')}

                    <div style="font-size:12px; font-weight:800; color:#475569; text-transform:uppercase;">2. Guest Details</div>
                    <div style="display:grid; grid-template-columns:1fr 1fr; gap:10px;">
                        <div class="field"><label>Full Name</label><input id="bm-name" class="input" placeholder="e.g. Aarav Sharma" required></div>
                        <div class="field"><label>Mobile Number</label><input id="bm-phone" class="input" placeholder="10-digit mobile" required></div>
                    </div>

                    <div style="font-size:12px; font-weight:800; color:#475569; text-transform:uppercase;">3. Payment Method (StayDesk Secure Checkout)</div>
                    <div style="display:flex; gap:10px; flex-wrap:wrap;">
                        ${allowOnline ? `<label class="room-option ${state.paymentChoice === 'ONLINE_RAZORPAY' ? 'selected' : ''}" style="flex:1;"><input type="radio" name="bm-pay" value="ONLINE_RAZORPAY" ${state.paymentChoice === 'ONLINE_RAZORPAY' ? 'checked' : ''}><div><strong>Pay Online (Razorpay)</strong><div style="font-size:11px; color:#64748B;">Verified via StayDesk CRS</div></div></label>` : ''}
                        ${allowPah ? `<label class="room-option ${state.paymentChoice === 'PAY_AT_HOTEL' ? 'selected' : ''}" style="flex:1;"><input type="radio" name="bm-pay" value="PAY_AT_HOTEL" ${state.paymentChoice === 'PAY_AT_HOTEL' ? 'checked' : ''}><div><strong>Pay at Hotel</strong><div style="font-size:11px; color:#64748B;">Confirm now, pay at desk</div></div></label>` : ''}
                    </div>

                    <div class="summary-box tabular">
                        <div class="summary-row"><span>Room rent (${nights} night${nights > 1 ? 's' : ''})</span><span>${esc(inr(base))}</span></div>
                        ${discount > 0 ? `<div class="summary-row" style="color:#16A34A;"><span>Coupon (${esc(state.appliedCoupon.code)})</span><span>-${esc(inr(discount))}</span></div>` : ''}
                        <div class="summary-row"><span>Estimated GST</span><span>${esc(inr(tax))}</span></div>
                        <div class="summary-row summary-total"><span>Total Payable</span><span>${esc(inr(total))}</span></div>
                    </div>
                    <div id="bm-error" style="font-size:12.5px; color:#DC2626; font-weight:600;"></div>
                </div>
                <div class="modal-foot">
                    <button type="button" id="bm-confirm" class="btn btn-primary">${state.paymentChoice === 'ONLINE_RAZORPAY' ? `Pay ${esc(inr(total))} &amp; Confirm` : 'Confirm Booking'}</button>
                </div>
            </div>
        `;

        modal.querySelector('#bm-close').onclick = () => modal.classList.add('hidden');
        modal.querySelectorAll('[data-pick-room]').forEach(el => {
            el.onclick = () => { state.selectedRoomId = el.getAttribute('data-pick-room'); renderBody(); };
        });
        modal.querySelectorAll('input[name="bm-pay"]').forEach(r => {
            r.onchange = () => { state.paymentChoice = r.value; renderBody(); };
        });
        modal.querySelector('#bm-confirm').onclick = () => confirmBooking(hotel, room, total);
    };

    renderBody();
}

async function confirmBooking(hotel, room, total) {
    const errEl = document.getElementById('bm-error');
    const name = (document.getElementById('bm-name')?.value || '').trim();
    const phone = (document.getElementById('bm-phone')?.value || '').trim();
    if (!name || phone.length < 10) {
        if (errEl) errEl.textContent = 'Please enter valid guest name and 10-digit mobile number.';
        return;
    }

    const btn = document.getElementById('bm-confirm');
    btn.disabled = true;
    btn.textContent = 'Processing…';

    try {
        if (state.isPreviewFallback) {
            const fakeNo = Math.floor(1000000000 + Math.random() * 9000000000).toString();
            showVoucher({ hotelName: hotel.hotelName, roomType: room.roomType, bookingNumber: fakeNo, totalAmount: total, note: 'Preview mode — connect Firebase Cloud Functions for live bookings.' });
            return;
        }

        const payload = {
            hotelId: hotel.hotelId,
            roomCategoryId: room.roomCategoryId || room.roomNumber,
            checkIn: state.checkIn,
            checkOut: state.checkOut,
            adults: state.adults,
            children: state.children,
            roomQuantity: state.roomQty,
            guestName: name,
            guestPhone: phone,
            expectedPrice: Number(room.basePrice ?? room.price ?? 0)
        };

        if (state.paymentChoice === 'ONLINE_RAZORPAY' && typeof window.Razorpay === 'function') {
            const order = await callGuestFn('createRazorpayOrder', { ...payload, chargePercent: 100 });
            const rzp = new window.Razorpay({
                key: order.keyId,
                amount: order.amountPaise,
                currency: order.currency || 'INR',
                name: 'StayDesk Hotels',
                description: `${hotel.hotelName} — ${room.roomType}`,
                order_id: order.orderId,
                prefill: { name, contact: phone },
                theme: { color: '#1E3A8A' },
                handler: async resp => {
                    const booked = await callGuestFn('createGuestBooking', {
                        ...payload,
                        paymentMode: 'Online (Razorpay CRS)',
                        advancePaid: total,
                        paymentReference: resp.razorpay_payment_id,
                        razorpayOrderId: resp.razorpay_order_id,
                        razorpaySignature: resp.razorpay_signature
                    });
                    showVoucher({ hotelName: hotel.hotelName, roomType: room.roomType, bookingNumber: booked.bookingNumber, totalAmount: booked.totalAmount, note: 'Payment received securely by StayDesk CRS.' });
                }
            });
            rzp.open();
            btn.disabled = false;
            btn.textContent = `Pay ${inr(total)} & Confirm`;
            return;
        }

        const booked = await callGuestFn('createGuestBooking', {
            ...payload,
            paymentMode: 'Pay at Hotel',
            advancePaid: 0
        });
        showVoucher({ hotelName: hotel.hotelName, roomType: room.roomType, bookingNumber: booked.bookingNumber, totalAmount: booked.totalAmount, note: 'Booking confirmed! Please pay at hotel check-in desk.' });
    } catch (err) {
        if (errEl) errEl.textContent = err?.message || 'Booking failed. Please try again.';
        btn.disabled = false;
        btn.textContent = 'Confirm Booking';
    }
}

function showVoucher({ hotelName, roomType, bookingNumber, totalAmount, note }) {
    const modal = document.getElementById('booking-modal');
    modal.innerHTML = `
        <div class="modal-card" style="max-width:460px; text-align:center;">
            <div class="modal-body" style="padding:32px 26px;">
                <div style="width:58px; height:58px; border-radius:99px; background:#F0FDF4; color:#16A34A; display:grid; place-items:center; margin:0 auto 14px; font-size:26px; font-weight:800;">✓</div>
                <h2 style="font-size:21px; font-weight:800;">Booking Confirmed!</h2>
                <p style="font-size:13px; color:#64748B; margin-top:4px;">${esc(hotelName)} · ${esc(roomType)}</p>
                <div style="margin:18px 0; padding:14px; border-radius:12px; background:#EFF6FF; border:1px solid #BFDBFE;">
                    <div style="font-size:11px; font-weight:800; color:#475569; text-transform:uppercase;">Booking ID</div>
                    <div style="font-size:22px; font-weight:800; color:#1E3A8A; letter-spacing:0.04em;" class="tabular">#${esc(bookingNumber)}</div>
                    <div style="font-size:13px; font-weight:700; color:#0F172A; margin-top:4px;">Total: ${esc(inr(totalAmount))}</div>
                </div>
                <p style="font-size:12.5px; color:#475569;">${esc(note)}</p>
                <button type="button" id="voucher-done" class="btn btn-primary" style="width:100%; margin-top:18px;">Done</button>
            </div>
        </div>
    `;
    modal.querySelector('#voucher-done').onclick = () => modal.classList.add('hidden');
}

function openCallbackModal() {
    const modal = document.getElementById('booking-modal');
    modal.classList.remove('hidden');
    modal.innerHTML = `
        <div class="modal-card" style="max-width:460px;">
            <div class="modal-head">
                <div>
                    <h3 style="font-size:17px; font-weight:800;">Request Call Center Callback</h3>
                    <div style="font-size:12px; color:#64748B;">Our StayDesk CRS desk responds quickly</div>
                </div>
                <button type="button" id="cb-close" class="btn btn-outline btn-sm">Close</button>
            </div>
            <form id="cb-form" class="modal-body">
                <div class="field"><label>Your Name</label><input id="cb-name" class="input" required placeholder="Full name"></div>
                <div class="field"><label>Phone Number</label><input id="cb-phone" class="input" required placeholder="10-digit mobile"></div>
                <div class="field"><label>How can we help?</label><textarea id="cb-msg" class="textarea" placeholder="City, dates, group booking, or support query…"></textarea></div>
                <div id="cb-status" style="font-size:12.5px; font-weight:600; color:#16A34A;"></div>
                <button type="submit" class="btn btn-primary">Request Callback</button>
            </form>
        </div>
    `;
    modal.querySelector('#cb-close').onclick = () => modal.classList.add('hidden');
    modal.querySelector('#cb-form').onsubmit = async e => {
        e.preventDefault();
        const st = modal.querySelector('#cb-status');
        try {
            await submitGuestCallbackTicket({
                guestName: modal.querySelector('#cb-name').value.trim(),
                guestPhone: modal.querySelector('#cb-phone').value.trim(),
                message: modal.querySelector('#cb-msg').value.trim()
            });
            st.style.color = '#16A34A';
            st.textContent = 'Request sent to StayDesk Call Center!';
            setTimeout(() => modal.classList.add('hidden'), 1100);
        } catch (err) {
            st.style.color = '#DC2626';
            st.textContent = err?.message || 'Unable to submit right now.';
        }
    };
}

function loadFallbackPreviewHotels() {
    state.isPreviewFallback = true;
    state.hotels = [
        { hotelId: 'gh_69587157', hotelName: 'Ganga Homes Heritage', hotelCity: 'Varanasi', hotelAddress: 'Dashashwamedh Ghat Road, Varanasi', isPropertyOpen: true, roomAmenities: { wifi: true, airConditioning: true, television: true }, taxSettings: { priceIncludesTax: false }, propertyPhotos: [] },
        { hotelId: 'kashi_river_view', hotelName: 'Kashi River View Inn', hotelCity: 'Varanasi', hotelAddress: 'Assi Ghat Lane, Varanasi', isPropertyOpen: true, roomAmenities: { wifi: true, airConditioning: true, hotWater: true }, taxSettings: { priceIncludesTax: false }, propertyPhotos: [] }
    ];
    state.rooms = [
        { hotelId: 'gh_69587157', roomCategoryId: 'deluxe', roomType: 'Deluxe AC Room', basePrice: 2800, capacity: 2, isAvailable: true },
        { hotelId: 'gh_69587157', roomCategoryId: 'family', roomType: 'Family Suite', basePrice: 4500, capacity: 4, isAvailable: true },
        { hotelId: 'kashi_river_view', roomCategoryId: 'river_std', roomType: 'River Facing Standard', basePrice: 2400, capacity: 2, isAvailable: true }
    ];
    const note = document.getElementById('status-note');
    if (note) note.textContent = 'Preview catalogue shown (deploy Firebase Functions for live inventory).';
    renderHotels();
}

async function boot() {
    initDates();
    initGuestFirebase();

    document.getElementById('btn-search')?.addEventListener('click', () => {
        state.checkIn = document.getElementById('srch-checkin').value || state.checkIn;
        state.checkOut = document.getElementById('srch-checkout').value || state.checkOut;
        state.adults = Number(document.getElementById('srch-guests').value || 2);
        renderHotels();
    });
    document.getElementById('srch-query')?.addEventListener('input', renderHotels);
    document.getElementById('btn-callback')?.addEventListener('click', openCallbackModal);

    try {
        await ensureGuestSession();
        watchGuestConfig(applyRemoteConfig);
        watchActiveCampaigns(list => { state.campaigns = list; renderCoupons(); });
        const data = await callGuestFn('getGuestSiteData', { hotelId: 'ALL' });
        if (data?.hotels?.length) {
            state.isPreviewFallback = false;
            state.hotels = data.hotels;
            state.rooms = data.rooms || [];
            renderHotels();
        } else {
            loadFallbackPreviewHotels();
        }
    } catch (err) {
        console.warn('Live marketplace load fallback:', err.message);
        loadFallbackPreviewHotels();
    }
}

boot();
