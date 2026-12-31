// STRICTLY IN-MEMORY Local Preview Sandbox Data.
// NEVER written to Firebase. Used only when user clicks "Explore UI in Local Preview Mode".
const NOW = Date.now();
const HR = 3600 * 1000;

export function buildPreviewSnapshot() {
    return {
        properties: {
            gh_69587157: {
                hotelId: 'gh_69587157',
                hotelName: 'Ganga Homes Heritage',
                city: 'Varanasi',
                approvalStatus: 'LIVE',
                tier: 'PRO',
                billingModel: 'BOTH',
                commissionPercent: 15,
                monthlySubscriptionInr: 999,
                bankVerified: true,
                payoutHold: false,
                featured: true,
                roomsCount: 12,
                bankSummary: 'SBI ****4821 · gangahomes@oksbi',
                featureFlags: { onlineBooking: true, payAtHotel: true, icalSync: true, roomService: true }
            },
            kashi_river_view: {
                hotelId: 'kashi_river_view',
                hotelName: 'Kashi River View Inn',
                city: 'Varanasi',
                approvalStatus: 'LIVE',
                tier: 'STANDARD',
                billingModel: 'COMMISSION',
                commissionPercent: 18,
                monthlySubscriptionInr: 0,
                bankVerified: true,
                payoutHold: false,
                featured: true,
                roomsCount: 8,
                bankSummary: 'HDFC ****9104 · kashiriver@ybl',
                featureFlags: { onlineBooking: true, payAtHotel: true, icalSync: false, roomService: false }
            },
            ayodhya_saryu: {
                hotelId: 'ayodhya_saryu',
                hotelName: 'Saryu Residency & Suites',
                city: 'Ayodhya',
                approvalStatus: 'PENDING',
                tier: 'STANDARD',
                billingModel: 'BOTH',
                commissionPercent: 14,
                monthlySubscriptionInr: 799,
                bankVerified: false,
                payoutHold: true,
                payoutHoldReason: 'Pending cancelled cheque / KYC verification',
                featured: false,
                roomsCount: 16,
                bankSummary: 'ICICI ****2239 (Unverified)',
                featureFlags: { onlineBooking: false, payAtHotel: true, icalSync: false, roomService: false }
            },
            prayag_sangam: {
                hotelId: 'prayag_sangam',
                hotelName: 'Sangam Boutique Stay',
                city: 'Prayagraj',
                approvalStatus: 'LEAD',
                tier: 'STARTER',
                billingModel: 'SUBSCRIPTION',
                commissionPercent: 0,
                monthlySubscriptionInr: 1499,
                bankVerified: false,
                payoutHold: false,
                featured: false,
                roomsCount: 10,
                bankSummary: 'Not submitted',
                featureFlags: { onlineBooking: false, payAtHotel: false, icalSync: false, roomService: false }
            }
        },
        payments: {
            pay_1001: {
                id: 'pay_1001', hotelId: 'gh_69587157', bookingNumber: '9823410021', guestName: 'Aarav Sharma',
                source: 'USER_WEB', collectedBy: 'CRS', razorpayPaymentId: 'pay_Qk82La901', grossAmount: 8500,
                commissionPercent: 15, commissionAmount: 1275, taxAmount: 229.5, netHotelPayable: 6995.5,
                hotelCommissionDue: 0, status: 'CAPTURED', settlementId: '', createdAt: NOW - 2 * HR
            },
            pay_1002: {
                id: 'pay_1002', hotelId: 'kashi_river_view', bookingNumber: '9823410044', guestName: 'Priya Verma',
                source: 'USER_APK', collectedBy: 'CRS', razorpayPaymentId: 'pay_Qk91Mb112', grossAmount: 5400,
                commissionPercent: 18, commissionAmount: 972, taxAmount: 174.96, netHotelPayable: 4253.04,
                hotelCommissionDue: 0, status: 'CAPTURED', settlementId: '', createdAt: NOW - 6 * HR
            },
            pay_1003: {
                id: 'pay_1003', hotelId: 'gh_69587157', bookingNumber: '9823410099', guestName: 'Rohan Gupta',
                source: 'CALL_CENTER', collectedBy: 'HOTEL', razorpayPaymentId: '', grossAmount: 3000,
                commissionPercent: 15, commissionAmount: 450, taxAmount: 81, netHotelPayable: 0,
                hotelCommissionDue: 531, status: 'PAY_AT_HOTEL_DUE', settlementId: '', createdAt: NOW - 11 * HR
            },
            pay_1004: {
                id: 'pay_1004', hotelId: 'gh_69587157', bookingNumber: '9823409812', guestName: 'Meera Nair',
                source: 'USER_WEB', collectedBy: 'CRS', razorpayPaymentId: 'pay_Qj77Vx405', grossAmount: 14200,
                commissionPercent: 15, commissionAmount: 2130, taxAmount: 383.4, netHotelPayable: 11686.6,
                hotelCommissionDue: 0, status: 'CAPTURED', settlementId: 'stl_9001', createdAt: NOW - 48 * HR
            }
        },
        settlements: {
            stl_9001: {
                id: 'stl_9001', hotelId: 'gh_69587157', period: '2026-W52', paymentCount: 4,
                onlineGross: 28400, commissionDeducted: 4260, taxDeducted: 766.8,
                subscriptionAdjusted: 999, payAtHotelCommissionDue: 531, netPayoutAmount: 21843.2,
                payoutMethod: 'BANK_TRANSFER', utrReference: 'UTR63659820144', status: 'PAID',
                createdAt: NOW - 72 * HR, paidAt: NOW - 24 * HR
            },
            stl_9002: {
                id: 'stl_9002', hotelId: 'kashi_river_view', period: '2026-W52', paymentCount: 3,
                onlineGross: 16200, commissionDeducted: 2916, taxDeducted: 524.88,
                subscriptionAdjusted: 0, payAtHotelCommissionDue: 0, netPayoutAmount: 12759.12,
                payoutMethod: 'BANK_TRANSFER', utrReference: '', status: 'PENDING_APPROVAL',
                createdAt: NOW - 10 * HR, paidAt: 0
            },
            stl_9003: {
                id: 'stl_9003', hotelId: 'ayodhya_saryu', period: '2026-W52', paymentCount: 2,
                onlineGross: 9200, commissionDeducted: 1288, taxDeducted: 231.84,
                subscriptionAdjusted: 799, payAtHotelCommissionDue: 0, netPayoutAmount: 6881.16,
                payoutMethod: 'BANK_TRANSFER', utrReference: '', status: 'ON_HOLD',
                statusReason: 'Bank account KYC pending', createdAt: NOW - 20 * HR, paidAt: 0
            }
        },
        tasks: {
            tsk_1: { id: 'tsk_1', title: 'Confirm early check-in for BK#9823410021', department: 'CALL_CENTER', priority: 'URGENT', status: 'OPEN', relatedHotelId: 'gh_69587157', assigneeUid: 'u_cc1', dueAt: NOW - 30 * 60000, createdAt: NOW - 3 * HR, description: 'Guest requested 10 AM check-in via phone support.' },
            tsk_2: { id: 'tsk_2', title: 'Complete photo & room upload for Saryu Residency', department: 'PROJECT', priority: 'HIGH', status: 'IN_PROGRESS', relatedHotelId: 'ayodhya_saryu', assigneeUid: 'u_prj1', dueAt: NOW + 5 * HR, createdAt: NOW - 8 * HR, description: '12 rooms photos uploaded, awaiting deluxe bathroom shots.' },
            tsk_3: { id: 'tsk_3', title: 'Verify HDFC settlement UTR batch for Week 52', department: 'FINANCE', priority: 'HIGH', status: 'REVIEW', relatedHotelId: 'kashi_river_view', assigneeUid: 'u_fin1', dueAt: NOW + 4 * HR, createdAt: NOW - 12 * HR, description: 'Approve Kashi River View net payout ₹12,759.12.' },
            tsk_4: { id: 'tsk_4', title: 'Launch New Year Varanasi promo banner & coupon', department: 'MARKETING', priority: 'MEDIUM', status: 'IN_PROGRESS', relatedHotelId: '', assigneeUid: 'u_mkt1', dueAt: NOW + 18 * HR, createdAt: NOW - 14 * HR, description: 'Code STAYNY27 — 12% off on minimum ₹3,000 booking.' },
            tsk_5: { id: 'tsk_5', title: 'Fix iCal sync timeout warning on Kashi Inn', department: 'IT_TECH', priority: 'HIGH', status: 'OPEN', relatedHotelId: 'kashi_river_view', assigneeUid: 'u_it1', dueAt: NOW + 3 * HR, createdAt: NOW - 5 * HR, description: 'Check Airbnb feed URL latency in syncIcalCron logs.' },
            tsk_6: { id: 'tsk_6', title: 'Review cancelled cheque for Saryu Residency bank', department: 'SECURITY', priority: 'HIGH', status: 'OPEN', relatedHotelId: 'ayodhya_saryu', assigneeUid: 'u_sec1', dueAt: NOW + 6 * HR, createdAt: NOW - 7 * HR, description: 'Release payout hold once IFSC + account holder match GST.' },
            tsk_7: { id: 'tsk_7', title: 'Finalize signed MOU with Sangam Boutique', department: 'LEGAL', priority: 'MEDIUM', status: 'OPEN', relatedHotelId: 'prayag_sangam', assigneeUid: '', dueAt: NOW + 48 * HR, createdAt: NOW - 16 * HR, description: 'Subscription agreement draft sent to owner email.' },
            tsk_8: { id: 'tsk_8', title: 'Prepare January Call Center shift roster', department: 'HR', priority: 'MEDIUM', status: 'DONE', relatedHotelId: '', assigneeUid: '', dueAt: NOW + 20 * HR, createdAt: NOW - 30 * HR, description: 'Morning + Evening + Night support coverage locked.' },
            tsk_9: { id: 'tsk_9', title: 'Renew MSG91 / WhatsApp BSP template credits', department: 'PROCUREMENT', priority: 'LOW', status: 'OPEN', relatedHotelId: '', assigneeUid: '', dueAt: NOW + 72 * HR, createdAt: NOW - 22 * HR, description: 'Current credit balance covers ~18 days.' },
            tsk_10: { id: 'tsk_10', title: 'Update peak weekend surge slab for Jan 1-5', department: 'REVENUE', priority: 'MEDIUM', status: 'REVIEW', relatedHotelId: 'gh_69587157', assigneeUid: '', dueAt: NOW + 9 * HR, createdAt: NOW - 10 * HR, description: '+20% dynamic rate band for Ganga Ghat properties.' }
        },
        users: {
            u_sa: { uid: 'u_sa', name: 'Founder (HQ)', email: 'founder@staydesk.in', phone: '+91 98765 00001', departments: { SUPER_ADMIN: true }, status: 'ACTIVE' },
            u_cc1: { uid: 'u_cc1', name: 'Ananya Verma', email: 'ananya.cc@staydesk.in', phone: '+91 98765 11101', departments: { CALL_CENTER: true, GUEST_EXP: true }, status: 'ACTIVE' },
            u_prj1: { uid: 'u_prj1', name: 'Vikram Singh', email: 'vikram.prj@staydesk.in', phone: '+91 98765 22201', departments: { PROJECT: true, QA_AUDIT: true, SUPPLY_BD: true }, status: 'ACTIVE' },
            u_fin1: { uid: 'u_fin1', name: 'Neha Agarwal', email: 'neha.fin@staydesk.in', phone: '+91 98765 33301', departments: { FINANCE: true }, status: 'ACTIVE' },
            u_it1: { uid: 'u_it1', name: 'Karan Mehta', email: 'karan.it@staydesk.in', phone: '+91 98765 44401', departments: { IT_TECH: true }, status: 'ACTIVE' },
            u_mkt1: { uid: 'u_mkt1', name: 'Riya Joshi', email: 'riya.mkt@staydesk.in', phone: '+91 98765 55501', departments: { MARKETING: true, CONTENT: true }, status: 'ACTIVE' },
            u_sec1: { uid: 'u_sec1', name: 'Arjun Rao', email: 'arjun.sec@staydesk.in', phone: '+91 98765 66601', departments: { SECURITY: true, LEGAL: true }, status: 'ACTIVE' }
        },
        campaigns: {
            cmp_1: { id: 'cmp_1', type: 'COUPON', code: 'STAYNY27', title: 'New Year Stay Offer', discountPercent: 12, maxDiscountInr: 1200, minBookingInr: 3000, active: true },
            cmp_2: { id: 'cmp_2', type: 'COUPON', code: 'FIRSTSTAY', title: 'First App Booking', discountPercent: 10, maxDiscountInr: 800, minBookingInr: 1500, active: true },
            cmp_3: { id: 'cmp_3', type: 'BANNER', code: 'VARANASI_TOP', title: 'Kashi Heritage Collection', discountPercent: 0, active: true }
        },
        vendors: {
            v_1: { id: 'v_1', name: 'Firebase / Google Cloud', category: 'Cloud Hosting', monthlyCost: 4200, renewalStatus: 'ACTIVE' },
            v_2: { id: 'v_2', name: 'Razorpay Payment Gateway', category: 'Payments', monthlyCost: 0, renewalStatus: 'ACTIVE' },
            v_3: { id: 'v_3', name: 'WhatsApp BSP Provider', category: 'Messaging', monthlyCost: 1800, renewalStatus: 'DUE_SOON' }
        },
        platform_config: {
            admin_html: { maintenanceMode: false, bannerText: '', featureFlags: { icalSync: true, manualBookings: true, financeTab: true, supportTickets: true } },
            admin_apk: { maintenanceMode: false, bannerText: '', minVersionCode: 1, latestVersionCode: 2, forceUpdate: false, featureFlags: { qrWebLogin: true, biometricLock: true, roomService: true } },
            user_html: { maintenanceMode: false, bannerText: 'New Year Offer: Use STAYNY27 for 12% OFF', marketplaceEnabled: true, paymentModes: { onlineRazorpay: true, payAtHotel: true }, featureFlags: { coupons: true, reviews: false } },
            user_apk: { maintenanceMode: false, bannerText: '', minVersionCode: 1, latestVersionCode: 1, forceUpdate: false, marketplaceEnabled: true, paymentModes: { onlineRazorpay: true, payAtHotel: true } }
        },
        audit_logs: {
            log_1: { id: 'log_1', actorEmail: 'founder@staydesk.in', actorDept: 'SUPER_ADMIN', action: 'SETTLEMENT_PAID', targetPath: 'crs/settlements/stl_9001', reason: 'Weekly NEFT payout released', before: { status: 'APPROVED' }, after: { status: 'PAID', utrReference: 'UTR63659820144' }, timestamp: NOW - 24 * HR },
            log_2: { id: 'log_2', actorEmail: 'arjun.sec@staydesk.in', actorDept: 'SECURITY', action: 'PAYOUT_HOLD_ENABLED', targetPath: 'crs/properties/ayodhya_saryu', reason: 'Pending cancelled cheque / KYC verification', before: { payoutHold: false }, after: { payoutHold: true }, timestamp: NOW - 20 * HR },
            log_3: { id: 'log_3', actorEmail: 'karan.it@staydesk.in', actorDept: 'IT_TECH', action: 'PLATFORM_CONFIG_UPDATED', targetPath: 'crs/platform_config/user_html', reason: 'Added festive promo banner', before: { bannerText: '' }, after: { bannerText: 'New Year Offer: Use STAYNY27 for 12% OFF' }, timestamp: NOW - 6 * HR }
        }
    };
}
