import { FIREBASE_WEB_CONFIG, isFirebaseWebConfigured } from "./firebase-web-config.js?v=41";
import {
  ATELIER_PIGMENTS,
  MAX_STROKES_PER_HOUR,
  chunkIdFor,
  formatPublicArtistName,
  maskRawGoogleNameIfUnchanged,
  sanitizeCustomArtistName,
  studioSurfaceToneById
} from "./renderer.js?v=51";

const FB_VERSION = "11.1.0";
export const PUBLIC_CONTACT_EMAIL = "projects@steltzdesign.com";
const BOOTSTRAP_ADMIN_EMAIL_SHA256 = "5092d6fecd27a15908a89884cc08254439f4dc127253a49e564d475e445f7364";
export const MAX_EXTRA_HOURLY_QUOTA = 500;
export const MAX_STUDIO_LEASE_SLOTS = 20;
export const WALL_GLOBAL_LIMIT = 1200;

/**
 * Public Wall Deletion Tombstone Contract (shared with Android WallRepository.kt in Run 2B)
 *
 * Collection: /wall_stroke_deletions/{strokeId}
 *   - Document ID: deterministic `strokeId` matching the deleted `/wall_strokes/{strokeId}` doc.
 *   - Document shape:
 *       {
 *         strokeId: string,       // deleted /wall_strokes doc ID
 *         deletedBy: string,      // auth UID of stroke owner or moderator/admin
 *         reason: "undo" | "owner_delete" | "mod_delete" | "account_delete",
 *         deletedAt: Timestamp    // Firestore serverTimestamp (single-field index cursor)
 *       }
 *   - Query (single-field index on `deletedAt`, no composite index required):
 *       where("deletedAt", ">", Timestamp(cursor.sec, cursor.ns))
 *       orderBy("deletedAt", "asc")
 *       limit(DELETION_FEED_PAGE_LIMIT)
 *   - Resumable cursor persisted in localStorage under DELETION_CURSOR_STORAGE_KEY:
 *       { sec: number, ns: number }
 */
export const WALL_DELETIONS_COLLECTION = "wall_stroke_deletions";
export const WALL_DELTA_WINDOW_LIMIT = 250;
export const DELETION_FEED_PAGE_LIMIT = 250;
export const DELETION_FEED_MAX_PAGES = 8;
export const DELETION_CURSOR_STORAGE_KEY = "pubwall_deletion_cursor_v1";
const OWNER_DELETION_BATCH_SIZE = 6;
const MAX_CONFIRMED_DELETED_CACHE = 4000;
const ALLOWED_DELETION_REASONS = new Set(["undo", "owner_delete", "mod_delete", "account_delete"]);

export function cursorFromMillis(ms) {
  const safeMs = Math.max(0, Math.floor(Number(ms) || 0));
  return {
    sec: Math.floor(safeMs / 1000),
    ns: (safeMs % 1000) * 1000000
  };
}

export function cursorFromTimestamp(ts) {
  if (!ts) return null;
  if (typeof ts.seconds === "number" && Number.isFinite(ts.seconds)) {
    const ns = typeof ts.nanoseconds === "number" && Number.isFinite(ts.nanoseconds) ? ts.nanoseconds : 0;
    return { sec: Math.max(0, Math.floor(ts.seconds)), ns: Math.max(0, Math.floor(ns)) };
  }
  if (typeof ts.toMillis === "function") {
    const ms = ts.toMillis();
    return Number.isFinite(ms) && ms > 0 ? cursorFromMillis(ms) : null;
  }
  if (typeof ts === "number" && Number.isFinite(ts) && ts > 0) {
    return cursorFromMillis(ts);
  }
  return null;
}

export function compareCursors(a, b) {
  if (!a && !b) return 0;
  if (!a) return -1;
  if (!b) return 1;
  if (a.sec !== b.sec) return a.sec - b.sec;
  return a.ns - b.ns;
}

const INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
function generateInviteCode(len = 8) {
  let out = "";
  const arr = new Uint32Array(len);
  if (globalThis.crypto?.getRandomValues) {
    globalThis.crypto.getRandomValues(arr);
  } else {
    for (let i = 0; i < len; i++) arr[i] = Math.floor(Math.random() * 0xffffffff);
  }
  for (let i = 0; i < len; i++) {
    out += INVITE_ALPHABET[arr[i] % INVITE_ALPHABET.length];
  }
  return out;
}

function sanitizeStudioName(raw) {
  const clean = String(raw || "").trim().replace(/\s+/g, " ").slice(0, 48);
  return clean || "My Studio";
}

async function matchesBootstrapAdminEmail(email) {
  if (!email || !globalThis.crypto?.subtle) return false;
  try {
    const bytes = new TextEncoder().encode(String(email).trim().toLowerCase());
    const digest = await globalThis.crypto.subtle.digest("SHA-256", bytes);
    const hex = Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, "0"))
      .join("");
    return hex === BOOTSTRAP_ADMIN_EMAIL_SHA256;
  } catch {
    return false;
  }
}

export function detectInAppBrowser(uaOverride) {
  const ua = String(
    uaOverride !== undefined ? uaOverride : (typeof navigator !== "undefined" ? navigator.userAgent : "")
  );
  if (!ua) return { isInApp: false, appName: "" };
  const rules = [
    [/Instagram/i, "Instagram"],
    [/FBAN|FBAV|FB_IAB/i, "Facebook"],
    [/BytedanceWebview|TikTok|musical_ly/i, "TikTok"],
    [/Reddit/i, "Reddit"],
    [/Barcelona/i, "Threads"],
    [/LinkedInApp/i, "LinkedIn"],
    [/Snapchat/i, "Snapchat"],
    [/\bLine\//i, "LINE"],
    [/MicroMessenger/i, "WeChat"],
    [/Twitter/i, "X / Twitter"],
    [/Pinterest/i, "Pinterest"],
    [/; wv\)/i, "an in-app browser"]
  ];
  for (const [pattern, name] of rules) {
    if (pattern.test(ua)) return { isInApp: true, appName: name };
  }
  return { isInApp: false, appName: "" };
}

export function formatFriendlyAuthError(err) {
  const code = String(err?.code || "").toLowerCase();
  switch (code) {
    case "auth/operation-not-allowed":
      return "PubWall email accounts aren't enabled on this server yet. Please continue with Google for now.";
    case "auth/invalid-credential":
    case "auth/wrong-password":
    case "auth/user-not-found":
      return "Incorrect email or password. Double-check your details or reset your password.";
    case "auth/email-already-in-use":
      return "An account already exists for that email. Try signing in instead, or continue with Google.";
    case "auth/weak-password":
      return "Please choose a password with at least 6 characters.";
    case "auth/invalid-email":
      return "Please enter a valid email address.";
    case "auth/too-many-requests":
      return "Too many sign-in attempts. Please wait a minute and try again.";
    case "auth/network-request-failed":
      return "Network error — check your connection and try again.";
    case "auth/popup-blocked":
      return "Your browser blocked the sign-in window. Redirecting to sign in…";
    case "auth/popup-closed-by-user":
    case "auth/cancelled-popup-request":
      return "";
    case "auth/disallowed-useragent":
      return "Google Sign-In is blocked inside this in-app browser. Sign in with a PubWall email below, or open pubwall.art in Safari or Chrome.";
    case "auth/requires-recent-login":
      return "For your security, please re-confirm your sign-in before deleting your account.";
    case "auth/account-exists-with-different-credential":
      return "An account with this email already exists using a different sign-in method. Try signing in with Google or your PubWall email.";
    case "auth/credential-already-in-use":
      return "That sign-in method is already linked to a different PubWall account.";
    case "auth/provider-already-linked":
      return "That sign-in method is already connected to your account.";
    default:
      return err?.message || "Sign-in failed. Please try again.";
  }
}

export class CloudWallBridge {
  constructor() {
    this.configured = isFirebaseWebConfigured();
    this.initialized = false;
    this.auth = null;
    this.db = null;
    this.sdk = null;
    this.unsubProfile = null;
    this.unsubWall = null;
    this.unsubWallDeletions = null;
    this.wallSubGeneration = 0;
    this.wallForUid = null;
    this.wallOnStrokes = null;
    this.wallOnError = null;
    this._deletionCursor = this._loadPersistedDeletionCursor();
    this._confirmedDeletedIds = new Set();
    this.unsubSector = null;
    this.activeSectorKey = null;
    this.unsubBookmarks = null;
    this.unsubAdmires = null;
    this.admiresOnData = null;
    this.admiresOnError = null;
    this.unsubStaffRole = null;
    this.unsubAllReports = null;
    this.unsubAllUsers = null;
    this.unsubStaffMembers = null;
    this.unsubMyStudios = null;
    this.unsubAllStudios = null;
    this.unsubStudioStrokes = null;
    this.studioSubGeneration = 0;
    this.unsubStudioBookmarks = null;
    this._pointsPRejectedByRules = false;
    this.stats = {
      reads: 0,
      writes: 0,
      snapshots: 0,
      pendingOps: 0,
      abortedFetches: 0,
      deletionsApplied: 0
    };
  }

  getStats() {
    let listeners = 0;
    if (this.unsubProfile) listeners += 1;
    if (this.unsubWall) listeners += 1;
    if (this.unsubWallDeletions) listeners += 1;
    if (this.unsubSector) listeners += 1;
    if (this.unsubBookmarks) listeners += 1;
    if (this.unsubAdmires) listeners += 1;
    if (this.unsubStaffRole) listeners += 1;
    if (this.unsubAllReports) listeners += 1;
    if (this.unsubAllUsers) listeners += 1;
    if (this.unsubStaffMembers) listeners += 1;
    if (this.unsubMyStudios) listeners += 1;
    if (this.unsubAllStudios) listeners += 1;
    if (this.unsubStudioStrokes) listeners += 1;
    if (this.unsubStudioBookmarks) listeners += 1;
    return {
      ...this.stats,
      listeners
    };
  }

  async init(onAuthStateChange, onRedirectError) {
    if (!this.configured) return false;
    if (this.initialized) return true;

    const [appMod, authMod, fsMod] = await Promise.all([
      import(`https://www.gstatic.com/firebasejs/${FB_VERSION}/firebase-app.js`),
      import(`https://www.gstatic.com/firebasejs/${FB_VERSION}/firebase-auth.js`),
      import(`https://www.gstatic.com/firebasejs/${FB_VERSION}/firebase-firestore.js`)
    ]);

    const app = appMod.initializeApp({
      apiKey: FIREBASE_WEB_CONFIG.apiKey,
      authDomain: FIREBASE_WEB_CONFIG.authDomain,
      projectId: FIREBASE_WEB_CONFIG.projectId,
      storageBucket: FIREBASE_WEB_CONFIG.storageBucket,
      messagingSenderId: FIREBASE_WEB_CONFIG.messagingSenderId,
      appId: FIREBASE_WEB_CONFIG.appId
    });

    this.auth = authMod.getAuth(app);
    try {
      this.db = fsMod.initializeFirestore(
        app,
        {
          localCache: fsMod.persistentLocalCache({
            tabManager: fsMod.persistentMultipleTabManager()
          })
        },
        FIREBASE_WEB_CONFIG.databaseId
      );
    } catch {
      this.db = fsMod.getFirestore(app, FIREBASE_WEB_CONFIG.databaseId);
    }
    this.sdk = { ...authMod, ...fsMod };
    this.initialized = true;

    authMod.onAuthStateChanged(this.auth, (user) => {
      onAuthStateChange(user);
    });

    // Complete any pending signInWithRedirect / linkWithRedirect flow (e.g. mobile Safari or popup-blocked browsers)
    authMod.getRedirectResult(this.auth).then(async (result) => {
      if (result?.user) {
        try { await result.user.reload(); } catch {}
        onAuthStateChange(result.user);
      }
    }).catch((err) => {
      if (typeof onRedirectError === "function") {
        onRedirectError(err);
      }
    });
    return true;
  }

  _requireReady() {
    if (!this.configured || !this.initialized) {
      throw new Error(
        "Add your Firebase Web App apiKey & appId in docs/firebase-web-config.js to enable live cloud sync."
      );
    }
  }

  isEmailPasswordUser(user = this.auth?.currentUser) {
    return Boolean((user?.providerData || []).some((p) => p?.providerId === "password"));
  }

  isGoogleUser(user = this.auth?.currentUser) {
    return Boolean((user?.providerData || []).some((p) => p?.providerId === "google.com"));
  }

  async signInWithGoogle({ allowRedirectFallback = true } = {}) {
    this._requireReady();
    const provider = new this.sdk.GoogleAuthProvider();
    provider.setCustomParameters({ prompt: "select_account" });
    try {
      return await this.sdk.signInWithPopup(this.auth, provider);
    } catch (err) {
      const code = String(err?.code || "");
      const shouldRedirect =
        allowRedirectFallback &&
        (code === "auth/popup-blocked" || code === "auth/operation-not-supported-in-this-environment");
      if (shouldRedirect) {
        await this.sdk.signInWithRedirect(this.auth, provider);
        return { redirected: true };
      }
      throw err;
    }
  }

  async signInWithEmail(email, password) {
    this._requireReady();
    const cleanEmail = String(email || "").trim();
    const cleanPass = String(password || "");
    if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      const e = new Error("Please enter a valid email address.");
      e.code = "auth/invalid-email";
      throw e;
    }
    if (!cleanPass) {
      const e = new Error("Please enter your password.");
      e.code = "auth/wrong-password";
      throw e;
    }
    return this.sdk.signInWithEmailAndPassword(this.auth, cleanEmail, cleanPass);
  }

  async signUpWithEmail(email, password, artistName = "") {
    this._requireReady();
    const cleanEmail = String(email || "").trim();
    const cleanPass = String(password || "");
    if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      const e = new Error("Please enter a valid email address.");
      e.code = "auth/invalid-email";
      throw e;
    }
    if (cleanPass.length < 6) {
      const e = new Error("Please choose a password with at least 6 characters.");
      e.code = "auth/weak-password";
      throw e;
    }
    const cred = await this.sdk.createUserWithEmailAndPassword(this.auth, cleanEmail, cleanPass);
    const chosenName = sanitizeCustomArtistName(artistName, "");
    if (chosenName && cred?.user) {
      try {
        await this.sdk.updateProfile(cred.user, { displayName: chosenName });
      } catch {
        // Non-fatal; ensureProfile still sets a valid artistName
      }
    }
    if (cred?.user) {
      try {
        await this.sdk.sendEmailVerification(cred.user);
      } catch {
        // Best-effort verification email
      }
    }
    return cred;
  }

  async sendPasswordReset(email) {
    this._requireReady();
    const cleanEmail = String(email || "").trim();
    if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      const e = new Error("Please enter a valid email address.");
      e.code = "auth/invalid-email";
      throw e;
    }
    await this.sdk.sendPasswordResetEmail(this.auth, cleanEmail);
  }

  async resendVerificationEmail() {
    this._requireReady();
    const user = this.auth?.currentUser;
    if (!user) throw new Error("Sign in first to verify your email.");
    await this.sdk.sendEmailVerification(user);
  }

  async linkGoogleAccount({ allowRedirectFallback = true } = {}) {
    this._requireReady();
    const user = this.auth?.currentUser;
    if (!user) throw new Error("Sign in first to link Google.");
    const provider = new this.sdk.GoogleAuthProvider();
    provider.setCustomParameters({ prompt: "select_account" });
    try {
      const result = await this.sdk.linkWithPopup(user, provider);
      try { await user.reload(); } catch {}
      return result;
    } catch (err) {
      const code = String(err?.code || "");
      const shouldRedirect =
        allowRedirectFallback &&
        (code === "auth/popup-blocked" || code === "auth/operation-not-supported-in-this-environment");
      if (shouldRedirect) {
        await this.sdk.linkWithRedirect(user, provider);
        return { redirected: true };
      }
      throw err;
    }
  }

  async linkEmailPasswordAccount(email, password) {
    this._requireReady();
    const user = this.auth?.currentUser;
    if (!user) throw new Error("Sign in first to add a PubWall password.");
    const cleanEmail = String(email || user.email || "").trim();
    const cleanPass = String(password || "");
    if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      const e = new Error("Please enter a valid email address.");
      e.code = "auth/invalid-email";
      throw e;
    }
    if (cleanPass.length < 6) {
      const e = new Error("Please choose a password with at least 6 characters.");
      e.code = "auth/weak-password";
      throw e;
    }
    const cred = this.sdk.EmailAuthProvider.credential(cleanEmail, cleanPass);
    const result = await this.sdk.linkWithCredential(user, cred);
    try { await user.reload(); } catch {}
    if (user && !user.emailVerified) {
      try { await this.sdk.sendEmailVerification(user); } catch {}
    }
    return result;
  }

  async signOut() {
    this.detachListeners();
    if (this.auth) {
      await this.sdk.signOut(this.auth);
    }
  }

  detachSectorListener() {
    if (this.unsubSector) { this.unsubSector(); this.unsubSector = null; }
    this.activeSectorKey = null;
  }

  detachWallListener() {
    this.wallSubGeneration += 1;
    if (this.unsubWall) { this.unsubWall(); this.unsubWall = null; }
    if (this.unsubWallDeletions) { this.unsubWallDeletions(); this.unsubWallDeletions = null; }
    this.detachSectorListener();
  }

  detachAdmiresListener() {
    if (this.unsubAdmires) { this.unsubAdmires(); this.unsubAdmires = null; }
  }

  detachStaffListeners() {
    if (this.unsubAllReports) { this.unsubAllReports(); this.unsubAllReports = null; }
    if (this.unsubAllUsers) { this.unsubAllUsers(); this.unsubAllUsers = null; }
    if (this.unsubStaffMembers) { this.unsubStaffMembers(); this.unsubStaffMembers = null; }
    if (this.unsubAllStudios) { this.unsubAllStudios(); this.unsubAllStudios = null; }
  }

  detachStudioStrokesListener() {
    this.studioSubGeneration += 1;
    if (this.unsubStudioStrokes) { this.unsubStudioStrokes(); this.unsubStudioStrokes = null; }
  }

  detachStudioBookmarksListener() {
    if (this.unsubStudioBookmarks) { this.unsubStudioBookmarks(); this.unsubStudioBookmarks = null; }
  }

  detachStudioListeners() {
    this.detachStudioStrokesListener();
    this.detachStudioBookmarksListener();
  }

  detachUserListeners() {
    if (this.unsubProfile) { this.unsubProfile(); this.unsubProfile = null; }
    if (this.unsubBookmarks) { this.unsubBookmarks(); this.unsubBookmarks = null; }
    if (this.unsubStaffRole) { this.unsubStaffRole(); this.unsubStaffRole = null; }
    if (this.unsubMyStudios) { this.unsubMyStudios(); this.unsubMyStudios = null; }
    this.detachStudioListeners();
    this.detachStaffListeners();
  }

  detachListeners() {
    this.detachUserListeners();
    this.detachWallListener();
    this.detachAdmiresListener();
  }

  async ensureProfile(user) {
    const ref = this.sdk.doc(this.db, "users", user.uid);
    const snap = await this.sdk.getDoc(ref);
    if (!snap.exists()) {
      const displayName = formatPublicArtistName(user.displayName || "Wall Artist");
      await this.sdk.setDoc(ref, {
        userId: user.uid,
        artistName: displayName,
        totalStrokes: 0,
        activeDays: 0,
        currentStreak: 0,
        longestStreak: 0,
        lastActiveDay: "",
        hourBucket: Math.floor(Date.now() / 3600000),
        strokesThisHour: 0,
        selectedTool: "graphite_pencil",
        selectedColor: ATELIER_PIGMENTS[0].argb,
        lastViewportX: 0,
        lastViewportY: 0,
        lastViewportZoom: 1,
        blockedUserIds: [],
        guidelinesAccepted: false,
        createdAt: this.sdk.serverTimestamp(),
        updatedAt: this.sdk.serverTimestamp()
      });
    } else {
      const existingData = snap.data() || {};
      const maskedName = maskRawGoogleNameIfUnchanged(
        existingData.artistName,
        user.displayName,
        "Wall Artist"
      );
      if (existingData.artistName !== maskedName) {
        try {
          await this.sdk.updateDoc(ref, {
            artistName: maskedName,
            updatedAt: this.sdk.serverTimestamp()
          });
        } catch {
          // Best-effort migration of legacy raw Google profile name
        }
      }
    }
  }

  subscribeProfile(uid, onProfile, onError) {
    if (!this.configured || !this.initialized) return;
    if (this.unsubProfile) { this.unsubProfile(); this.unsubProfile = null; }
    const rawGoogleName = this.auth?.currentUser?.displayName || "";
    const userRef = this.sdk.doc(this.db, "users", uid);
    this.unsubProfile = this.sdk.onSnapshot(
      userRef,
      (snap) => {
        if (snap.exists()) {
          const data = snap.data() || {};
          onProfile({
            id: snap.id,
            ...data,
            artistName: maskRawGoogleNameIfUnchanged(data.artistName, rawGoogleName, "Wall Artist")
          });
        }
      },
      (err) => { if (onError) onError(err); }
    );
  }

  subscribeBookmarks(uid, onBookmarks, onError) {
    if (!this.configured || !this.initialized) return;
    if (this.unsubBookmarks) { this.unsubBookmarks(); this.unsubBookmarks = null; }
    const bmQuery = this.sdk.query(
      this.sdk.collection(this.db, "users", uid, "bookmarks"),
      this.sdk.orderBy("createdAt", "desc"),
      this.sdk.limit(30)
    );
    this.unsubBookmarks = this.sdk.onSnapshot(
      bmQuery,
      (qs) => {
        const list = [];
        qs.forEach((docSnap) => {
          const d = docSnap.data() || {};
          list.push({
            id: docSnap.id,
            label: String(d.label || "Pinned Spot"),
            x: Number(d.x || 0),
            y: Number(d.y || 0),
            zoom: Number(d.zoom || 1),
            chunkId: String(d.chunkId || chunkIdFor(Number(d.x || 0), Number(d.y || 0)))
          });
        });
        onBookmarks(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  async addBookmark(uid, label, x, y, zoom) {
    const cleanLabel = String(label || "").trim().replace(/\s+/g, " ").slice(0, 32) || "Pinned Spot";
    const id = `bm_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`;
    const clampedX = Math.max(-999000, Math.min(999000, Number(x) || 0));
    const clampedY = Math.max(-999000, Math.min(999000, Number(y) || 0));
    const clampedZ = Math.max(0.15, Math.min(8, Number(zoom) || 1));
    const ref = this.sdk.doc(this.db, "users", uid, "bookmarks", id);
    await this.sdk.setDoc(ref, {
      label: cleanLabel,
      x: clampedX,
      y: clampedY,
      zoom: clampedZ,
      chunkId: chunkIdFor(clampedX, clampedY),
      createdAt: this.sdk.serverTimestamp()
    });
    return id;
  }

  async deleteBookmark(uid, bookmarkId) {
    const ref = this.sdk.doc(this.db, "users", uid, "bookmarks", bookmarkId);
    await this.sdk.deleteDoc(ref);
  }

  async updateBookmarkLabel(uid, bookmarkId, label) {
    const cleanLabel = String(label || "").trim().replace(/\s+/g, " ").slice(0, 32);
    if (!cleanLabel) throw new Error("Spot name cannot be empty.");
    const ref = this.sdk.doc(this.db, "users", uid, "bookmarks", bookmarkId);
    try {
      await this.sdk.updateDoc(ref, { label: cleanLabel });
    } catch (err) {
      const code = String(err?.code || "");
      const msg = String(err?.message || "").toLowerCase();
      if (code !== "permission-denied" && !msg.includes("permission")) throw err;
      const snap = await this.sdk.getDoc(ref);
      if (!snap.exists()) throw new Error("Pinned spot no longer exists.");
      const d = snap.data() || {};
      const clampedX = Math.max(-999000, Math.min(999000, Number(d.x) || 0));
      const clampedY = Math.max(-999000, Math.min(999000, Number(d.y) || 0));
      const clampedZ = Math.max(0.15, Math.min(8, Number(d.zoom) || 1));
      const payload = {
        label: cleanLabel,
        x: clampedX,
        y: clampedY,
        zoom: clampedZ,
        chunkId: String(d.chunkId || chunkIdFor(clampedX, clampedY)),
        createdAt: d.createdAt || this.sdk.serverTimestamp()
      };
      await this.sdk.deleteDoc(ref);
      await this.sdk.setDoc(ref, payload);
    }
  }

  _loadPersistedDeletionCursor() {
    try {
      if (typeof localStorage === "undefined") return null;
      const raw = localStorage.getItem(DELETION_CURSOR_STORAGE_KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      const sec = Number(parsed?.sec);
      const ns = Number(parsed?.ns || 0);
      if (!Number.isFinite(sec) || sec <= 0) return null;
      return { sec: Math.floor(sec), ns: Number.isFinite(ns) && ns >= 0 ? Math.floor(ns) : 0 };
    } catch {
      return null;
    }
  }

  _savePersistedDeletionCursor(cursor) {
    if (!cursor || !Number.isFinite(cursor.sec) || cursor.sec <= 0) return;
    try {
      if (typeof localStorage !== "undefined") {
        localStorage.setItem(DELETION_CURSOR_STORAGE_KEY, JSON.stringify({ sec: cursor.sec, ns: cursor.ns || 0 }));
      }
    } catch {
      // Ignore storage errors (private browsing / quota)
    }
  }

  _advanceDeletionCursor(nextCursor) {
    if (!nextCursor || nextCursor.sec <= 0) return;
    if (compareCursors(nextCursor, this._deletionCursor) > 0) {
      this._deletionCursor = { sec: nextCursor.sec, ns: nextCursor.ns || 0 };
      this._savePersistedDeletionCursor(this._deletionCursor);
    }
  }

  _resolveDeletionCursor(fallbackSinceMs = 0, options = null) {
    const advanceToFallback = Boolean(options?.advanceToFallback);
    const validSince = Number.isFinite(Number(fallbackSinceMs)) && Number(fallbackSinceMs) > 0
      ? Number(fallbackSinceMs)
      : 0;
    const fallbackCursor = validSince > 0 ? cursorFromMillis(Math.max(0, validSince - 5000)) : null;
    if (advanceToFallback && fallbackCursor) {
      this._advanceDeletionCursor(fallbackCursor);
    }
    if (this._deletionCursor && this._deletionCursor.sec > 0) {
      return this._deletionCursor;
    }
    if (fallbackCursor) return fallbackCursor;
    return cursorFromMillis(Math.max(0, Date.now() - 5000));
  }

  _timestampFromCursor(cursor) {
    if (!cursor || !Number.isFinite(cursor.sec) || cursor.sec <= 0) {
      return this.sdk.Timestamp.fromMillis(0);
    }
    if (typeof this.sdk.Timestamp === "function") {
      try {
        return new this.sdk.Timestamp(cursor.sec, cursor.ns || 0);
      } catch {
        // Fallback below
      }
    }
    return this.sdk.Timestamp.fromMillis(cursor.sec * 1000 + Math.floor((cursor.ns || 0) / 1000000));
  }

  _recordConfirmedDeletedId(strokeId) {
    if (!strokeId) return;
    if (this._confirmedDeletedIds.has(strokeId)) return;
    this._confirmedDeletedIds.add(strokeId);
    while (this._confirmedDeletedIds.size > MAX_CONFIRMED_DELETED_CACHE) {
      const oldest = this._confirmedDeletedIds.values().next().value;
      if (oldest === undefined) break;
      this._confirmedDeletedIds.delete(oldest);
    }
  }

  _deletionDocRef(strokeId) {
    return this.sdk.doc(this.db, WALL_DELETIONS_COLLECTION, strokeId);
  }

  _buildDeletionRecord(strokeId, deletedByUid, reason = "owner_delete") {
    const safeReason = ALLOWED_DELETION_REASONS.has(reason) ? reason : "owner_delete";
    return {
      strokeId,
      deletedBy: deletedByUid,
      reason: safeReason,
      deletedAt: this.sdk.serverTimestamp()
    };
  }

  /**
   * Bounded, resumable catch-up reader for /wall_stroke_deletions.
   * Pages forward strictly after `startCursor` ordered by `deletedAt` ASC (single-field index).
   */
  async _fetchDeletionPages(startCursor, options = null) {
    const isCancelled = typeof options?.isCancelled === "function" ? options.isCancelled : null;
    const onPage = typeof options?.onPage === "function" ? options.onPage : null;
    if (!this.configured || !this.initialized) {
      return { removedIds: [], maxCursor: startCursor };
    }
    const allRemoved = [];
    let maxCursor = startCursor;
    let pageCursorDoc = null;
    const startTs = this._timestampFromCursor(startCursor);

    for (let page = 0; page < DELETION_FEED_MAX_PAGES; page++) {
      if (isCancelled && isCancelled()) break;
      const constraints = [
        this.sdk.where("deletedAt", ">", startTs),
        this.sdk.orderBy("deletedAt", "asc")
      ];
      if (pageCursorDoc) {
        constraints.push(this.sdk.startAfter(pageCursorDoc));
      }
      constraints.push(this.sdk.limit(DELETION_FEED_PAGE_LIMIT));
      const q = this.sdk.query(this.sdk.collection(this.db, WALL_DELETIONS_COLLECTION), ...constraints);
      const qs = await this.sdk.getDocs(q);
      if (isCancelled && isCancelled()) break;
      const docs = qs.docs || [];
      this.stats.reads += Math.max(1, docs.length);

      const pageRemoved = [];
      let pageMaxCursor = maxCursor;
      for (const docSnap of docs) {
        const data = docSnap.data() || {};
        const strokeId = String(data.strokeId || docSnap.id || "").trim();
        const tsCursor = cursorFromTimestamp(data.deletedAt);
        if (tsCursor && compareCursors(tsCursor, pageMaxCursor) > 0) {
          pageMaxCursor = tsCursor;
        }
        if (strokeId && !this._confirmedDeletedIds.has(strokeId)) {
          this._recordConfirmedDeletedId(strokeId);
          pageRemoved.push(strokeId);
          allRemoved.push(strokeId);
        }
      }

      if (pageMaxCursor && compareCursors(pageMaxCursor, maxCursor) > 0) {
        maxCursor = pageMaxCursor;
        this._advanceDeletionCursor(maxCursor);
      }
      if (pageRemoved.length > 0) {
        this.stats.deletionsApplied += pageRemoved.length;
        if (onPage) onPage(pageRemoved);
      }
      if (docs.length < DELETION_FEED_PAGE_LIMIT) break;
      pageCursorDoc = docs[docs.length - 1];
    }

    return { removedIds: allRemoved, maxCursor };
  }

  async fetchWallDeletionsOnce(sinceMs = 0) {
    if (!this.configured || !this.initialized) return [];
    try {
      const startCursor = this._resolveDeletionCursor(sinceMs);
      const { removedIds } = await this._fetchDeletionPages(startCursor);
      return removedIds;
    } catch {
      // Do not fail wall delta reads if tombstone collection rules are temporarily unavailable
      return [];
    }
  }

  _startWallDeletionSync(gen, fallbackSinceMs = 0, options = null) {
    const advanceToFallback = Boolean(options?.advanceToFallback);
    if (!this.configured || !this.initialized) return;
    if (gen !== this.wallSubGeneration) return;
    if (this.unsubWallDeletions) {
      this.unsubWallDeletions();
      this.unsubWallDeletions = null;
    }

    const startCursor = this._resolveDeletionCursor(fallbackSinceMs, { advanceToFallback });
    // Reserve listener handle while bounded catch-up pages run
    this.unsubWallDeletions = () => {};

    const attachTailListener = (tailCursor) => {
      if (gen !== this.wallSubGeneration) return;
      const tailTs = this._timestampFromCursor(tailCursor);
      const deletionQuery = this.sdk.query(
        this.sdk.collection(this.db, WALL_DELETIONS_COLLECTION),
        this.sdk.where("deletedAt", ">", tailTs),
        this.sdk.orderBy("deletedAt", "asc"),
        this.sdk.limit(DELETION_FEED_PAGE_LIMIT)
      );
      this.unsubWallDeletions = this.sdk.onSnapshot(
        deletionQuery,
        (qs) => {
          if (gen !== this.wallSubGeneration) return;
          this.stats.snapshots += 1;
          const removedIds = [];
          let batchMaxCursor = null;
          let changedCount = 0;

          if (typeof qs.docChanges === "function") {
            for (const change of qs.docChanges()) {
              if (change.type !== "added" && change.type !== "modified") continue;
              changedCount += 1;
              const docSnap = change.doc;
              if (!docSnap) continue;
              const data = docSnap.data() || {};
              const strokeId = String(data.strokeId || docSnap.id || "").trim();
              const tsCursor = cursorFromTimestamp(data.deletedAt);
              if (tsCursor && compareCursors(tsCursor, batchMaxCursor) > 0) {
                batchMaxCursor = tsCursor;
              }
              if (strokeId && !this._confirmedDeletedIds.has(strokeId)) {
                this._recordConfirmedDeletedId(strokeId);
                removedIds.push(strokeId);
              }
            }
          } else if (qs.docs) {
            for (const docSnap of qs.docs) {
              changedCount += 1;
              const data = docSnap.data() || {};
              const strokeId = String(data.strokeId || docSnap.id || "").trim();
              const tsCursor = cursorFromTimestamp(data.deletedAt);
              if (tsCursor && compareCursors(tsCursor, batchMaxCursor) > 0) {
                batchMaxCursor = tsCursor;
              }
              if (strokeId && !this._confirmedDeletedIds.has(strokeId)) {
                this._recordConfirmedDeletedId(strokeId);
                removedIds.push(strokeId);
              }
            }
          }

          this.stats.reads += changedCount;
          if (batchMaxCursor) {
            this._advanceDeletionCursor(batchMaxCursor);
          }
          if (removedIds.length > 0 && this.wallOnStrokes) {
            this.stats.deletionsApplied += removedIds.length;
            this.wallOnStrokes({ addedOrModified: [], removedIds, isBootstrap: false });
          }

          // Bounded rollover: if >= 250 tombstones accumulate in one live session,
          // advance the window cursor and re-attach so later deletions are never clipped.
          if (
            qs.docs &&
            qs.docs.length >= DELETION_FEED_PAGE_LIMIT &&
            batchMaxCursor &&
            compareCursors(batchMaxCursor, tailCursor) > 0
          ) {
            if (this.unsubWallDeletions) {
              this.unsubWallDeletions();
              this.unsubWallDeletions = null;
            }
            this._startWallDeletionSync(gen, 0);
          }
        },
        () => {
          if (gen !== this.wallSubGeneration) return;
          this.unsubWallDeletions = null;
        }
      );
    };

    this._fetchDeletionPages(startCursor, {
      isCancelled: () => gen !== this.wallSubGeneration,
      onPage: (removedIds) => {
        if (gen !== this.wallSubGeneration) return;
        if (this.wallOnStrokes && removedIds.length > 0) {
          this.wallOnStrokes({ addedOrModified: [], removedIds, isBootstrap: false });
        }
      }
    })
      .then(({ maxCursor }) => {
        if (gen !== this.wallSubGeneration) return;
        const tailCursor = maxCursor && compareCursors(maxCursor, startCursor) > 0 ? maxCursor : startCursor;
        attachTailListener(tailCursor);
      })
      .catch(() => {
        if (gen !== this.wallSubGeneration) return;
        this.unsubWallDeletions = null;
      });
  }

  /**
   * Ultra-low-read delta wall subscription:
   * - Streams newest public strokes with `createdAt > sinceMs - 5s` (limit 250), applying ONLY
   *   `added` and `modified` docChanges and NEVER treating rolling-window `removed` events as deletions.
   * - Runs a companion bounded, resumable deletion feed on `/wall_stroke_deletions` so confirmed
   *   deletions (including historical moderator deletes outside the 250-stroke window) sync cleanly.
   * - When `sinceMs <= 0` (cold first visit), runs ONE bootstrap `getDocs` before attaching listeners.
   */
  subscribeWallDelta(sinceMs, forUid, onDelta, onError) {
    if (!this.configured || !this.initialized) return;
    this.wallForUid = forUid || null;
    this.wallOnStrokes = onDelta;
    this.wallOnError = onError;
    // Reuse existing live delta listener across sign-in/sign-out without re-reading
    if (this.unsubWall) return;

    const gen = ++this.wallSubGeneration;
    const backfillDeltaGap = async (cutoffTs, initialCursorDoc) => {
      let cursor = initialCursorDoc;
      const maxBackfillPages = 12; // Up to 3,000 catch-up strokes max
      for (let page = 0; page < maxBackfillPages; page++) {
        if (!cursor || gen !== this.wallSubGeneration || !this.unsubWall) return;
        try {
          const nextQuery = this.sdk.query(
            this.sdk.collection(this.db, "wall_strokes"),
            this.sdk.where("visibility", "==", "public"),
            this.sdk.where("createdAt", ">", cutoffTs),
            this.sdk.orderBy("createdAt", "desc"),
            this.sdk.startAfter(cursor),
            this.sdk.limit(WALL_DELTA_WINDOW_LIMIT)
          );
          const pageSnap = await this.sdk.getDocs(nextQuery);
          if (gen !== this.wallSubGeneration) return;
          this.stats.reads += Math.max(1, pageSnap.docs ? pageSnap.docs.length : 0);
          const batch = this._mapStrokeSnapshot(pageSnap, this.wallForUid);
          if (batch.length > 0 && this.wallOnStrokes) {
            this.wallOnStrokes({ addedOrModified: batch, removedIds: [], isBootstrap: false });
          }
          if (pageSnap.docs.length < WALL_DELTA_WINDOW_LIMIT) return;
          cursor = pageSnap.docs[pageSnap.docs.length - 1];
        } catch (err) {
          if (gen !== this.wallSubGeneration) return;
          if (this.wallOnError) this.wallOnError(err);
          return;
        }
      }
    };

    const attachDeltaListener = (watermarkMs) => {
      if (gen !== this.wallSubGeneration) return;
      const safeSince = Math.max(0, Number(watermarkMs || 0) - 5000);
      const cutoffTs = this.sdk.Timestamp.fromMillis(safeSince);
      const deltaQuery = this.sdk.query(
        this.sdk.collection(this.db, "wall_strokes"),
        this.sdk.where("visibility", "==", "public"),
        this.sdk.where("createdAt", ">", cutoffTs),
        this.sdk.orderBy("createdAt", "desc"),
        this.sdk.limit(WALL_DELTA_WINDOW_LIMIT)
      );
      let didCheckBackfill = false;
      this.unsubWall = this.sdk.onSnapshot(
        deltaQuery,
        (qs) => {
          if (gen !== this.wallSubGeneration) return;
          this.stats.snapshots += 1;
          const addedOrModified = this._mapStrokeChanges(qs, this.wallForUid);
          const isInitialSnapshot = !didCheckBackfill;
          if ((addedOrModified.length > 0 || isInitialSnapshot) && this.wallOnStrokes) {
            // Rolling-window `removed` events from limit(250) only indicate window eviction,
            // NOT stroke deletion. Confirmed deletions arrive via /wall_stroke_deletions.
            this.wallOnStrokes({ addedOrModified, removedIds: [], isBootstrap: false });
          }
          if (!didCheckBackfill) {
            didCheckBackfill = true;
            if (qs.docs && qs.docs.length >= WALL_DELTA_WINDOW_LIMIT) {
              const lastDoc = qs.docs[qs.docs.length - 1];
              backfillDeltaGap(cutoffTs, lastDoc);
            }
          }
        },
        (err) => {
          if (gen !== this.wallSubGeneration) return;
          this.unsubWall = null;
          if (this.wallOnError) this.wallOnError(err);
        }
      );
    };

    const validSince = Number.isFinite(Number(sinceMs)) && Number(sinceMs) > 0 ? Number(sinceMs) : 0;
    if (validSince > 0) {
      attachDeltaListener(validSince);
      this._startWallDeletionSync(gen, validSince);
      return;
    }

    // Reserve unsub handle while one-time bootstrap getDocs is in flight
    this.unsubWall = () => {};
    this.fetchPublicWallOnce(this.wallForUid, WALL_GLOBAL_LIMIT)
      .then((list) => {
        if (gen !== this.wallSubGeneration) return;
        this.unsubWall = null;
        if (this.wallOnStrokes) {
          this.wallOnStrokes({ addedOrModified: list, removedIds: [], isBootstrap: true });
        }
        let maxMs = 0;
        for (const s of list) {
          const ms = this._strokeTimestampMs(s);
          if (ms < Number.MAX_SAFE_INTEGER && ms > maxMs) maxMs = ms;
        }
        const nowMs = Date.now();
        attachDeltaListener(maxMs > 0 ? maxMs : nowMs);
        this._startWallDeletionSync(gen, nowMs, { advanceToFallback: true });
      })
      .catch((err) => {
        if (gen !== this.wallSubGeneration) return;
        this.unsubWall = null;
        if (this.wallOnError) this.wallOnError(err);
      });
  }

  async fetchPublicWallDeltaOnce(sinceMs = 0, forUid = null, limitCount = WALL_DELTA_WINDOW_LIMIT) {
    if (!this.configured || !this.initialized) return { strokes: [], removedIds: [], isBootstrap: false };
    const validSince = Number.isFinite(Number(sinceMs)) && Number(sinceMs) > 0 ? Number(sinceMs) : 0;
    if (validSince <= 0) {
      const all = await this.fetchPublicWallOnce(forUid, WALL_GLOBAL_LIMIT);
      this._advanceDeletionCursor(cursorFromMillis(Math.max(0, Date.now() - 5000)));
      return { strokes: all, removedIds: [], isBootstrap: true };
    }
    const removedIds = await this.fetchWallDeletionsOnce(validSince);
    const cutoffTs = this.sdk.Timestamp.fromMillis(Math.max(0, validSince - 5000));
    const allById = new Map();
    let cursor = null;
    const maxPages = 12; // Up to 3,000 catch-up strokes max
    for (let page = 0; page < maxPages; page++) {
      const constraints = [
        this.sdk.where("visibility", "==", "public"),
        this.sdk.where("createdAt", ">", cutoffTs),
        this.sdk.orderBy("createdAt", "desc")
      ];
      if (cursor) {
        constraints.push(this.sdk.startAfter(cursor));
      }
      constraints.push(this.sdk.limit(limitCount));
      const deltaQuery = this.sdk.query(this.sdk.collection(this.db, "wall_strokes"), ...constraints);
      const qs = await this.sdk.getDocs(deltaQuery);
      this.stats.reads += Math.max(1, qs.docs ? qs.docs.length : 0);
      const mapped = this._mapStrokeSnapshot(qs, forUid);
      for (const s of mapped) {
        if (s && s.id) allById.set(s.id, s);
      }
      if (!qs.docs || qs.docs.length < limitCount) break;
      cursor = qs.docs[qs.docs.length - 1];
    }
    const strokes = Array.from(allById.values()).sort(
      (a, b) => this._strokeTimestampMs(a) - this._strokeTimestampMs(b)
    );
    return { strokes, removedIds, isBootstrap: false };
  }

  async fetchPublicWallOnce(forUid = null, limitCount = WALL_GLOBAL_LIMIT) {
    if (!this.configured || !this.initialized) return [];
    const rawGoogleName = forUid ? (this.auth?.currentUser?.displayName || "") : "";
    const wallQuery = this.sdk.query(
      this.sdk.collection(this.db, "wall_strokes"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.orderBy("createdAt", "desc"),
      this.sdk.limit(limitCount)
    );
    const qs = await this.sdk.getDocs(wallQuery);
    this.stats.reads += Math.max(1, qs.docs ? qs.docs.length : 0);
    const list = [];
    qs.forEach((docSnap) => {
      if (this._confirmedDeletedIds.has(docSnap.id)) return;
      list.push(this._mapStrokeDoc(docSnap, forUid, rawGoogleName));
    });
    list.reverse();
    return list;
  }

  _strokeTimestampMs(stroke) {
    if (Number.isFinite(Number(stroke?.createdAtMs)) && Number(stroke.createdAtMs) > 0) {
      return Number(stroke.createdAtMs);
    }
    const ts = stroke?.createdAt;
    if (!ts) return Number.MAX_SAFE_INTEGER;
    if (typeof ts.toMillis === "function") return ts.toMillis();
    if (typeof ts.seconds === "number") return ts.seconds * 1000 + Math.floor((ts.nanoseconds || 0) / 1e6);
    if (typeof ts === "number") return ts;
    const parsed = Date.parse(String(ts));
    return Number.isFinite(parsed) ? parsed : 0;
  }

  _mapStrokeDoc(docSnap, forUid, rawGoogleName) {
    const data = docSnap.data() || {};
    const displayAuthor = forUid && data.userId === forUid
      ? maskRawGoogleNameIfUnchanged(data.authorName, rawGoogleName, "Wall Artist")
      : sanitizeCustomArtistName(data.authorName, "Wall Artist");
    return {
      id: docSnap.id,
      ...data,
      authorName: displayAuthor
    };
  }

  _mapStrokeChanges(qs, forUid) {
    const rawGoogleName = forUid ? (this.auth?.currentUser?.displayName || "") : "";
    const list = [];
    if (typeof qs.docChanges === "function") {
      const changes = qs.docChanges();
      for (const change of changes) {
        if (change.type !== "added" && change.type !== "modified") continue;
        const docSnap = change.doc;
        if (!docSnap || !docSnap.id || this._confirmedDeletedIds.has(docSnap.id)) continue;
        list.push(this._mapStrokeDoc(docSnap, forUid, rawGoogleName));
      }
      this.stats.reads += list.length;
    } else if (typeof qs.forEach === "function") {
      qs.forEach((docSnap) => {
        if (!docSnap || !docSnap.id || this._confirmedDeletedIds.has(docSnap.id)) return;
        list.push(this._mapStrokeDoc(docSnap, forUid, rawGoogleName));
      });
      this.stats.reads += list.length;
    }
    if (list.length > 1) {
      list.sort((a, b) => this._strokeTimestampMs(a) - this._strokeTimestampMs(b));
    }
    return list;
  }

  _mapStrokeSnapshot(qs, forUid) {
    const rawGoogleName = forUid ? (this.auth?.currentUser?.displayName || "") : "";
    const list = [];
    qs.forEach((docSnap) => {
      if (!docSnap || !docSnap.id || this._confirmedDeletedIds.has(docSnap.id)) return;
      list.push(this._mapStrokeDoc(docSnap, forUid, rawGoogleName));
    });
    if (list.length > 1) {
      list.sort((a, b) => this._strokeTimestampMs(a) - this._strokeTimestampMs(b));
    }
    return list;
  }

  /**
   * One-shot sector-chunked fetch (`visibility == "public"` AND `chunkId == chunkId`) so older
   * neighborhoods load on demand even after the global live stream exceeds WALL_GLOBAL_LIMIT strokes.
   */
  async fetchSectorStrokes(chunkId, forUid = null, limitCount = 250) {
    if (!this.configured || !this.initialized || !chunkId) return [];
    const sectorQuery = this.sdk.query(
      this.sdk.collection(this.db, "wall_strokes"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.where("chunkId", "==", chunkId),
      this.sdk.limit(limitCount)
    );
    this.stats.pendingOps += 1;
    try {
      const qs = await this.sdk.getDocs(sectorQuery);
      this.stats.reads += Math.max(1, qs.docs ? qs.docs.length : 0);
      return this._mapStrokeSnapshot(qs, forUid);
    } finally {
      this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
    }
  }

  /**
   * Live snapshot listener scoped to the active center sector (`visibility == "public"` AND
   * `chunkId == chunkId`), keeping real-time ink visible in deep or historic neighborhoods.
   */
  subscribeActiveSector(chunkId, forUid, onStrokes, onError) {
    if (!this.configured || !this.initialized || !chunkId) return;
    const key = `${chunkId}::${forUid || "anon"}`;
    if (this.activeSectorKey === key && this.unsubSector) return;
    this.detachSectorListener();
    this.activeSectorKey = key;
    const sectorQuery = this.sdk.query(
      this.sdk.collection(this.db, "wall_strokes"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.where("chunkId", "==", chunkId),
      this.sdk.limit(250)
    );
    this.unsubSector = this.sdk.onSnapshot(
      sectorQuery,
      (qs) => {
        onStrokes(this._mapStrokeSnapshot(qs, forUid));
      },
      (err) => { if (onError) onError(err); }
    );
  }

  /**
   * Scoped admire lookup for a single inspected public stroke (P2 optimization).
   * - Runs a server-side COUNT() aggregation scoped strictly to `strokeId` (1 Firestore read per 1,000 admires).
   * - When signed in and inspecting another artist's stroke, performs a 1-read point lookup on
   *   `wall_admires/{strokeId}__{uid}` to determine `admiredByMe`.
   * Total cost: 1 read (guest or own stroke) or 2 reads (signed-in inspecting another artist's stroke),
   * replacing the old 250-read global collection fetch and remaining accurate beyond 250 total admires.
   */
  async fetchStrokeAdmireSummary(strokeId, currentUid = null, strokeAuthorId = null) {
    const cleanStrokeId = String(strokeId || "").trim();
    if (!this.configured || !this.initialized || !cleanStrokeId || cleanStrokeId.startsWith("loc_")) {
      return { strokeId: cleanStrokeId, count: 0, admiredByMe: false };
    }
    const countQuery = this.sdk.query(
      this.sdk.collection(this.db, "wall_admires"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.where("strokeId", "==", cleanStrokeId)
    );
    const shouldCheckMine = Boolean(currentUid && strokeAuthorId !== currentUid);

    const countPromise = typeof this.sdk.getCountFromServer === "function"
      ? this.sdk.getCountFromServer(countQuery).then((snap) => {
          this.stats.reads += 1;
          return Math.max(0, Number(snap?.data?.().count || 0));
        })
      : this.sdk.getDocs(countQuery).then((qs) => {
          this.stats.reads += Math.max(1, qs.size);
          return qs.size;
        });

    const minePromise = shouldCheckMine
      ? this.sdk.getDoc(this.sdk.doc(this.db, "wall_admires", `${cleanStrokeId}__${currentUid}`)).then((docSnap) => {
          this.stats.reads += 1;
          return Boolean(docSnap?.exists?.());
        })
      : Promise.resolve(false);

    const [count, admiredByMe] = await Promise.all([countPromise, minePromise]);
    return {
      strokeId: cleanStrokeId,
      count: admiredByMe ? Math.max(1, count) : count,
      admiredByMe
    };
  }

  /**
   * Scoped received-admire count for a single artist's Studio badge (P2 optimization).
   * Uses Firestore server-side COUNT() aggregation on `visibility == "public" && strokeAuthorId == artistUid`
   * (1 Firestore read per 1,000 received admires), replacing the old 250-read global collection fetch.
   */
  async fetchArtistReceivedAdmireCount(artistUid) {
    const cleanUid = String(artistUid || "").trim();
    if (!this.configured || !this.initialized || !cleanUid) return 0;
    const countQuery = this.sdk.query(
      this.sdk.collection(this.db, "wall_admires"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.where("strokeAuthorId", "==", cleanUid)
    );
    if (typeof this.sdk.getCountFromServer === "function") {
      const snap = await this.sdk.getCountFromServer(countQuery);
      this.stats.reads += 1;
      return Math.max(0, Number(snap?.data?.().count || 0));
    }
    const qs = await this.sdk.getDocs(countQuery);
    this.stats.reads += Math.max(1, qs.size);
    return qs.size;
  }

  async toggleAdmire(uid, stroke, currentlyAdmired) {
    if (!stroke || !stroke.id || !stroke.userId || stroke.userId === uid) {
      throw new Error("You can only admire other artists' strokes.");
    }
    const admireId = `${stroke.id}__${uid}`;
    const ref = this.sdk.doc(this.db, "wall_admires", admireId);
    const existingSnap = await this.sdk.getDoc(ref);
    if (existingSnap.exists()) {
      await this.sdk.deleteDoc(ref);
      return false;
    } else if (currentlyAdmired) {
      return false;
    } else {
      await this.sdk.setDoc(ref, {
        userId: uid,
        strokeId: stroke.id,
        strokeAuthorId: stroke.userId,
        visibility: "public",
        createdAt: this.sdk.serverTimestamp()
      });
      return true;
    }
  }

  async commitStroke(uid, profile, strokeData, hourBucket, todayUtc, yesterdayUtc, clientStrokeId = null) {
    const usedThisHour = profile.hourBucket === hourBucket ? Number(profile.strokesThisHour || 0) : 0;
    const extraQuota = Math.max(0, Math.min(MAX_EXTRA_HOURLY_QUOTA, Math.floor(Number(profile.extraHourlyQuota || 0))));
    const maxHourly = MAX_STROKES_PER_HOUR + extraQuota;
    if (usedThisHour >= maxHourly) {
      throw new Error(`Hourly limit reached (${maxHourly}/${maxHourly}).`);
    }

    const strokeId = (typeof clientStrokeId === "string" && /^w_[A-Za-z0-9_]{6,64}$/.test(clientStrokeId))
      ? clientStrokeId
      : `w_${Date.now()}_${Math.floor(10000 + Math.random() * 89999)}`;
    const strokeRef = this.sdk.doc(this.db, "wall_strokes", strokeId);
    const userRef = this.sdk.doc(this.db, "users", uid);

    const isNewDay = profile.lastActiveDay !== todayUtc;
    const nextActiveDays = isNewDay ? Number(profile.activeDays || 0) + 1 : Number(profile.activeDays || 0);
    const nextStreak =
      profile.lastActiveDay === todayUtc
        ? Math.max(1, Number(profile.currentStreak || 0))
        : profile.lastActiveDay === yesterdayUtc
          ? Number(profile.currentStreak || 0) + 1
          : 1;
    const nextLongest = Math.max(Number(profile.longestStreak || 0), nextStreak);

    const safeBlend = ["normal", "multiply", "screen", "overlay"].includes(strokeData.blendMode)
      ? strokeData.blendMode
      : "normal";

    const strokePayload = {
      userId: uid,
      authorName: sanitizeCustomArtistName(profile.artistName, "Wall Artist"),
      visibility: "public",
      toolId: strokeData.toolId,
      colorArgb: Number(strokeData.colorArgb),
      strokeWidth: Math.max(1, Math.min(60, Number(strokeData.strokeWidth))),
      opacity: Math.max(0.1, Math.min(1, Number(strokeData.opacity))),
      blendMode: safeBlend,
      seed: Math.floor(Number(strokeData.seed) || 1),
      chunkId: chunkIdFor(strokeData.pointsX[0], strokeData.pointsY[0]),
      pointsX: strokeData.pointsX,
      pointsY: strokeData.pointsY,
      minX: strokeData.minX,
      minY: strokeData.minY,
      maxX: strokeData.maxX,
      maxY: strokeData.maxY,
      createdAt: this.sdk.serverTimestamp()
    };
    if (!this._pointsPRejectedByRules && Array.isArray(strokeData.pointsP) && strokeData.pointsP.length === strokeData.pointsX.length) {
      strokePayload.pointsP = strokeData.pointsP;
    }
    if (strokeData.stencil && typeof strokeData.stencil === "object") {
      strokePayload.stencil = {
        shape: String(strokeData.stencil.shape || "circle"),
        cx: Math.max(-999000, Math.min(999000, Number(strokeData.stencil.cx) || 0)),
        cy: Math.max(-999000, Math.min(999000, Number(strokeData.stencil.cy) || 0)),
        size: Math.max(24, Math.min(620, Number(strokeData.stencil.size) || 140)),
        rotation: Math.max(-360, Math.min(360, Number(strokeData.stencil.rotation) || 0)),
        invert: Boolean(strokeData.stencil.invert)
      };
    }

    const userUpdate = {
      totalStrokes: Number(profile.totalStrokes || 0) + 1,
      activeDays: nextActiveDays,
      currentStreak: nextStreak,
      longestStreak: nextLongest,
      lastActiveDay: todayUtc,
      hourBucket,
      strokesThisHour: usedThisHour + 1,
      updatedAt: this.sdk.serverTimestamp()
    };

    const commitWithPayload = async (payloadToCommit) => {
      const batch = this.sdk.writeBatch(this.db);
      batch.set(strokeRef, payloadToCommit);
      batch.update(userRef, userUpdate);
      await batch.commit();
    };

    this.stats.pendingOps += 1;
    try {
      await commitWithPayload(strokePayload);
      this.stats.writes += 2;
    } catch (err) {
      if (strokePayload.pointsP && err?.code === "permission-denied") {
        this._pointsPRejectedByRules = true;
        const fallbackPayload = { ...strokePayload };
        delete fallbackPayload.pointsP;
        await commitWithPayload(fallbackPayload);
        this.stats.writes += 2;
      } else {
        throw err;
      }
    } finally {
      this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
    }
    return strokeId;
  }

  async undoStroke(uid, profile, strokeId, hourBucket) {
    const strokeRef = this.sdk.doc(this.db, "wall_strokes", strokeId);
    const tombstoneRef = this._deletionDocRef(strokeId);
    const userRef = this.sdk.doc(this.db, "users", uid);
    const refunded = profile.hourBucket === hourBucket
      ? Math.max(0, Number(profile.strokesThisHour || 0) - 1)
      : Number(profile.strokesThisHour || 0);

    const batch = this.sdk.writeBatch(this.db);
    batch.delete(strokeRef);
    batch.set(tombstoneRef, this._buildDeletionRecord(strokeId, uid, "undo"));
    batch.update(userRef, {
      totalStrokes: Math.max(0, Number(profile.totalStrokes || 0) - 1),
      strokesThisHour: refunded,
      updatedAt: this.sdk.serverTimestamp()
    });
    this.stats.pendingOps += 1;
    try {
      await batch.commit();
      this.stats.writes += 3;
      this._recordConfirmedDeletedId(strokeId);
    } finally {
      this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
    }
  }

  async syncPreferences(uid, patch) {
    const userRef = this.sdk.doc(this.db, "users", uid);
    const sanitizedPatch = { ...patch };
    if (typeof sanitizedPatch.artistName === "string") {
      sanitizedPatch.artistName = sanitizeCustomArtistName(sanitizedPatch.artistName, "Wall Artist");
    }
    this.stats.pendingOps += 1;
    try {
      await this.sdk.updateDoc(userRef, {
        ...sanitizedPatch,
        updatedAt: this.sdk.serverTimestamp()
      });
      this.stats.writes += 1;
    } finally {
      this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
    }
  }

  async updateSafety(uid, patch) {
    const userRef = this.sdk.doc(this.db, "users", uid);
    await this.sdk.updateDoc(userRef, {
      ...patch,
      updatedAt: this.sdk.serverTimestamp()
    });
  }

  async submitReport(uid, entry, reason, details) {
    const reportId = `rep_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`;
    const reportRef = this.sdk.doc(this.db, "wall_reports", reportId);
    await this.sdk.setDoc(reportRef, {
      reporterId: uid,
      reportedUserId: entry.userId,
      reportedAuthorName: sanitizeCustomArtistName(entry.authorName, "Wall Artist"),
      strokeId: entry.latestStrokeId,
      chunkId: entry.latestChunkId,
      reason,
      details: String(details || "").trim().slice(0, 300),
      createdAt: this.sdk.serverTimestamp()
    });
  }

  async deleteAccountAndData(uid, reauthPassword = "") {
    const user = this.auth?.currentUser || null;
    // Re-authenticate password users BEFORE wiping Firestore data so wrong passwords never leave half-deleted accounts
    if (user && this.isEmailPasswordUser(user) && reauthPassword) {
      const cred = this.sdk.EmailAuthProvider.credential(user.email || "", reauthPassword);
      await this.sdk.reauthenticateWithCredential(user, cred);
    }
    this.detachListeners();
    const [myStrokes, myReports, myAdmires, myBookmarks] = await Promise.all([
      this.sdk.getDocs(this.sdk.query(this.sdk.collection(this.db, "wall_strokes"), this.sdk.where("userId", "==", uid))),
      this.sdk.getDocs(this.sdk.query(this.sdk.collection(this.db, "wall_reports"), this.sdk.where("reporterId", "==", uid))),
      this.sdk.getDocs(this.sdk.query(this.sdk.collection(this.db, "wall_admires"), this.sdk.where("userId", "==", uid))),
      this.sdk.getDocs(this.sdk.collection(this.db, "users", uid, "bookmarks"))
    ]);
    // Delete public wall strokes with atomic tombstones in small chunks (<= 6 strokes/batch)
    // so non-moderator rule checks stay well under Firestore's 20-doc rule access limit.
    for (let i = 0; i < myStrokes.docs.length; i += OWNER_DELETION_BATCH_SIZE) {
      const slice = myStrokes.docs.slice(i, i + OWNER_DELETION_BATCH_SIZE);
      const batch = this.sdk.writeBatch(this.db);
      for (const d of slice) {
        batch.delete(d.ref);
        batch.set(this._deletionDocRef(d.id), this._buildDeletionRecord(d.id, uid, "account_delete"));
      }
      await batch.commit();
      this.stats.writes += slice.length * 2;
      for (const d of slice) this._recordConfirmedDeletedId(d.id);
    }
    const otherDocsToDelete = [...myReports.docs, ...myAdmires.docs, ...myBookmarks.docs];
    for (let i = 0; i < otherDocsToDelete.length; i += 400) {
      const batch = this.sdk.writeBatch(this.db);
      otherDocsToDelete.slice(i, i + 400).forEach((d) => batch.delete(d.ref));
      await batch.commit();
    }
    await this.sdk.deleteDoc(this.sdk.doc(this.db, "users", uid));
    if (user) {
      try {
        await this.sdk.deleteUser(user);
      } catch (err) {
        if (String(err?.code || "") === "auth/requires-recent-login" && this.isGoogleUser(user)) {
          const provider = new this.sdk.GoogleAuthProvider();
          await this.sdk.reauthenticateWithPopup(user, provider);
          await this.sdk.deleteUser(user);
        } else {
          throw err;
        }
      }
    }
  }

  // --- Admin & Moderator Subscriptions & Actions ---
  subscribeMyStaffRole(user, onRole) {
    if (!this.configured || !this.initialized || !user) {
      onRole("none");
      return;
    }
    if (this.unsubStaffRole) { this.unsubStaffRole(); this.unsubStaffRole = null; }
    const email = String(user.email || "").trim().toLowerCase();
    let cancelled = false;
    const startFirestoreSub = () => {
      if (cancelled) return;
      const ref = this.sdk.doc(this.db, "staff_roles", user.uid);
      this.unsubStaffRole = this.sdk.onSnapshot(
        ref,
        (snap) => {
          if (!snap.exists()) {
            onRole("none");
          } else {
            const r = String(snap.data()?.role || "").toLowerCase();
            onRole(r === "admin" || r === "moderator" ? r : "none");
          }
        },
        () => onRole("none")
      );
    };
    if (email && user.emailVerified) {
      this.unsubStaffRole = () => { cancelled = true; };
      matchesBootstrapAdminEmail(email).then((isOwner) => {
        if (cancelled) return;
        if (isOwner) {
          onRole("admin");
        } else {
          startFirestoreSub();
        }
      });
      return;
    }
    startFirestoreSub();
  }

  subscribeAllReports(onReports, onError) {
    if (!this.configured || !this.initialized) return;
    if (this.unsubAllReports) { this.unsubAllReports(); this.unsubAllReports = null; }
    const q = this.sdk.query(this.sdk.collection(this.db, "wall_reports"), this.sdk.limit(200));
    this.unsubAllReports = this.sdk.onSnapshot(
      q,
      (qs) => {
        const list = [];
        qs.forEach((d) => list.push({ id: d.id, ...(d.data() || {}) }));
        list.sort((a, b) => this._strokeTimestampMs(b) - this._strokeTimestampMs(a));
        onReports(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  subscribeAllUsers(myUid, onUsers, onError) {
    if (!this.configured || !this.initialized) return;
    if (this.unsubAllUsers) { this.unsubAllUsers(); this.unsubAllUsers = null; }
    const q = this.sdk.query(this.sdk.collection(this.db, "users"), this.sdk.limit(200));
    this.unsubAllUsers = this.sdk.onSnapshot(
      q,
      (qs) => {
        const list = [];
        qs.forEach((d) => {
          const data = d.data() || {};
          list.push({
            id: d.id,
            ...data,
            userId: data.userId || d.id,
            artistName: sanitizeCustomArtistName(data.artistName, "Wall Artist")
          });
        });
        list.sort((a, b) => {
          if (a.userId === myUid) return -1;
          if (b.userId === myUid) return 1;
          return Number(b.totalStrokes || 0) - Number(a.totalStrokes || 0);
        });
        onUsers(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  subscribeStaffMembers(onMembers, onError) {
    if (!this.configured || !this.initialized) return;
    if (this.unsubStaffMembers) { this.unsubStaffMembers(); this.unsubStaffMembers = null; }
    const q = this.sdk.query(this.sdk.collection(this.db, "staff_roles"), this.sdk.limit(100));
    this.unsubStaffMembers = this.sdk.onSnapshot(
      q,
      (qs) => {
        const list = [];
        qs.forEach((d) => list.push({ id: d.id, ...(d.data() || {}) }));
        list.sort((a, b) => String(a.artistName || "").localeCompare(String(b.artistName || "")));
        onMembers(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  async fetchArtistAlertStatus() {
    if (!this.configured || !this.initialized) return null;
    const snap = await this.sdk.getDoc(this.sdk.doc(this.db, "wall_meta", "artist_alerts"));
    if (!snap.exists()) return null;
    const data = snap.data() || {};
    return {
      notifiedUserIds: Array.isArray(data.notifiedUserIds) ? data.notifiedUserIds : [],
      lastCheckedAt: String(data.lastCheckedAt || ""),
      lastNotifiedArtistName: String(data.lastNotifiedArtistName || ""),
      alertRecipient: String(data.alertRecipient || PUBLIC_CONTACT_EMAIL)
    };
  }

  async moderatorDeleteStroke(strokeId) {
    if (!strokeId) throw new Error("Stroke ID is required.");
    const actorUid = this.auth?.currentUser?.uid;
    if (!actorUid) throw new Error("Sign in required to delete strokes.");
    const batch = this.sdk.writeBatch(this.db);
    batch.delete(this.sdk.doc(this.db, "wall_strokes", strokeId));
    batch.set(this._deletionDocRef(strokeId), this._buildDeletionRecord(strokeId, actorUid, "mod_delete"));
    this.stats.pendingOps += 1;
    try {
      await batch.commit();
      this.stats.writes += 2;
      this._recordConfirmedDeletedId(strokeId);
    } finally {
      this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
    }
  }

  async deleteStrokesByIds(strokeIds, reason = "owner_delete") {
    const unique = Array.from(new Set((strokeIds || []).filter(Boolean)));
    if (unique.length === 0) return [];
    const actorUid = this.auth?.currentUser?.uid;
    if (!actorUid) throw new Error("Sign in required to delete strokes.");
    const safeReason = ALLOWED_DELETION_REASONS.has(reason) ? reason : "owner_delete";
    // Chunk by 6 so owner tombstone rule lookups (2 per stroke) stay safely under Firestore's 20-lookup batch cap
    for (let i = 0; i < unique.length; i += OWNER_DELETION_BATCH_SIZE) {
      const slice = unique.slice(i, i + OWNER_DELETION_BATCH_SIZE);
      const batch = this.sdk.writeBatch(this.db);
      for (const id of slice) {
        batch.delete(this.sdk.doc(this.db, "wall_strokes", id));
        batch.set(this._deletionDocRef(id), this._buildDeletionRecord(id, actorUid, safeReason));
      }
      this.stats.pendingOps += 1;
      try {
        await batch.commit();
        this.stats.writes += slice.length * 2;
        for (const id of slice) this._recordConfirmedDeletedId(id);
      } finally {
        this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
      }
    }
    return unique;
  }

  async moderatorDeleteArtistStrokes(targetUid, maxCount = 50) {
    if (!targetUid) throw new Error("Target artist UID is required.");
    const actorUid = this.auth?.currentUser?.uid;
    if (!actorUid) throw new Error("Sign in required to moderate strokes.");
    const q = this.sdk.query(
      this.sdk.collection(this.db, "wall_strokes"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.where("userId", "==", targetUid),
      this.sdk.limit(Math.max(1, Math.min(100, Number(maxCount) || 50)))
    );
    const qs = await this.sdk.getDocs(q);
    this.stats.reads += Math.max(1, qs.docs.length);
    const deletedIds = qs.docs.map((d) => d.id);
    if (deletedIds.length > 0) {
      const batch = this.sdk.writeBatch(this.db);
      qs.docs.forEach((d) => {
        batch.delete(d.ref);
        batch.set(this._deletionDocRef(d.id), this._buildDeletionRecord(d.id, actorUid, "mod_delete"));
      });
      this.stats.pendingOps += 1;
      try {
        await batch.commit();
        this.stats.writes += deletedIds.length * 2;
        for (const id of deletedIds) this._recordConfirmedDeletedId(id);
      } finally {
        this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
      }
    }
    return deletedIds;
  }

  async moderatorDismissReport(reportId) {
    if (!reportId) throw new Error("Report ID is required.");
    await this.sdk.deleteDoc(this.sdk.doc(this.db, "wall_reports", reportId));
  }

  async adminUpdateUserQuota(targetUid, { extraHourlyQuota = null, resetCurrentHour = false } = {}) {
    if (!targetUid) throw new Error("Target artist UID is required.");
    const userRef = this.sdk.doc(this.db, "users", targetUid);
    const patch = { updatedAt: this.sdk.serverTimestamp() };
    const currentBucket = Math.floor(Date.now() / 3600000);
    let nextExtra = null;
    if (extraHourlyQuota !== null && extraHourlyQuota !== undefined) {
      nextExtra = Math.max(0, Math.min(MAX_EXTRA_HOURLY_QUOTA, Math.floor(Number(extraHourlyQuota) || 0)));
      patch.extraHourlyQuota = nextExtra;
    }
    if (resetCurrentHour) {
      patch.hourBucket = currentBucket;
      patch.strokesThisHour = 0;
    } else if (nextExtra !== null) {
      // Firestore rules enforce strokesThisHour <= 30 + extraHourlyQuota on every update.
      // When lowering a boosted quota (e.g. "Base (30)"), roll over stale hours to 0 or clamp
      // the current hour's counter to the new cap so the update always succeeds cleanly.
      const snap = await this.sdk.getDoc(userRef);
      if (snap.exists()) {
        const data = snap.data() || {};
        const nextCap = MAX_STROKES_PER_HOUR + nextExtra;
        const storedBucket = Math.floor(Number(data.hourBucket || 0));
        const storedUsed = Math.max(0, Math.floor(Number(data.strokesThisHour || 0)));
        if (storedBucket !== currentBucket && storedUsed > nextCap) {
          patch.hourBucket = currentBucket;
          patch.strokesThisHour = 0;
        } else if (storedUsed > nextCap) {
          patch.strokesThisHour = nextCap;
        }
      }
    }
    await this.sdk.updateDoc(userRef, patch);
  }

  async adminSetStaffRole(adminUid, targetUid, artistName, role) {
    if (!targetUid) throw new Error("Target artist UID is required.");
    const ref = this.sdk.doc(this.db, "staff_roles", targetUid);
    if (!role || role === "none") {
      await this.sdk.deleteDoc(ref);
      return;
    }
    const cleanRole = role === "admin" ? "admin" : "moderator";
    const cleanName = sanitizeCustomArtistName(artistName, "Wall Artist");
    const existing = await this.sdk.getDoc(ref);
    if (existing.exists()) {
      await this.sdk.updateDoc(ref, {
        role: cleanRole,
        artistName: cleanName,
        grantedBy: adminUid,
        updatedAt: this.sdk.serverTimestamp()
      });
    } else {
      await this.sdk.setDoc(ref, {
        userId: targetUid,
        role: cleanRole,
        artistName: cleanName,
        grantedBy: adminUid,
        createdAt: this.sdk.serverTimestamp(),
        updatedAt: this.sdk.serverTimestamp()
      });
    }
  }

  // --- Private Studios Subscriptions & Actions ---
  _mapStudioDoc(docSnap) {
    const d = docSnap.data() || {};
    const graceMs = d.graceEndsAt
      ? (typeof d.graceEndsAt.toMillis === "function"
          ? d.graceEndsAt.toMillis()
          : (typeof d.graceEndsAt.seconds === "number" ? d.graceEndsAt.seconds * 1000 : Number(d.graceEndsAt) || 0))
      : 0;
    return {
      id: docSnap.id,
      ownerId: String(d.ownerId || ""),
      ownerName: sanitizeCustomArtistName(d.ownerName, "Wall Artist"),
      name: sanitizeStudioName(d.name),
      surfaceTone: studioSurfaceToneById(d.surfaceTone).id,
      leaseStatus: d.leaseStatus === "grace" ? "grace" : "active",
      graceEndsAtMs: graceMs,
      memberIds: Array.isArray(d.memberIds) ? d.memberIds.map(String) : [],
      memberRoles: d.memberRoles && typeof d.memberRoles === "object" ? { ...d.memberRoles } : {},
      memberNames: d.memberNames && typeof d.memberNames === "object" ? { ...d.memberNames } : {},
      inviteEnabled: Boolean(d.inviteEnabled),
      inviteCode: String(d.inviteCode || ""),
      inviteDefaultRole: d.inviteDefaultRole === "visitor" ? "visitor" : "collaborator"
    };
  }

  subscribeMyStudios(uid, onStudios, onError) {
    if (!this.configured || !this.initialized || !uid) return;
    if (this.unsubMyStudios) { this.unsubMyStudios(); this.unsubMyStudios = null; }
    const q = this.sdk.query(
      this.sdk.collection(this.db, "private_studios"),
      this.sdk.where("memberIds", "array-contains", uid),
      this.sdk.limit(50)
    );
    this.unsubMyStudios = this.sdk.onSnapshot(
      q,
      (qs) => {
        const list = [];
        qs.forEach((docSnap) => list.push(this._mapStudioDoc(docSnap)));
        list.sort((a, b) => {
          const ao = a.ownerId === uid ? 0 : 1;
          const bo = b.ownerId === uid ? 0 : 1;
          if (ao !== bo) return ao - bo;
          return a.name.localeCompare(b.name);
        });
        onStudios(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  subscribeAllStudiosForAdmin(onStudios, onError) {
    if (!this.configured || !this.initialized) return;
    if (this.unsubAllStudios) { this.unsubAllStudios(); this.unsubAllStudios = null; }
    const q = this.sdk.query(this.sdk.collection(this.db, "private_studios"), this.sdk.limit(200));
    this.unsubAllStudios = this.sdk.onSnapshot(
      q,
      (qs) => {
        const list = [];
        qs.forEach((docSnap) => list.push(this._mapStudioDoc(docSnap)));
        list.sort((a, b) => a.name.localeCompare(b.name));
        onStudios(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  subscribeStudioStrokesDelta(studioId, sinceMs, forUid, onDelta, onError) {
    if (!this.configured || !this.initialized || !studioId) return;
    this.detachStudioStrokesListener();
    const gen = ++this.studioSubGeneration;
    const strokesCol = this.sdk.collection(this.db, "private_studios", studioId, "strokes");

    const attachDelta = (watermarkMs) => {
      if (gen !== this.studioSubGeneration) return;
      const safeSince = Math.max(0, Number(watermarkMs || 0) - 5000);
      const cutoffTs = this.sdk.Timestamp.fromMillis(safeSince);
      const q = this.sdk.query(
        strokesCol,
        this.sdk.where("createdAt", ">", cutoffTs),
        this.sdk.orderBy("createdAt", "desc"),
        this.sdk.limit(250)
      );
      this.unsubStudioStrokes = this.sdk.onSnapshot(
        q,
        (qs) => {
          if (gen !== this.studioSubGeneration) return;
          const removedIds = [];
          if (typeof qs.docChanges === "function") {
            for (const change of qs.docChanges()) {
              if (change.type === "removed" && change.doc?.id) removedIds.push(change.doc.id);
            }
          }
          onDelta({ addedOrModified: this._mapStrokeSnapshot(qs, forUid), removedIds, isBootstrap: false });
        },
        (err) => {
          if (gen !== this.studioSubGeneration) return;
          this.unsubStudioStrokes = null;
          if (onError) onError(err);
        }
      );
    };

    const validSince = Number.isFinite(Number(sinceMs)) && Number(sinceMs) > 0 ? Number(sinceMs) : 0;
    if (validSince > 0) {
      attachDelta(validSince);
      return;
    }

    this.unsubStudioStrokes = () => {};
    const bootQ = this.sdk.query(strokesCol, this.sdk.orderBy("createdAt", "desc"), this.sdk.limit(WALL_GLOBAL_LIMIT));
    this.sdk.getDocs(bootQ)
      .then((qs) => {
        if (gen !== this.studioSubGeneration) return;
        this.unsubStudioStrokes = null;
        const list = this._mapStrokeSnapshot(qs, forUid);
        onDelta({ addedOrModified: list, removedIds: [], isBootstrap: true });
        let maxMs = 0;
        for (const s of list) {
          const ms = this._strokeTimestampMs(s);
          if (ms < Number.MAX_SAFE_INTEGER && ms > maxMs) maxMs = ms;
        }
        attachDelta(maxMs > 0 ? maxMs : Date.now());
      })
      .catch((err) => {
        if (gen !== this.studioSubGeneration) return;
        this.unsubStudioStrokes = null;
        if (onError) onError(err);
      });
  }

  async fetchStudioStrokesDeltaOnce(studioId, sinceMs = 0, forUid = null, limitCount = 250) {
    if (!this.configured || !this.initialized || !studioId) return { strokes: [], isBootstrap: false };
    const strokesCol = this.sdk.collection(this.db, "private_studios", studioId, "strokes");
    const validSince = Number.isFinite(Number(sinceMs)) && Number(sinceMs) > 0 ? Number(sinceMs) : 0;
    if (validSince <= 0) {
      const qs = await this.sdk.getDocs(
        this.sdk.query(strokesCol, this.sdk.orderBy("createdAt", "desc"), this.sdk.limit(WALL_GLOBAL_LIMIT))
      );
      return { strokes: this._mapStrokeSnapshot(qs, forUid), isBootstrap: true };
    }
    const cutoffTs = this.sdk.Timestamp.fromMillis(Math.max(0, validSince - 5000));
    const qs = await this.sdk.getDocs(
      this.sdk.query(
        strokesCol,
        this.sdk.where("createdAt", ">", cutoffTs),
        this.sdk.orderBy("createdAt", "desc"),
        this.sdk.limit(limitCount)
      )
    );
    return { strokes: this._mapStrokeSnapshot(qs, forUid), isBootstrap: false };
  }

  subscribeStudioBookmarks(studioId, onBookmarks, onError) {
    if (!this.configured || !this.initialized || !studioId) return;
    this.detachStudioBookmarksListener();
    const q = this.sdk.query(
      this.sdk.collection(this.db, "private_studios", studioId, "bookmarks"),
      this.sdk.orderBy("createdAt", "desc"),
      this.sdk.limit(30)
    );
    this.unsubStudioBookmarks = this.sdk.onSnapshot(
      q,
      (qs) => {
        const list = [];
        qs.forEach((docSnap) => {
          const d = docSnap.data() || {};
          list.push({
            id: docSnap.id,
            label: String(d.label || "Pinned Spot"),
            x: Number(d.x || 0),
            y: Number(d.y || 0),
            zoom: Number(d.zoom || 1),
            chunkId: String(d.chunkId || chunkIdFor(Number(d.x || 0), Number(d.y || 0)))
          });
        });
        onBookmarks(list);
      },
      (err) => { if (onError) onError(err); }
    );
  }

  async createPrivateStudio(uid, ownerName, name, surfaceTone = "limestone") {
    const cleanName = sanitizeStudioName(name);
    const cleanOwner = sanitizeCustomArtistName(ownerName, "Wall Artist");
    const toneId = studioSurfaceToneById(surfaceTone).id;
    const studioId = `st_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`;
    const inviteCode = generateInviteCode(8);
    const studioRef = this.sdk.doc(this.db, "private_studios", studioId);
    const inviteRef = this.sdk.doc(this.db, "studio_invites", inviteCode);

    const studioPayload = {
      ownerId: uid,
      ownerName: cleanOwner,
      name: cleanName,
      surfaceTone: toneId,
      leaseStatus: "active",
      memberIds: [uid],
      memberRoles: { [uid]: "owner" },
      memberNames: { [uid]: cleanOwner },
      inviteEnabled: false,
      inviteCode,
      inviteDefaultRole: "collaborator",
      createdAt: this.sdk.serverTimestamp(),
      updatedAt: this.sdk.serverTimestamp()
    };
    const invitePayload = {
      studioId,
      studioName: cleanName,
      ownerId: uid,
      ownerName: cleanOwner,
      defaultRole: "collaborator",
      active: false,
      createdAt: this.sdk.serverTimestamp(),
      updatedAt: this.sdk.serverTimestamp()
    };

    // Create studio first so studio_invites create rule can verify isStudioOwner(studioId)
    await this.sdk.setDoc(studioRef, studioPayload);
    try {
      await this.sdk.setDoc(inviteRef, invitePayload);
    } catch (inviteErr) {
      // Studio exists even if invite doc write fails; caller can regenerate code in settings
      console.warn("PubWall: Failed to write initial invite doc", inviteErr);
    }

    return {
      id: studioId,
      ownerId: uid,
      ownerName: cleanOwner,
      name: cleanName,
      surfaceTone: toneId,
      leaseStatus: "active",
      graceEndsAtMs: 0,
      memberIds: [uid],
      memberRoles: { [uid]: "owner" },
      memberNames: { [uid]: cleanOwner },
      inviteEnabled: false,
      inviteCode,
      inviteDefaultRole: "collaborator"
    };
  }

  async updateStudioSettings(studio, { name, surfaceTone, inviteEnabled, inviteDefaultRole, regenerateCode = false }) {
    const cleanName = sanitizeStudioName(name ?? studio.name);
    const toneId = studioSurfaceToneById(surfaceTone ?? studio.surfaceTone).id;
    const enabled = Boolean(inviteEnabled);
    const defaultRole = inviteDefaultRole === "visitor" ? "visitor" : "collaborator";
    const oldCode = String(studio.inviteCode || "").trim().toUpperCase();
    const nextCode = regenerateCode || oldCode.length < 6 ? generateInviteCode(8) : oldCode;

    const studioRef = this.sdk.doc(this.db, "private_studios", studio.id);
    const nextInviteRef = this.sdk.doc(this.db, "studio_invites", nextCode);

    await this.sdk.updateDoc(studioRef, {
      name: cleanName,
      surfaceTone: toneId,
      inviteEnabled: enabled,
      inviteCode: nextCode,
      inviteDefaultRole: defaultRole,
      updatedAt: this.sdk.serverTimestamp()
    });

    if (oldCode && oldCode !== nextCode) {
      try {
        await this.sdk.deleteDoc(this.sdk.doc(this.db, "studio_invites", oldCode));
      } catch {
        // Ignore if previous invite doc was already deleted
      }
    }

    let nextInviteExists = false;
    if (oldCode && oldCode === nextCode) {
      try {
        const snap = await this.sdk.getDoc(nextInviteRef);
        nextInviteExists = snap.exists();
      } catch {
        nextInviteExists = false;
      }
    }

    if (nextInviteExists) {
      await this.sdk.updateDoc(nextInviteRef, {
        studioName: cleanName,
        ownerName: studio.ownerName,
        defaultRole,
        active: enabled,
        updatedAt: this.sdk.serverTimestamp()
      });
    } else {
      await this.sdk.setDoc(nextInviteRef, {
        studioId: studio.id,
        studioName: cleanName,
        ownerId: studio.ownerId,
        ownerName: studio.ownerName,
        defaultRole,
        active: enabled,
        createdAt: this.sdk.serverTimestamp(),
        updatedAt: this.sdk.serverTimestamp()
      });
    }

    return {
      ...studio,
      name: cleanName,
      surfaceTone: toneId,
      inviteEnabled: enabled,
      inviteCode: nextCode,
      inviteDefaultRole: defaultRole
    };
  }

  async joinStudioByInviteCode(uid, artistName, rawCode) {
    const code = String(rawCode || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
    if (code.length < 6 || code.length > 16) {
      throw new Error("Please enter a valid invite code.");
    }
    const inviteSnap = await this.sdk.getDoc(this.sdk.doc(this.db, "studio_invites", code));
    if (!inviteSnap.exists()) {
      throw new Error("Invite code not found. Ask the studio owner for a fresh code.");
    }
    const invite = inviteSnap.data() || {};
    if (!invite.active) {
      throw new Error("This invite code is currently turned off by the studio owner.");
    }
    const studioId = String(invite.studioId || "");
    if (!studioId) throw new Error("Invite code is incomplete.");
    const studioRef = this.sdk.doc(this.db, "private_studios", studioId);

    // If user is already a member, return the studio directly without violating join rules
    try {
      const existingSnap = await this.sdk.getDoc(studioRef);
      if (existingSnap.exists()) {
        const existing = this._mapStudioDoc(existingSnap);
        if (existing.memberIds.includes(uid)) {
          return existing;
        }
      }
    } catch {
      // Non-members cannot read the studio doc before joining; proceed to join update
    }

    const role = invite.defaultRole === "visitor" ? "visitor" : "collaborator";
    const cleanArtist = sanitizeCustomArtistName(artistName, "Wall Artist");
    await this.sdk.updateDoc(studioRef, {
      memberIds: this.sdk.arrayUnion(uid),
      [`memberRoles.${uid}`]: role,
      [`memberNames.${uid}`]: cleanArtist,
      updatedAt: this.sdk.serverTimestamp()
    });
    const studioSnap = await this.sdk.getDoc(studioRef);
    return this._mapStudioDoc(studioSnap);
  }

  async updateStudioMemberRole(studio, targetUid, newRole) {
    if (!targetUid || targetUid === studio.ownerId) return;
    const role = newRole === "visitor" ? "visitor" : "collaborator";
    await this.sdk.updateDoc(this.sdk.doc(this.db, "private_studios", studio.id), {
      [`memberRoles.${targetUid}`]: role,
      updatedAt: this.sdk.serverTimestamp()
    });
  }

  async removeStudioMember(studio, targetUid) {
    if (!targetUid || targetUid === studio.ownerId) return;
    await this.sdk.updateDoc(this.sdk.doc(this.db, "private_studios", studio.id), {
      memberIds: this.sdk.arrayRemove(targetUid),
      [`memberRoles.${targetUid}`]: this.sdk.deleteField(),
      [`memberNames.${targetUid}`]: this.sdk.deleteField(),
      updatedAt: this.sdk.serverTimestamp()
    });
  }

  async leaveStudio(studio, uid) {
    if (!uid || uid === studio.ownerId) return;
    await this.sdk.updateDoc(this.sdk.doc(this.db, "private_studios", studio.id), {
      memberIds: this.sdk.arrayRemove(uid),
      [`memberRoles.${uid}`]: this.sdk.deleteField(),
      [`memberNames.${uid}`]: this.sdk.deleteField(),
      updatedAt: this.sdk.serverTimestamp()
    });
  }

  async deleteStudio(studio) {
    // Best-effort subcollection cleanup (skipped safely during 90-day grace when strokes are read-only)
    if (studio.leaseStatus !== "grace") {
      try {
        const strokesSnap = await this.sdk.getDocs(
          this.sdk.query(this.sdk.collection(this.db, "private_studios", studio.id, "strokes"), this.sdk.limit(400))
        );
        const docs = [];
        strokesSnap.forEach((d) => docs.push(d.ref));
        for (let i = 0; i < docs.length; i += 200) {
          const b = this.sdk.writeBatch(this.db);
          for (const ref of docs.slice(i, i + 200)) b.delete(ref);
          await b.commit();
        }
      } catch {}
      try {
        const bmSnap = await this.sdk.getDocs(
          this.sdk.query(this.sdk.collection(this.db, "private_studios", studio.id, "bookmarks"), this.sdk.limit(200))
        );
        const bmDocs = [];
        bmSnap.forEach((d) => bmDocs.push(d.ref));
        if (bmDocs.length > 0) {
          const b = this.sdk.writeBatch(this.db);
          for (const ref of bmDocs) b.delete(ref);
          await b.commit();
        }
      } catch {}
    }
    if (studio.inviteCode) {
      try {
        await this.sdk.deleteDoc(this.sdk.doc(this.db, "studio_invites", studio.inviteCode));
      } catch {}
    }
    await this.sdk.deleteDoc(this.sdk.doc(this.db, "private_studios", studio.id));
  }

  async commitPrivateStroke(studioId, uid, authorName, strokeData, clientStrokeId = null) {
    const strokeId = (typeof clientStrokeId === "string" && /^ps_[A-Za-z0-9_]{6,64}$/.test(clientStrokeId))
      ? clientStrokeId
      : `ps_${Date.now()}_${Math.floor(10000 + Math.random() * 89999)}`;
    const strokeRef = this.sdk.doc(this.db, "private_studios", studioId, "strokes", strokeId);
    const safeBlend = ["normal", "multiply", "screen", "overlay"].includes(strokeData.blendMode)
      ? strokeData.blendMode
      : "normal";
    const payload = {
      userId: uid,
      authorName: sanitizeCustomArtistName(authorName, "Wall Artist"),
      toolId: strokeData.toolId,
      colorArgb: Number(strokeData.colorArgb),
      strokeWidth: Math.max(1, Math.min(60, Number(strokeData.strokeWidth))),
      opacity: Math.max(0.1, Math.min(1, Number(strokeData.opacity))),
      blendMode: safeBlend,
      visibility: "private",
      seed: Math.floor(Number(strokeData.seed) || 1),
      chunkId: chunkIdFor(strokeData.pointsX[0], strokeData.pointsY[0]),
      pointsX: strokeData.pointsX,
      pointsY: strokeData.pointsY,
      minX: strokeData.minX,
      minY: strokeData.minY,
      maxX: strokeData.maxX,
      maxY: strokeData.maxY,
      createdAt: this.sdk.serverTimestamp()
    };
    if (!this._pointsPRejectedByRules && Array.isArray(strokeData.pointsP) && strokeData.pointsP.length === strokeData.pointsX.length) {
      payload.pointsP = strokeData.pointsP;
    }
    if (strokeData.stencil && typeof strokeData.stencil === "object") {
      payload.stencil = {
        shape: String(strokeData.stencil.shape || "circle"),
        cx: Math.max(-999000, Math.min(999000, Number(strokeData.stencil.cx) || 0)),
        cy: Math.max(-999000, Math.min(999000, Number(strokeData.stencil.cy) || 0)),
        size: Math.max(24, Math.min(620, Number(strokeData.stencil.size) || 140)),
        rotation: Math.max(-360, Math.min(360, Number(strokeData.stencil.rotation) || 0)),
        invert: Boolean(strokeData.stencil.invert)
      };
    }
    this.stats.pendingOps += 1;
    try {
      await this.sdk.setDoc(strokeRef, payload);
      this.stats.writes += 1;
    } catch (err) {
      if (payload.pointsP && err?.code === "permission-denied") {
        this._pointsPRejectedByRules = true;
        const fallbackPayload = { ...payload };
        delete fallbackPayload.pointsP;
        await this.sdk.setDoc(strokeRef, fallbackPayload);
        this.stats.writes += 1;
        return { id: strokeId, ...fallbackPayload, createdAtMs: Date.now() };
      }
      throw err;
    } finally {
      this.stats.pendingOps = Math.max(0, this.stats.pendingOps - 1);
    }
    return { id: strokeId, ...payload, createdAtMs: Date.now() };
  }

  async deletePrivateStroke(studioId, strokeId) {
    await this.sdk.deleteDoc(this.sdk.doc(this.db, "private_studios", studioId, "strokes", strokeId));
  }

  async deletePrivateStrokesByIds(studioId, strokeIds) {
    const unique = Array.from(new Set((strokeIds || []).filter(Boolean)));
    for (let i = 0; i < unique.length; i += 200) {
      const slice = unique.slice(i, i + 200);
      const batch = this.sdk.writeBatch(this.db);
      for (const id of slice) {
        batch.delete(this.sdk.doc(this.db, "private_studios", studioId, "strokes", id));
      }
      await batch.commit();
    }
    return unique;
  }

  async addStudioBookmark(studioId, _uid, label, x, y, zoom) {
    const cleanLabel = String(label || "").trim().replace(/\s+/g, " ").slice(0, 32) || "Pinned Spot";
    const id = `sbm_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`;
    const clampedX = Math.max(-999000, Math.min(999000, Number(x) || 0));
    const clampedY = Math.max(-999000, Math.min(999000, Number(y) || 0));
    const clampedZ = Math.max(0.15, Math.min(8, Number(zoom) || 1));
    await this.sdk.setDoc(this.sdk.doc(this.db, "private_studios", studioId, "bookmarks", id), {
      label: cleanLabel,
      x: clampedX,
      y: clampedY,
      zoom: clampedZ,
      chunkId: chunkIdFor(clampedX, clampedY),
      createdAt: this.sdk.serverTimestamp()
    });
    return id;
  }

  async deleteStudioBookmark(studioId, bookmarkId) {
    await this.sdk.deleteDoc(this.sdk.doc(this.db, "private_studios", studioId, "bookmarks", bookmarkId));
  }

  async updateStudioBookmarkLabel(studioId, bookmarkId, label) {
    const cleanLabel = String(label || "").trim().replace(/\s+/g, " ").slice(0, 32);
    if (!cleanLabel) throw new Error("Spot name cannot be empty.");
    const ref = this.sdk.doc(this.db, "private_studios", studioId, "bookmarks", bookmarkId);
    try {
      await this.sdk.updateDoc(ref, { label: cleanLabel });
    } catch (err) {
      const code = String(err?.code || "");
      const msg = String(err?.message || "").toLowerCase();
      if (code !== "permission-denied" && !msg.includes("permission")) throw err;
      const snap = await this.sdk.getDoc(ref);
      if (!snap.exists()) throw new Error("Pinned spot no longer exists.");
      const d = snap.data() || {};
      const clampedX = Math.max(-999000, Math.min(999000, Number(d.x) || 0));
      const clampedY = Math.max(-999000, Math.min(999000, Number(d.y) || 0));
      const clampedZ = Math.max(0.15, Math.min(8, Number(d.zoom) || 1));
      const payload = {
        label: cleanLabel,
        x: clampedX,
        y: clampedY,
        zoom: clampedZ,
        chunkId: String(d.chunkId || chunkIdFor(clampedX, clampedY)),
        createdAt: d.createdAt || this.sdk.serverTimestamp()
      };
      await this.sdk.deleteDoc(ref);
      await this.sdk.setDoc(ref, payload);
    }
  }

  async adminUpdateUserLeaseSlots(targetUid, newSlots) {
    if (!targetUid) throw new Error("Target artist UID is required.");
    const clamped = Math.max(0, Math.min(MAX_STUDIO_LEASE_SLOTS, Math.floor(Number(newSlots) || 0)));
    await this.sdk.updateDoc(this.sdk.doc(this.db, "users", targetUid), {
      studioLeaseSlots: clamped,
      updatedAt: this.sdk.serverTimestamp()
    });
  }

  async adminSetStudioLeaseStatus(studioId, leaseStatus, graceDays = 90) {
    if (!studioId) throw new Error("Studio ID is required.");
    const ref = this.sdk.doc(this.db, "private_studios", studioId);
    if (leaseStatus === "grace") {
      const graceEnd = this.sdk.Timestamp.fromMillis(Date.now() + Math.max(1, graceDays) * 86400000);
      await this.sdk.updateDoc(ref, {
        leaseStatus: "grace",
        graceEndsAt: graceEnd,
        updatedAt: this.sdk.serverTimestamp()
      });
    } else {
      await this.sdk.updateDoc(ref, {
        leaseStatus: "active",
        graceEndsAt: this.sdk.deleteField(),
        updatedAt: this.sdk.serverTimestamp()
      });
    }
  }

  // --- TV Painters (Wet-on-Wet Studio + Gallery) ---
  _mapTvPaintingDoc(docSnap) {
    const d = docSnap.data() || {};
    const createdAtMs =
      d.createdAt && typeof d.createdAt.toMillis === "function"
        ? d.createdAt.toMillis()
        : Number(d.createdAtMs || 0);
    return {
      id: docSnap.id,
      userId: String(d.userId || ""),
      authorName: sanitizeCustomArtistName(d.authorName, "Wall Artist"),
      title: String(d.title || "").trim().slice(0, 60),
      aspectRatio: String(d.aspectRatio || "4:3"),
      width: Math.max(200, Math.min(1600, Math.round(Number(d.width) || 960))),
      height: Math.max(200, Math.min(1600, Math.round(Number(d.height) || 720))),
      primer: String(d.primer || "fluid_white"),
      maskUsed: String(d.maskUsed || "none"),
      imageDataUrl: String(d.imageDataUrl || ""),
      createdAtMs
    };
  }

  async fetchTvPaintings({ maxDocs = 120 } = {}) {
    if (!this.initialized || !this.db) return [];
    const q = this.sdk.query(
      this.sdk.collection(this.db, "tv_paintings"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.limit(Math.max(1, Math.min(200, maxDocs)))
    );
    const snap = await this.sdk.getDocs(q);
    const list = [];
    snap.forEach((docSnap) => {
      const mapped = this._mapTvPaintingDoc(docSnap);
      if (mapped.imageDataUrl) list.push(mapped);
    });
    list.sort((a, b) => (b.createdAtMs || 0) - (a.createdAtMs || 0));
    return list;
  }

  async fetchTvPaintingAdmires(currentUid = null) {
    const byPainting = new Map();
    if (!this.initialized || !this.db) return byPainting;
    const q = this.sdk.query(
      this.sdk.collection(this.db, "tv_painting_admires"),
      this.sdk.where("visibility", "==", "public"),
      this.sdk.limit(500)
    );
    const snap = await this.sdk.getDocs(q);
    snap.forEach((docSnap) => {
      const d = docSnap.data() || {};
      const pid = String(d.paintingId || "");
      if (!pid) return;
      const entry = byPainting.get(pid) || { count: 0, admiredByMe: false };
      entry.count += 1;
      if (currentUid && d.userId === currentUid) {
        entry.admiredByMe = true;
      }
      byPainting.set(pid, entry);
    });
    return byPainting;
  }

  async publishTvPainting(uid, authorName, payload) {
    this._requireReady();
    if (!uid) throw new Error("Sign in to publish your painting.");
    const cleanName = sanitizeCustomArtistName(authorName, "Wall Artist");
    const cleanTitle = String(payload?.title || "").trim().replace(/\s+/g, " ").slice(0, 60);
    const allowedRatios = new Set(["4:3", "16:9", "3:4", "1:1"]);
    const allowedPrimers = new Set(["fluid_white", "black_gesso", "clear_medium"]);
    const allowedMasks = new Set(["none", "oval", "circle", "frame", "horizon_sky", "horizon_water", "sun_disc"]);
    const aspectRatio = allowedRatios.has(payload?.aspectRatio) ? payload.aspectRatio : "4:3";
    const primer = allowedPrimers.has(payload?.primer) ? payload.primer : "fluid_white";
    const maskUsed = allowedMasks.has(payload?.maskUsed) ? payload.maskUsed : "none";
    const width = Math.max(200, Math.min(1600, Math.round(Number(payload?.width) || 960)));
    const height = Math.max(200, Math.min(1600, Math.round(Number(payload?.height) || 720)));
    const imageDataUrl = String(payload?.imageDataUrl || "");
    if (!/^data:image\/(jpeg|webp|png);base64,[A-Za-z0-9+/=]+$/.test(imageDataUrl)) {
      throw new Error("Invalid painting image encoding.");
    }
    if (imageDataUrl.length > 650000) {
      throw new Error("Painting image is too large to publish. Please try again.");
    }
    const id = `tvp_${Date.now()}_${Math.floor(10000 + Math.random() * 89999)}`;
    await this.sdk.setDoc(this.sdk.doc(this.db, "tv_paintings", id), {
      userId: uid,
      authorName: cleanName,
      title: cleanTitle,
      visibility: "public",
      aspectRatio,
      width,
      height,
      primer,
      maskUsed,
      imageDataUrl,
      createdAt: this.sdk.serverTimestamp()
    });
    return {
      id,
      userId: uid,
      authorName: cleanName,
      title: cleanTitle,
      aspectRatio,
      width,
      height,
      primer,
      maskUsed,
      imageDataUrl,
      createdAtMs: Date.now()
    };
  }

  async deleteTvPainting(paintingId) {
    this._requireReady();
    if (!paintingId) throw new Error("Painting ID is required.");
    await this.sdk.deleteDoc(this.sdk.doc(this.db, "tv_paintings", paintingId));
  }

  async toggleTvPaintingAdmire(uid, paintingId, paintingAuthorId, currentlyAdmired) {
    this._requireReady();
    if (!uid || !paintingId) throw new Error("Sign in to admire paintings.");
    if (uid === paintingAuthorId) throw new Error("You cannot admire your own painting.");
    const admireId = `${paintingId}__${uid}`;
    const ref = this.sdk.doc(this.db, "tv_painting_admires", admireId);
    if (currentlyAdmired) {
      await this.sdk.deleteDoc(ref);
      return false;
    }
    await this.sdk.setDoc(ref, {
      userId: uid,
      paintingId,
      paintingAuthorId,
      visibility: "public",
      createdAt: this.sdk.serverTimestamp()
    });
    return true;
  }
}
