import { db, getHotelId } from '../services/firebaseService.js?v=rates-suite-39';
import { ROOM_AMENITIES, normalizeRoomAmenities } from '../utils/roomAmenities.js?v=room-amenities';
import { getEffectiveBookingStatus, hasActiveCancelFlag, istDateKey, getBookingDateRange, getNightCount, isNightOccupied } from '../utils/availabilityUtils.js?v=restore-fix-121';

function getNormalizedEffStatus(booking) {
    return String(getEffectiveBookingStatus(booking) || '').trim().toUpperCase().replace(/\s+/g, '_');
}

function getBookingActionFlags(booking) {
    const rawStatus = String(booking?.status || 'BOOKED').trim().toUpperCase();
    const effNorm = getNormalizedEffStatus(booking);
    const isClosed = Boolean(
        hasActiveCancelFlag(booking) ||
        ['CANCELLED', 'CANCELED', 'CANCEL', 'NO_SHOW', 'NOSHOW', 'DELETED', 'REMOVED', 'COMPLETED', 'CHECKED_OUT'].includes(rawStatus) ||
        ['CANCELLED', 'NO-SHOW', 'NO_SHOW', 'COMPLETED'].includes(effNorm)
    );
    const canCheckOut = !isClosed && (rawStatus === 'CHECKED_IN' || effNorm === 'STAYOVER' || effNorm === 'CHECK-OUT' || effNorm === 'CHECK_OUT' || effNorm === 'CHECK_OUT_DUE');
    const canCheckIn = !isClosed && !canCheckOut && (rawStatus === 'BOOKED' || rawStatus === 'CONFIRMED' || effNorm === 'OK' || effNorm === 'CONFIRMED' || effNorm === 'CHECK-IN' || effNorm === 'CHECK_IN' || effNorm === 'CHECK_IN_DUE');
    return { rawStatus, effNorm, isClosed, canCheckIn, canCheckOut };
}

const EDIT_PENCIL_SVG = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 20h9"></path><path d="M16.5 3.5a2.12 2.12 0 1 1 3 3L7 19l-4 1 1-4Z"></path></svg>`;
const COPY_ICON_SVG = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="9" y="9" width="13" height="13" rx="2" ry="2"></rect><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"></path></svg>`;
const PRINT_ICON_SVG = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="6 9 6 2 18 2 18 9"></polyline><path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"></path><rect x="6" y="14" width="12" height="8"></rect></svg>`;

const escapeRoomField = value => String(value ?? '').replace(/[&<>"']/g, char => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
})[char]);

export const UI = {
    badge: (bookingOrText) => {
        let text = typeof bookingOrText === 'string' ? bookingOrText : '';

        if (bookingOrText && typeof bookingOrText === 'object') {
            text = getEffectiveBookingStatus(bookingOrText);
        }

        const normalized = String(text ?? '').trim().toUpperCase().replace(/\s+/g, '_');
        let colorClass = 'status-blue';
        let displayText = 'OK';

        if (normalized === 'OK' || normalized === 'CONFIRMED' || normalized === 'BOOKED') {
            colorClass = 'status-blue';
            displayText = 'OK';
        } else if (normalized === 'CHECK-IN' || normalized === 'CHECK_IN' || normalized === 'CHECK_IN_DUE' || normalized === 'CHECKED_IN') {
            colorClass = 'status-green';
            displayText = 'Check-In';
        } else if (normalized === 'STAYOVER') {
            colorClass = 'status-indigo';
            displayText = 'Stayover';
        } else if (normalized === 'CHECK-OUT' || normalized === 'CHECK_OUT' || normalized === 'CHECK_OUT_DUE' || normalized === 'COMPLETED' || normalized === 'AUTO_CHECKED_OUT' || normalized === 'CHECKED_OUT') {
            colorClass = 'status-orange';
            displayText = 'Check-Out';
        } else if (normalized === 'CANCELLED' || normalized === 'CANCELED' || normalized === 'CANCEL' || normalized === 'DELETED' || normalized === 'REMOVED') {
            colorClass = 'status-red';
            displayText = 'Cancelled';
        } else if (normalized === 'NO-SHOW' || normalized === 'NO_SHOW' || normalized === 'NOSHOW') {
            colorClass = 'status-red';
            displayText = 'No Show';
        }

        return `<span class="status-badge-v2 ${colorClass}">${escapeRoomField(displayText)}</span>`;
    },
    sourceBadge: (booking) => {
        const raw = String(booking?.externalChannel || booking?.source || booking?.bookingSource || booking?.bookingAgent || '').trim();
        const key = raw.toLowerCase().replace(/[^a-z0-9]/g, '');
        let label = 'Direct';
        let color = '#1976D2';
        if (key.includes('airbnb')) { label = 'Airbnb'; color = '#FF5A5F'; }
        else if (key.includes('booking')) { label = 'Booking.com'; color = '#003580'; }
        else if (key.includes('agoda')) { label = 'Agoda'; color = '#5392F9'; }
        else if (key.includes('google')) { label = 'Google Calendar'; color = '#0F9D58'; }
        else if (key.includes('makemytrip') || key === 'mmt') { label = 'MakeMyTrip'; color = '#E7352B'; }
        else if (key.includes('goibibo')) { label = 'Goibibo'; color = '#EA580C'; }
        else if (booking?.isExternalSync === true) { label = raw || 'External iCal'; color = '#64748B'; }
        else if (!key || key.includes('direct') || key.includes('website') || key.includes('walk')) { label = 'Direct'; color = '#1976D2'; }
        else { label = raw.slice(0, 18); color = '#475569'; }
        return `<span style="display:inline-flex;align-items:center;padding:2px 7px;border-radius:999px;font-size:0.7rem;font-weight:700;letter-spacing:0.01em;color:#fff;background:${color};white-space:nowrap;">${escapeRoomField(label)}</span>`;
    }
};

export function getNoShowEligibility(booking) {
    const status = String(booking?.status || 'BOOKED').toUpperCase();
    const isPendingArrival = status === 'BOOKED' || status === 'CONFIRMED';
    const rawCheckIn = Number(booking?.checkInDate) || Date.parse(booking?.checkInDate || '');
    if (!Number.isFinite(rawCheckIn) || rawCheckIn <= 0) {
        return { allowed: false, reason: 'Check-in date not set.' };
    }
    const d = new Date(rawCheckIn);
    const noonOnCheckIn = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 12, 0, 0, 0).getTime();
    const dateLabel = d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short', year: 'numeric' });
    if (!isPendingArrival) {
        return { allowed: false, reason: `Status is ${getEffectiveBookingStatus(booking)}.` };
    }
    if (Date.now() <= noonOnCheckIn) {
        return { allowed: false, reason: `Available after 12:00 PM on check-in date (${dateLabel}).` };
    }
    return { allowed: true, reason: `Check-in 12:00 PM passed (${dateLabel}) — eligible to mark as no-show.` };
}

export function getDashboardStayBuckets(bookings, nowMs = Date.now()) {
    const todayKey = istDateKey(nowMs);

    const todayBookings = [];
    const okBookings = [];
    const checkInBookings = [];
    const stayoverBookings = [];
    const checkOutBookings = [];
    const cancelledBookings = [];
    const noShowBookings = [];

    (bookings || []).forEach(b => {
        if (!b || typeof b !== 'object') return;
        const { ciKey, coKey } = getBookingDateRange(b);
        const bookedKey = Number(b.timestamp) > 0 ? istDateKey(Number(b.timestamp)) : '';
        const cancelledKey = Number(b.cancelledAt) > 0 ? istDateKey(Number(b.cancelledAt)) : '';
        const noShowKey = Number(b.noShowAt) > 0 ? istDateKey(Number(b.noShowAt)) : '';
        const isToday = (ciKey <= todayKey && todayKey <= coKey) ||
            bookedKey === todayKey ||
            cancelledKey === todayKey ||
            noShowKey === todayKey;
        if (!isToday) return;

        todayBookings.push(b);
        const { key } = getLedgerStatusInfo(b);
        if (key === 'OK') okBookings.push(b);
        else if (key === 'CHECK_IN') checkInBookings.push(b);
        else if (key === 'STAYOVER') stayoverBookings.push(b);
        else if (key === 'CHECK_OUT') checkOutBookings.push(b);
        else if (key === 'CANCELLED') cancelledBookings.push(b);
        else if (key === 'NO_SHOW') noShowBookings.push(b);
        else okBookings.push(b);
    });

    return { todayBookings, okBookings, checkInBookings, stayoverBookings, checkOutBookings, cancelledBookings, noShowBookings, todayKey };
}

export function renderDashboardStats(bookings, rooms) {
    const { okBookings, checkInBookings, stayoverBookings, checkOutBookings, cancelledBookings, noShowBookings, todayKey } = getDashboardStayBuckets(bookings);

    let occupiedRooms = 0;
    let totalRevenue = 0;
    let totalCollected = 0;
    let pendingPayments = 0;
    let activeBookingCount = 0;

    const monthPrefix = todayKey.slice(0, 7);
    const [mYear, mMonth] = monthPrefix.split('-').map(Number);
    const monthShortNames = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const currentMonthLabel = `${monthShortNames[(mMonth || 1) - 1]} ${mYear}`;

    (bookings || []).forEach(b => {
        const status = String(b.status || 'BOOKED').trim().toUpperCase();
        const isCancelled = Boolean(
            hasActiveCancelFlag(b) ||
            ['CANCELLED', 'CANCELED', 'CANCEL', 'NO_SHOW', 'NOSHOW', 'DELETED', 'REMOVED'].includes(status)
        );

        if (!isCancelled) {
            activeBookingCount++;
            if (isNightOccupied(todayKey, b)) {
                occupiedRooms += Math.max(1, Number(b.roomQuantity) || 1);
            }
            const refTs = Number(b.checkInDate) || Number(b.timestamp) || 0;
            const refKey = refTs ? istDateKey(refTs) : '';
            if (refKey.startsWith(monthPrefix)) {
                const amount = Number(b.totalAmount) || 0;
                const paid = Number(b.advancePaid) || 0;
                totalRevenue += amount;
                totalCollected += paid;
                const pending = amount - paid;
                if (pending > 0) pendingPayments += pending;
            }
        }
    });

    let totalUnits = 0;
    (rooms || []).forEach(r => totalUnits += (Number(r.totalUnits) || 1));
    const vacantRooms = Math.max(0, totalUnits - occupiedRooms);

    const setText = (id, text) => {
        const el = document.getElementById(id);
        if (el) el.textContent = text;
    };

    setText('dash-revenue-month-pill', currentMonthLabel);
    setText('apk-metric-ok', String(okBookings.length));
    setText('apk-metric-checkin', String(checkInBookings.length));
    setText('apk-metric-stayover', String(stayoverBookings.length));
    setText('apk-metric-checkout', String(checkOutBookings.length));
    setText('apk-metric-cancelled', String(cancelledBookings.length));
    setText('apk-metric-noshow', String(noShowBookings.length));

    setText('stat-occupied-rooms', occupiedRooms.toString().padStart(2, '0'));
    setText('stat-vacant-rooms', vacantRooms.toString().padStart(2, '0'));
    setText('stat-pending-payments', `₹ ${Math.round(pendingPayments).toLocaleString('en-IN')}`);
    setText('stat-total-bookings', activeBookingCount.toString().padStart(2, '0'));

    setText('dash-revenue-total', `₹ ${Math.round(totalRevenue).toLocaleString('en-IN')}`);
    setText('dash-collected-sub', `Collected: ₹ ${Math.round(totalCollected).toLocaleString('en-IN')}`);
    setText('dash-room-revenue', `₹ ${Math.round(totalRevenue).toLocaleString('en-IN')}`);
    setText('dash-paid-revenue', `₹ ${Math.round(totalCollected).toLocaleString('en-IN')}`);
    setText('dash-pending-revenue', `₹ ${Math.round(pendingPayments).toLocaleString('en-IN')}`);
}

export function renderDashBookings(container, bookings, rooms = [], activeFilter = 'ALL', searchQuery = '') {
    if (!container) return;

    const { todayBookings, okBookings, checkInBookings, stayoverBookings, checkOutBookings, cancelledBookings, noShowBookings } = getDashboardStayBuckets(bookings);
    const bucketMap = {
        OK: okBookings,
        CHECK_IN: checkInBookings,
        STAYOVER: stayoverBookings,
        CHECK_OUT: checkOutBookings,
        CANCELLED: cancelledBookings,
        NO_SHOW: noShowBookings
    };
    let source = bucketMap[activeFilter] ? bucketMap[activeFilter] : todayBookings;

    const query = String(searchQuery || '').trim().toLowerCase();
    if (query) {
        source = source.filter(b =>
            String(b.guestName || '').toLowerCase().includes(query) ||
            String(b.guestPhone || '').toLowerCase().includes(query) ||
            String(b.bookingNumber || '').toLowerCase().includes(query) ||
            String(b.roomNumber || '').toLowerCase().includes(query) ||
            String(b.roomType || '').toLowerCase().includes(query)
        );
    }

    const sorted = [...source].sort((a, b) => {
        const tA = Math.max(Number(a.timestamp) || 0, Number(a.paymentDate) || 0, Number(a.checkInDate) || 0);
        const tB = Math.max(Number(b.timestamp) || 0, Number(b.paymentDate) || 0, Number(b.checkInDate) || 0);
        return tB - tA;
    });

    const isCardFeed = container.id === 'dash-recent-bookings-cards' || container.tagName !== 'TBODY';
    if (!isCardFeed) {
        const recent = sorted.slice(0, 8);
        if (recent.length === 0) {
            container.innerHTML = `<tr><td colspan="6" style="text-align:center; padding: 20px; color: #888;">No recent bookings available</td></tr>`;
            return;
        }
        container.innerHTML = recent.map(b => {
            const bid = escapeRoomField(b.id || '');
            return `
            <tr>
                <td><span class="booking-ref-row"><b>${escapeRoomField(b.bookingNumber || (b.id ? b.id.slice(-8) : '—'))}</b><button type="button" class="booking-edit-icon-btn" title="Edit booking" aria-label="Edit booking" onclick="window.openEditBooking('${bid}')">${EDIT_PENCIL_SVG}</button></span></td>
                <td><b>${escapeRoomField(b.guestName || 'Guest')}</b></td>
                <td>${escapeRoomField(b.roomType || b.roomCategoryId || 'Standard')}</td>
                <td>${b.checkInDate ? new Date(b.checkInDate).toLocaleDateString('en-GB', { day: '2-digit', month: 'short' }) : '—'}</td>
                <td>${b.checkOutDate ? new Date(b.checkOutDate).toLocaleDateString('en-GB', { day: '2-digit', month: 'short' }) : '—'}</td>
                <td>${UI.badge(b.status || 'BOOKED')}</td>
            </tr>
        `;
        }).join('');
        return;
    }

    if (sorted.length === 0) {
        const emptyMessages = {
            OK: 'No OK bookings today',
            CHECK_IN: 'No check-in bookings today',
            STAYOVER: 'No stayover bookings today',
            CHECK_OUT: 'No check-out bookings today',
            CANCELLED: 'No cancelled bookings today',
            NO_SHOW: 'No no-show bookings today'
        };
        const emptyText = emptyMessages[activeFilter] || (query ? 'No bookings match your search today' : 'No bookings for today');
        container.innerHTML = `<div class="apk-empty-glass">${emptyText}</div>`;
        return;
    }

    const formatShortDate = ts => ts
        ? new Date(Number(ts)).toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' })
        : '—';

    container.innerHTML = sorted.slice(0, 20).map(b => renderHomeBookingCard(b, formatShortDate, true)).join('');
}

function renderHomeBookingCard(b, formatShortDate, showAddService = false) {
    const status = String(b.status || 'BOOKED').toUpperCase();
    const isCancelled = status === 'CANCELLED' || status === 'CANCELED';
    const { key: statusKey, label: statusLabel, cssClass: statusClass } = getLedgerStatusInfo(b);
    const roomLabel = escapeRoomField(
        b.roomNumber
            ? `Room ${b.roomNumber}${b.roomType ? ` · ${b.roomType}` : ''}`
            : (b.roomType || b.roomCategoryId || 'Room')
    );
    const total = Number(b.totalAmount) || 0;
    const paid = Number(b.advancePaid) || 0;
    const balance = Math.max(0, total - paid);
    const bkNum = escapeRoomField(b.bookingNumber || (b.id ? b.id.slice(-8) : 'BK1001'));
    const bookedDate = formatShortDate(b.timestamp);
    const rawId = String(b.id || '');
    const canAddService = showAddService && rawId && statusKey !== 'CANCELLED' && statusKey !== 'NO_SHOW';
    const serviceBtnHtml = canAddService
        ? `<div class="apk-booking-actions"><button type="button" class="btn btn-sm" style="background:#1E3A8A; color:#ffffff; border:1px solid #1E3A8A; border-radius:8px; font-weight:700; padding:6px 12px; font-size:0.78rem; white-space:nowrap;" onclick='window.openAddFoodServiceModal(${escapeRoomField(JSON.stringify(rawId))})'>+ Service</button></div>`
        : '';

    return `
        <article class="apk-booking-card${isCancelled ? ' is-cancelled' : ''}">
            <div class="apk-booking-card-top">
                <div class="apk-bk-meta">
                    <span class="apk-bk-chip">BK# ${bkNum}</span>
                    <span class="apk-bk-date">Booked: ${bookedDate}</span>
                </div>
                <div class="apk-card-top-right">
                    <span class="ledger-status ledger-status-${statusClass}">${escapeRoomField(statusLabel)}</span>
                </div>
            </div>
            <div class="apk-booking-card-main">
                <div>
                    <h3>${escapeRoomField(b.guestName || 'Guest')}</h3>
                    <p>${escapeRoomField(b.guestPhone || b.guestEmail || 'No contact added')} · <strong>${roomLabel}</strong></p>
                </div>
                <div class="apk-booking-dates">
                    <span>${formatShortDate(b.checkInDate)} → ${formatShortDate(b.checkOutDate)}</span>
                    <small>${Math.max(1, Number(b.roomQuantity) || 1)} room(s)</small>
                </div>
            </div>
            <div class="apk-booking-card-footer">
                <div class="apk-booking-amounts">
                    <span>Total: <strong>₹${total.toLocaleString('en-IN')}</strong></span>
                    <span>Paid: <strong class="is-paid">₹${paid.toLocaleString('en-IN')}</strong></span>
                    <span>Due: <strong class="${balance > 0 ? 'is-due' : 'is-paid'}">₹${balance.toLocaleString('en-IN')}</strong></span>
                </div>
                ${serviceBtnHtml}
            </div>
        </article>
    `;
}

export function renderUpcomingFirstBooking(container, bookings, searchQuery = '') {
    if (!container) return;

    const todayKey = istDateKey(Date.now());
    const query = String(searchQuery || '').trim().toLowerCase();

    const upcoming = (bookings || []).filter(b => {
        if (!b || typeof b !== 'object') return false;
        const { key } = getLedgerStatusInfo(b);
        if (key === 'CANCELLED' || key === 'NO_SHOW') return false;
        const { ciKey } = getBookingDateRange(b);
        if (!ciKey || ciKey <= todayKey) return false;
        if (!query) return true;
        return (
            String(b.guestName || '').toLowerCase().includes(query) ||
            String(b.guestPhone || '').toLowerCase().includes(query) ||
            String(b.bookingNumber || '').toLowerCase().includes(query) ||
            String(b.roomNumber || '').toLowerCase().includes(query) ||
            String(b.roomType || '').toLowerCase().includes(query)
        );
    }).sort((a, b) => {
        const aCi = getBookingDateRange(a).ciKey || '';
        const bCi = getBookingDateRange(b).ciKey || '';
        if (aCi !== bCi) return aCi.localeCompare(bCi);
        return (Number(b.timestamp) || 0) - (Number(a.timestamp) || 0);
    });

    if (upcoming.length === 0) {
        container.innerHTML = `<div class="apk-empty-glass">${query ? 'No upcoming booking matches your search' : 'No upcoming bookings'}</div>`;
        return;
    }

    const formatShortDate = ts => ts
        ? new Date(Number(ts)).toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' })
        : '—';
    container.innerHTML = renderHomeBookingCard(upcoming[0], formatShortDate);
}

function getLedgerStatusInfo(booking) {
    const { effNorm } = getBookingActionFlags(booking);
    if (effNorm === 'OK' || effNorm === 'CONFIRMED' || effNorm === 'BOOKED') return { key: 'OK', label: 'OK', cssClass: 'confirmed' };
    if (effNorm === 'CHECK-IN' || effNorm === 'CHECK_IN' || effNorm === 'CHECK_IN_DUE' || effNorm === 'CHECKED_IN') return { key: 'CHECK_IN', label: 'Check-In', cssClass: 'checked-in' };
    if (effNorm === 'STAYOVER') return { key: 'STAYOVER', label: 'Stayover', cssClass: 'stayover' };
    if (effNorm === 'CHECK-OUT' || effNorm === 'CHECK_OUT' || effNorm === 'CHECK_OUT_DUE' || effNorm === 'COMPLETED' || effNorm === 'AUTO_CHECKED_OUT' || effNorm === 'CHECKED_OUT') return { key: 'CHECK_OUT', label: 'Check-Out', cssClass: 'pending' };
    if (effNorm === 'NO-SHOW' || effNorm === 'NO_SHOW' || effNorm === 'NOSHOW') return { key: 'NO_SHOW', label: 'No Show', cssClass: 'cancelled' };
    if (effNorm === 'CANCELLED' || effNorm === 'CANCELED' || effNorm === 'CANCEL' || effNorm === 'DELETED' || effNorm === 'REMOVED') return { key: 'CANCELLED', label: 'Cancelled', cssClass: 'cancelled' };
    return { key: 'OK', label: 'OK', cssClass: 'confirmed' };
}

export function renderReservationsTable(container, bookings, searchFilter = '', statusFilter = '', options = {}) {
    if (!container) return;

    const formatDate = timestamp => {
        if (!timestamp) return '—';
        const date = new Date(Number(timestamp));
        return Number.isNaN(date.getTime())
            ? '—'
            : date.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
    };
    const formatCurrency = amount => `₹${amount.toLocaleString('en-IN')}`;

    let filtered = [...(bookings || [])];

    if (searchFilter) {
        const query = String(searchFilter).trim().toLowerCase();
        if (query) {
            filtered = filtered.filter(b => [
                b.guestName,
                b.guestPhone,
                b.guestEmail,
                b.bookingNumber,
                b.invoiceNumber,
                b.roomType,
                b.roomCategoryId,
                b.roomNumber
            ].filter(Boolean).join(' ').toLowerCase().includes(query));
        }
    }

    const selectedStatus = String(statusFilter || 'ALL').toUpperCase();
    if (selectedStatus && selectedStatus !== 'ALL') {
        filtered = filtered.filter(b => getLedgerStatusInfo(b).key === selectedStatus);
    }

    if (options.fromMs || options.toMs) {
        const field = options.dateField || 'checkInDate';
        filtered = filtered.filter(b => {
            const val = Number(b[field]) || 0;
            if (options.fromMs && val < options.fromMs) return false;
            if (options.toMs && val > options.toMs) return false;
            return true;
        });
    }

    const todayKey = istDateKey(Date.now());
    if (!options.fromMs && !options.toMs) {
        filtered = filtered.filter(b => {
            const { ciKey, coKey } = getBookingDateRange(b);
            const cancelledKey = Number(b.cancelledAt) > 0 ? istDateKey(Number(b.cancelledAt)) : '';
            const noShowKey = Number(b.noShowAt) > 0 ? istDateKey(Number(b.noShowAt)) : '';
            return ciKey >= todayKey || coKey >= todayKey || cancelledKey >= todayKey || noShowKey >= todayKey;
        });
    }

    filtered.sort((a, b) => {
        const aRange = getBookingDateRange(a);
        const bRange = getBookingDateRange(b);
        const aKey = (aRange.ciKey && aRange.ciKey < todayKey && aRange.coKey >= todayKey) ? todayKey : (aRange.ciKey || '');
        const bKey = (bRange.ciKey && bRange.ciKey < todayKey && bRange.coKey >= todayKey) ? todayKey : (bRange.ciKey || '');
        if (aKey !== bKey) return aKey.localeCompare(bKey);
        return (Number(b.timestamp) || 0) - (Number(a.timestamp) || 0);
    });

    if (filtered.length === 0) {
        container.innerHTML = `<tr><td colspan="9" class="ledger-empty-state">No reservations matching criteria</td></tr>`;
        return;
    }

    container.innerHTML = filtered.map(booking => {
        const { label: statusLabel, cssClass: statusClass } = getLedgerStatusInfo(booking);
        const total = Number(booking.totalAmount) || 0;
        const paid = Number(booking.advancePaid) || 0;
        const roomQty = Math.max(1, Number(booking.roomQuantity) || 1);
        const roomLabel = booking.roomNumber
            ? `Room ${booking.roomNumber}${booking.roomType ? ` · ${booking.roomType}` : ''}`
            : (booking.roomType || booking.roomCategoryId || '—');

        // Commission calculated on taxable room amount (excl. GST), matching Finance & Admin APK
        const nightlyRate = Number(booking.roomRent ?? booking.roomPrice ?? booking.pricePerNight ?? 0) || 0;
        const gstRatePct = nightlyRate > 7500 ? 18 : 5;
        const gstVal = Number(booking.gstAmount) > 0
            ? Number(booking.gstAmount)
            : (total * gstRatePct) / (100 + gstRatePct);
        const taxableAmount = Math.max(0, total - gstVal);
        const commStr = String(booking.commission || '').trim();
        let commAmt = 0;
        if (commStr && commStr !== '0' && commStr !== '0%') {
            if (commStr.includes('%')) {
                const pct = Number(commStr.replace('%', '').trim()) || 0;
                commAmt = (taxableAmount * pct) / 100;
            } else {
                commAmt = Number(commStr.replace(/[^0-9.-]/g, '')) || 0;
            }
        }
        const commSub = (commAmt > 0 && commStr.includes('%'))
            ? `<small class="ledger-muted">${escapeRoomField(commStr)}</small>`
            : '';

        const bkNumber = String(booking.bookingNumber || booking.id || '').trim();
        const copyBtn = bkNumber
            ? `<button type="button" class="bk-copy-btn" title="Copy booking number" aria-label="Copy booking number" onclick='window.copyBookingRef(${escapeRoomField(JSON.stringify(bkNumber))}, this)'>${COPY_ICON_SVG}</button>`
            : '';

        return `
            <tr>
                <td>
                    <div class="ledger-guest-name">${escapeRoomField(booking.guestName || 'Guest')}</div>
                    <small class="ledger-muted">${escapeRoomField(booking.guestPhone || booking.guestEmail || 'No contact added')}</small>
                </td>
                <td>
                    <div class="ledger-stay-dates">${formatDate(booking.checkInDate)}</div>
                    ${booking.checkInTimeLabel ? `<small class="ledger-muted">${escapeRoomField(booking.checkInTimeLabel)}</small>` : ''}
                </td>
                <td>
                    <div class="ledger-stay-dates">${formatDate(booking.checkOutDate)}</div>
                    ${booking.checkOutTimeLabel ? `<small class="ledger-muted">${escapeRoomField(booking.checkOutTimeLabel)}</small>` : ''}
                </td>
                <td>
                    <div>${escapeRoomField(roomLabel)}</div>
                    <small class="ledger-muted">${roomQty} room${roomQty === 1 ? '' : 's'}</small>
                </td>
                <td>${formatDate(booking.timestamp)}</td>
                <td><span class="ledger-status ledger-status-${statusClass}">${escapeRoomField(statusLabel)}</span></td>
                <td>
                    <div>${formatCurrency(Math.round(commAmt))}</div>
                    ${commSub}
                </td>
                <td class="ledger-paid">${formatCurrency(paid)}</td>
                <td>
                    <div class="ledger-booking-ref-row"><span>${escapeRoomField(bkNumber || '—')}</span>${copyBtn}</div>
                </td>
            </tr>
        `;
    }).join('');
}

export function renderGuestLedger(bookings, searchFilter = '', statusFilter = 'ALL') {
    const container = document.getElementById('guest-ledger-table-body');
    if (!container) return;

    const escapeHtml = value => String(value ?? '').replace(/[&<>"']/g, char => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#39;'
    })[char]);
    const getStatus = booking => String(booking.status || 'BOOKED').toUpperCase();
    const isCancelled = status => status === 'CANCELLED' || status === 'CANCELED';
    const isCheckedOut = status => status === 'COMPLETED' || status === 'CHECKED_OUT';
    const statusLabels = {
        BOOKED: ['OK', 'confirmed'],
        CONFIRMED: ['OK', 'confirmed'],
        CHECKED_IN: ['Check-In', 'checked-in'],
        COMPLETED: ['Check-Out', 'checked-out'],
        CHECKED_OUT: ['Check-Out', 'checked-out'],
        CANCELLED: ['Cancelled', 'cancelled'],
        CANCELED: ['Cancelled', 'cancelled'],
        NO_SHOW: ['No Show', 'cancelled']
    };
    const formatDate = timestamp => {
        if (!timestamp) return '—';
        const date = new Date(Number(timestamp));
        return Number.isNaN(date.getTime())
            ? '—'
            : date.toLocaleDateString('en-GB', { day: '2-digit', month: 'short', year: 'numeric' });
    };
    const formatCurrency = amount => `₹${amount.toLocaleString('en-IN')}`;
    const allBookings = Array.isArray(bookings) ? bookings : [];

    const activeCount = allBookings.filter(booking => {
        const status = getStatus(booking);
        return status === 'BOOKED' || status === 'CONFIRMED' || status === 'CHECKED_IN';
    }).length;
    const checkedInCount = allBookings.filter(booking => getStatus(booking) === 'CHECKED_IN').length;
    const outstandingBalance = allBookings.reduce((balance, booking) => {
        if (isCancelled(getStatus(booking))) return balance;
        const total = Number(booking.totalAmount) || 0;
        const paid = Number(booking.advancePaid) || 0;
        return balance + Math.max(total - paid, 0);
    }, 0);

    const activeElement = document.getElementById('ledger-active-count');
    const checkedInElement = document.getElementById('ledger-checked-in-count');
    const balanceElement = document.getElementById('ledger-balance-total');
    if (activeElement) activeElement.textContent = String(activeCount);
    if (checkedInElement) checkedInElement.textContent = String(checkedInCount);
    if (balanceElement) balanceElement.textContent = formatCurrency(outstandingBalance);

    const todayKey = istDateKey(Date.now());
    const query = String(searchFilter || '').trim().toLowerCase();
    const selectedStatus = String(statusFilter || 'ALL').toUpperCase();
    const filtered = allBookings.filter(booking => {
        if (!query) {
            const { ciKey, coKey } = getBookingDateRange(booking);
            const cancelledKey = Number(booking.cancelledAt) > 0 ? istDateKey(Number(booking.cancelledAt)) : '';
            const noShowKey = Number(booking.noShowAt) > 0 ? istDateKey(Number(booking.noShowAt)) : '';
            const isTodayOrFuture = ciKey >= todayKey || coKey >= todayKey || cancelledKey >= todayKey || noShowKey >= todayKey;
            if (!isTodayOrFuture) return false;
        }
        const statusInfo = getLedgerStatusInfo(booking);
        const statusMatches = selectedStatus === 'ALL' || statusInfo.key === selectedStatus;
        const searchable = [
            booking.guestName,
            booking.guestPhone,
            booking.guestEmail,
            booking.bookingNumber,
            booking.invoiceNumber,
            booking.id,
            booking.roomType,
            booking.roomCategoryId
        ].filter(Boolean).join(' ').toLowerCase();
        return statusMatches && (!query || searchable.includes(query));
    }).sort((a, b) => {
        const aRange = getBookingDateRange(a);
        const bRange = getBookingDateRange(b);
        const aCurrentOrFuture = aRange.ciKey >= todayKey || aRange.coKey >= todayKey;
        const bCurrentOrFuture = bRange.ciKey >= todayKey || bRange.coKey >= todayKey;
        if (aCurrentOrFuture !== bCurrentOrFuture) return aCurrentOrFuture ? -1 : 1;
        const aKey = (aRange.ciKey && aRange.ciKey < todayKey && aRange.coKey >= todayKey) ? todayKey : (aRange.ciKey || '');
        const bKey = (bRange.ciKey && bRange.ciKey < todayKey && bRange.coKey >= todayKey) ? todayKey : (bRange.ciKey || '');
        if (aKey !== bKey) {
            return aCurrentOrFuture ? aKey.localeCompare(bKey) : bKey.localeCompare(aKey);
        }
        return (Number(b.timestamp) || 0) - (Number(a.timestamp) || 0);
    });

    if (filtered.length === 0) {
        const hasFilters = query || selectedStatus !== 'ALL';
        container.innerHTML = `<tr><td colspan="9" class="ledger-empty-state">${hasFilters ? 'No guest records match your filters.' : 'No guest records yet.'}</td></tr>`;
        return;
    }

    container.innerHTML = filtered.map(booking => {
        const { key: statusKey, label: statusLabel, cssClass: statusClass } = getLedgerStatusInfo(booking);

        const total = Number(booking.totalAmount) || 0;
        const serviceCharge = Number(booking.otherChargeAmount ?? booking.serviceCharge ?? booking.extraCharges ?? 0) || 0;
        const paid = Number(booking.advancePaid) || 0;
        const due = Math.max(total - paid, 0);
        const nights = booking.checkInDate && booking.checkOutDate
            ? Math.max(1, Math.round((Number(booking.checkOutDate) - Number(booking.checkInDate)) / 86400000))
            : null;
        const roomQty = Math.max(1, Number(booking.roomQuantity) || 1);
        const rawRoomPrice = Number(booking.roomPrice ?? booking.pricePerNight ?? booking.basePrice ?? booking.rent);
        const roomPrice = Number.isFinite(rawRoomPrice) && rawRoomPrice > 0
            ? rawRoomPrice
            : Math.round(Math.max(0, total - serviceCharge) / ((nights || 1) * roomQty));
        const bookingId = escapeHtml(booking.id || '');
        const isCancelled = statusKey === 'CANCELLED';
        const restoreReq = booking.restoreRequest || null;
        const restoreReqStatus = restoreReq ? String(restoreReq.status || '').toUpperCase() : '';
        const isRestorePending = restoreReqStatus === 'PENDING';
        const isRestoreRejected = restoreReqStatus === 'REJECTED';
        const pendingTitle = isRestorePending
            ? `Waiting for approval in Admin App Inbox${restoreReq.reason ? `: ${escapeHtml(restoreReq.reason)}` : ''}`
            : '';
        const requestBtnTitle = isRestoreRejected
            ? 'Previous restore request was rejected. Click to submit a new request.'
            : 'Send a restore request to this hotel Admin App Inbox';

        const actionsHtml = isCancelled
            ? (isRestorePending
                ? `<button type="button" class="btn btn-outline btn-sm" disabled style="opacity:0.8; cursor:not-allowed; border-color:#d97706; color:#b45309; background:#fffbeb; font-weight:700;" title="${pendingTitle}">Restore Pending</button>`
                : `<button type="button" class="btn btn-outline btn-sm" style="border-color:#d97706; color:#b45309; background:#fffbeb; font-weight:700;" title="${requestBtnTitle}" data-ledger-action="request-restore" data-booking-id="${bookingId}">Request Restore</button>`)
            : `<button type="button" class="ledger-action-primary" style="background:#1E3A8A; color:#ffffff; border-color:#1E3A8A; border-radius:8px; font-weight:700;" data-ledger-action="pay" data-booking-id="${bookingId}">Pay</button>
                        <button type="button" class="btn btn-outline btn-sm" data-ledger-action="actions" data-booking-id="${bookingId}">Booking actions</button>`;

        return `
            <tr>
                <td>
                    <div class="ledger-guest-name">${escapeHtml(booking.guestName || 'Guest')}</div>
                    <small class="ledger-muted">${escapeHtml(booking.guestPhone || booking.guestEmail || 'No contact added')}</small>
                    <small class="ledger-booking-ref">BK# ${escapeHtml(booking.bookingNumber || booking.id || '—')} · INV# ${escapeHtml(booking.invoiceNumber || ((booking.bookingNumber || booking.id) ? `INV-${String(booking.bookingNumber || booking.id).slice(-6).toUpperCase()}` : '—'))}</small>
                </td>
                <td>
                    <div class="ledger-stay-dates">${formatDate(booking.checkInDate)} – ${formatDate(booking.checkOutDate)}</div>
                    <small class="ledger-muted">${nights ? `${nights} night${nights === 1 ? '' : 's'}` : 'Dates not set'}${booking.checkInTimeLabel || booking.checkOutTimeLabel ? ` · ${escapeHtml(booking.checkInTimeLabel || '12:00 PM')} → ${escapeHtml(booking.checkOutTimeLabel || '12:00 PM')}` : ''}</small>
                </td>
                <td>${formatCurrency(roomPrice)}</td>
                <td>${formatCurrency(total)}</td>
                <td>${formatCurrency(serviceCharge)}</td>
                <td>${formatCurrency(paid)}</td>
                <td class="${due > 0 ? 'ledger-due' : 'ledger-paid'}">${formatCurrency(due)}</td>
                <td><span class="ledger-status ledger-status-${statusClass}">${escapeHtml(statusLabel)}</span></td>
                <td>
                    <div class="ledger-actions">
                        ${actionsHtml}
                    </div>
                </td>
            </tr>
        `;
    }).join('');
}

export function renderRoomDetails(allRooms, container) {
    if (!container) return;

    if (allRooms.length === 0) {
        container.innerHTML = `
            <div style="grid-column: 1/-1; text-align: center; padding: 40px; background: white; border-radius: 12px;">
                <p style="color: #666; margin-bottom: 16px;">No rooms registered yet.</p>
                <button class="btn btn-primary" onclick="window.openAddRoomModal()">+ Add Your First Room</button>
            </div>
        `;
        return;
    }

    container.innerHTML = allRooms.map(room => {
        const roomImg = escapeRoomField(room.imageUrl || 'https://images.unsplash.com/photo-1611892440504-42a792e24d32?q=80&w=800');
        const roomName = escapeRoomField(room.roomType || 'Standard Room');
        const roomCategoryId = String(room.roomCategoryId || room.roomNumber || '');
        const roomCategoryArgument = escapeRoomField(JSON.stringify(roomCategoryId));
        const available = room.isAvailable !== false;
        const bedType = escapeRoomField(room.bedType || 'Not set');
        const amenities = normalizeRoomAmenities(room.amenities);
        const amenityMarkup = ROOM_AMENITIES
            .filter(amenity => amenities[amenity.id])
            .map(amenity => `<span class="room-detail-amenity" title="${amenity.label}">${amenity.icon} ${amenity.label}</span>`)
            .join('') || '<span class="room-detail-amenity-empty">No room amenities selected</span>';

        return `
            <div class="room-card-v2" style="background: white; border-radius: 16px; overflow: hidden; border: 1px solid #E2E8F0; box-shadow: 0 4px 6px -1px rgba(0,0,0,0.05);">
                <div class="room-card-header" style="position: relative;">
                    <img src="${roomImg}" alt="${roomName}" style="width: 100%; height: 180px; object-fit: cover;">
                    <div class="room-title-overlay" style="position: absolute; bottom: 0; left: 0; right: 0; background: linear-gradient(transparent, rgba(0,0,0,0.8)); padding: 12px 16px; color: white;">
                        <h4 style="margin: 0; font-size: 1.1rem;">${roomName}</h4>
                    </div>
                </div>
                <div class="room-card-content" style="padding: 16px;">
                    ${room.roomNumber && room.roomNumber !== roomCategoryId ? `<div class="stat-row" style="margin-bottom: 6px;">Room No: <b>${escapeRoomField(room.roomNumber)}</b></div>` : ''}
                    ${Number(room.basePrice ?? room.price) > 0 ? `<div class="stat-row" style="margin-bottom: 6px;">Base Price: <b>₹${Number(room.basePrice ?? room.price).toLocaleString('en-IN')}/night</b></div>` : ''}
                    <div class="stat-row" style="margin-bottom: 6px;">Total Units: <b>${room.totalUnits || 1} rooms</b></div>
                    <div class="stat-row" style="margin-bottom: 6px;">Max Guests: <b>${room.maxGuests || 2} guests per room</b></div>
                    <div class="stat-row" style="margin-bottom: 6px;">Bed Type: <b>${bedType}</b></div>
                    <div class="stat-row" style="margin-bottom: 6px;">Room Size: <b>${room.roomSize ? `${room.roomSize} sq. ft.` : 'Not set'}</b></div>
                    <div class="stat-row" style="margin-bottom: 6px;">Bathrooms: <b>${room.numberOfBathrooms ?? room.numBathrooms ?? 'Not set'}${(room.bathroomPrivate ?? room.isBathroomPrivate) ? ' (private)' : ''}</b></div>
                    <div class="room-detail-amenities">${amenityMarkup}</div>
                    <div class="stat-row" style="margin-bottom: 12px;">Status: <b style="color: ${available ? '#10B981' : '#EF4444'}">${available ? 'Available' : 'Closed/Blocked'}</b></div>

                    <div class="room-card-actions-v2" style="display: flex; gap: 8px; flex-wrap: wrap;">
                        <button type="button" class="btn btn-primary btn-sm" style="flex: 1;" onclick="window.openEditRoomModal(${roomCategoryArgument})">Edit</button>
                        <button type="button" class="btn btn-danger btn-sm" style="flex: 1;" onclick="window.deleteRoom(${roomCategoryArgument})">Delete</button>
                    </div>
                </div>
            </div>
        `;
    }).join('') + `
        <div class="create-room-card" onclick="window.openAddRoomModal()" style="background: #F8FAFC; border: 2px dashed #CBD5E1; border-radius: 16px; display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 280px; cursor: pointer; transition: 0.2s;">
            <h3 style="color: #475569; font-size: 1rem; margin-bottom: 8px;">Create a new room</h3>
            <div class="plus-circle" style="width: 44px; height: 44px; border-radius: 50%; background: #1976D2; color: white; display: flex; align-items: center; justify-content: center; font-size: 1.5rem; font-weight: bold;">+</div>
        </div>
    `;
}

export function renderPmsGrid(container, rooms, bookings, startDate = new Date()) {
    const monthsHeader = document.getElementById('pms-months-header');
    const daysHeader = document.getElementById('pms-days-header');
    const timelineContent = document.getElementById('pms-timeline-content');

    if (!daysHeader || !timelineContent) return;

    const daysCount = 14;
    const dates = [];
    const base = new Date(startDate);
    base.setHours(0,0,0,0);

    for (let i = 0; i < daysCount; i++) {
        const d = new Date(base.getTime() + i * 86400000);
        dates.push(d);
    }

    if (monthsHeader) {
        const monthName = base.toLocaleDateString('en-US', { month: 'long', year: 'numeric' });
        monthsHeader.innerHTML = `<div style="padding: 8px; font-weight: bold; color: #1E293B; background: #E2E8F0; text-align: center; border-radius: 4px;">${monthName}</div>`;
    }

    daysHeader.innerHTML = dates.map(d => `
        <div class="day-col-header" style="flex: 1; min-width: 60px; text-align: center; padding: 6px; border-right: 1px solid #E2E8F0; font-size: 0.75rem; background: #F8FAFC;">
            <b>${d.getDate()}</b><br>
            <span style="color: #64748B;">${d.toLocaleDateString('en-US', { weekday: 'short' })}</span>
        </div>
    `).join('');

    const displayRooms = rooms;

    timelineContent.innerHTML = displayRooms.map(r => {
        const roomCategoryId = r.roomCategoryId || r.roomNumber;
        const roomBookings = bookings.filter(b =>
            b.roomCategoryId
                ? b.roomCategoryId === roomCategoryId
                : b.roomNumber === r.roomNumber || b.roomType === r.roomType
        );

        return `
            <div class="pms-row" style="display: flex; height: 50px; border-bottom: 1px solid #E2E8F0; align-items: center;">
                <div class="pms-room-title" style="width: 140px; padding: 8px 12px; font-weight: bold; font-size: 0.85rem; border-right: 1px solid #E2E8F0; background: #F8FAFC;">
                    ${escapeRoomField(r.roomType || 'Standard Room')} (${r.totalUnits || 1})
                </div>
                <div class="pms-days-cells" style="flex: 1; display: flex; position: relative; height: 100%;">
                    ${dates.map(d => {
                        const bookedUnits = roomBookings.reduce((total, b) => {
                            const inTime = b.checkInDate || 0;
                            const outTime = b.checkOutDate || 0;
                            const isBooked = d.getTime() >= inTime && d.getTime() < outTime &&
                                !['CANCELLED', 'CANCELED'].includes(String(b.status || 'BOOKED').toUpperCase());
                            return total + (isBooked ? Math.max(1, Number(b.roomQuantity) || 1) : 0);
                        }, 0);
                        const capacity = Number(r.totalUnits) || 1;
                        const isBooked = bookedUnits >= capacity;

                        return `
                            <div class="pms-cell" style="flex: 1; min-width: 60px; border-right: 1px solid #E2E8F0; background: ${isBooked ? '#FEE2E2' : bookedUnits > 0 ? '#FEF3C7' : '#FFFFFF'}; display: flex; align-items: center; justify-content: center;">
                                ${bookedUnits > 0 ? `<span style="font-size: 0.7rem; color: ${isBooked ? '#DC2626' : '#92400E'}; font-weight: bold;">${bookedUnits}/${capacity}</span>` : ''}
                            </div>
                        `;
                    }).join('')}
                </div>
            </div>
        `;
    }).join('');
}
