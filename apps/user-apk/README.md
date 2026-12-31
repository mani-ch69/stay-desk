# StayDesk Guest App (`:user_app`)

Standalone Android Marketplace App (`com.staydesk.guest`) governed centrally by StayDesk CRS (`/crs/platform_config/user_apk`).

- Connects to the live `stay-desk-pms-app` Firebase project programmatically in `GuestApplication.kt`.
- Controlled from `apps/crs-web/`: Maintenance Mode, Announcement Banner, Force Update (`minVersionCode`), Marketplace On/Off, Payment Modes (`onlineRazorpay` / `payAtHotel`).
- Optional production step: register `com.staydesk.guest` inside Firebase Console when enabling Google Sign-In, FCM Push, or Play Store release.
