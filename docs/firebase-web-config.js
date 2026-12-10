/**
 * Optional Firebase Web Configuration for PubWall Live Shared Wall Sync.
 *
 * Out of the box, PubWall Web runs fully on-device using browser cookies + localStorage
 * (30 strokes/hour quota, streaks, tool unlocks, and persistent drawings with zero setup).
 *
 * To enable optional "Sign in with Google" + real-time sync with your Android app's
 * shared Firestore wall:
 *   1. Open Firebase Console -> Project "gen-lang-client-0384334142" -> Project Settings
 *      -> Your apps -> Add Web App (</>) -> copy apiKey and appId below.
 *   2. In Firebase Console -> Authentication -> Settings -> Authorized domains, add your
 *      web host (e.g., "pubwall.art" and "www.pubwall.art").
 */
export const FIREBASE_WEB_CONFIG = {
  apiKey: "AIzaSyDtDS-1MupoUpxqOKQJQ2tSLSAZBuHWRyY",
  // Switch to "auth.pubwall.art" once https://auth.pubwall.art/__/auth/handler returns 200 OK
  authDomain: "gen-lang-client-0384334142.firebaseapp.com",
  projectId: "gen-lang-client-0384334142",
  storageBucket: "gen-lang-client-0384334142.firebasestorage.app",
  messagingSenderId: "187518639724",
  appId: "1:187518639724:web:bc0f76d2605a17d40ec249",
  databaseId: "ai-studio-android-etchwall-7acc4a28-caf0-477b-b0d7-505b6af0ca7b"
};

export function isFirebaseWebConfigured() {
  return Boolean(
    FIREBASE_WEB_CONFIG.apiKey &&
    FIREBASE_WEB_CONFIG.apiKey.trim().length > 10 &&
    FIREBASE_WEB_CONFIG.appId &&
    FIREBASE_WEB_CONFIG.appId.trim().length > 10
  );
}
