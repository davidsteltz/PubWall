# PubWall Roadmap

## Private Studio Leases — Payments & Billing (Future Milestone)

PubWall's Firestore security rules already isolate lease entitlements so regular clients cannot modify `users/{uid}.studioLeaseSlots`, `private_studios/{studioId}.leaseStatus`, or `private_studios/{studioId}.graceEndsAt` (only admins or a trusted server via Firebase Admin SDK can write them).

When ready to enable paid Private Studio leases across Android and Web without violating laws or Google Play policies:

### 1. Business, Tax & Legal Disclosures
- **Tax / VAT handling**:
  - **Web**: Prefer a **Merchant of Record** (e.g., Paddle or Lemon Squeezy) to automatically handle global sales tax/VAT calculation, collection, and remittance—or use **Stripe Checkout + Stripe Tax**.
  - **Android**: Google Play handles tax collection/remittance in most major regions automatically.
- **Legal pages**: Publish a **Terms of Service** alongside `docs/privacy-policy.html` covering recurring price, billing cycle, cancellation steps, refund policy, and the **90-day read-only grace period + PNG export guarantee** when a lease expires.
- **Tax identity**: Complete W-9 / tax verification on Google Play Payments Profile and the web payment provider.

### 2. Google Play Billing (Android)
- Digital subscriptions/leases sold inside the Google Play Android app **must** use the **Google Play Billing Library** (do not link out to external web checkout inside the Android app unless enrolled in Play's region-specific Alternative Billing programs).
- Subscriptions / in-app purchases are permitted (advertising SDKs remain excluded to preserve Google Play Creator Program eligibility).
- Play Console setup:
  1. Set up Payments Profile / Merchant Account and enroll in the **15% service fee tier** (first $1M/year).
  2. Create subscription product(s) (e.g., *Private Studio Lease — Monthly / Annual*) with base plans and grace/account-hold settings.
  3. Enable **Real-Time Developer Notifications (RTDN)** via Google Cloud Pub/Sub.
  4. Update the Play Console **Data Safety** form to disclose Purchase History / Financial Info.

### 3. Web Checkout (`pubwall.art`)
- Integrate hosted checkout (Paddle, Lemon Squeezy, or Stripe Checkout + Billing Portal) passing the signed-in artist's Firebase `uid` in checkout metadata.
- Cross-platform entitlement consumption is permitted: leases bought on `pubwall.art` unlock Private Studios on Android under the same Google account and vice versa.

### 4. Trusted Server Entitlement Sync (Cloud Functions / Cloud Run)
- Deploy lightweight backend handlers using the **Firebase Admin SDK** (or use **RevenueCat** as a unified billing layer):
  - **Android**: Verify purchase tokens via Google Play Developer API (`purchases.subscriptionsv2.get`), acknowledge purchases within 3 days, and process RTDN Pub/Sub events.
  - **Web**: Verify signed webhooks from the web payment provider.
- Firestore state mapping:
  - Active/renewed lease → increment/maintain `users/{uid}.studioLeaseSlots`; restore any grace studios to `leaseStatus: "active"` and `graceEndsAt: null`.
  - Expired/refunded lease → decrement `studioLeaseSlots`; flip excess studios to `leaseStatus: "grace"` with `graceEndsAt` set 90 days out.

### 5. Client UX & Store Review Requirements
- Replace *"Request Early-Access Lease"* with native Play Billing purchase sheet on Android and hosted checkout on Web.
- Display exact local price, renewal cadence, and cancellation terms before purchase, plus a **"Manage Subscription"** action (Play Subscriptions link on Android, customer billing portal on Web).
