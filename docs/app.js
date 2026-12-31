import { PUBLIC_CONTACT_EMAIL, CloudWallBridge, MAX_EXTRA_HOURLY_QUOTA, MAX_STUDIO_LEASE_SLOTS, WALL_GLOBAL_LIMIT, detectInAppBrowser, formatFriendlyAuthError } from "./cloud-sync.js?v=55";
import { AdaptiveFidelityController, PerfDiagnostics } from "./perf-engine.js?v=1";
import { APP_VERSION_CODE, APP_VERSION_NAME } from "./version.js?v=27";
import { PresenceNibOverlay } from "./presence.js?v=2";
import { CourtyardDelightsController } from "./courtyard-delights.js?v=1";
import {
  aggregateAtlasSectors,
  appendTailStrokesToAtlasAggregate,
  createDeletedSnapshotStrokeRecord,
  isSnapshotSeedStroke
} from "./atlas-aggregates.js?v=1";
import {
  buildGalleryStrollStopPool,
  createStrollStallMonitor,
  pushVisitedSectorCooldown,
  resolveSectorKeyForWorldPoint,
  selectNextGalleryStrollStop
} from "./stroll-planner.js?v=1";
import {
  computeOpacityStep,
  createWheelGestureController,
  formatBrushSizeValue,
  formatOpacityValue,
  stepBrushSizeByNotches
} from "./wheel-controls.js?v=1";
import {
  ALL_PIGMENTS,
  ATELIER_PIGMENTS,
  ATELIER_TOOLS,
  BLEND_MODES,
  DRAFTING_GUIDE_TYPES,
  DRAFTING_KIT_TOOLS,
  DRAWING_TOOLS,
  GRID_STYLES,
  MASTER_PIGMENTS,
  MAX_STROKES_PER_HOUR,
  STENCIL_SHAPES,
  STREET_KIT_TOOLS,
  STUDIO_SURFACE_TONES,
  SpatialStrokeIndex,
  WALL_SECTOR_SIZE,
  WallTileCache,
  argbToRgba,
  beginDraftingGuideSnap,
  chunkIdFor,
  computeDraftingGuideHandles,
  computeMinimapFitBounds,
  computeStencilScreenHandles,
  drawActiveDraftingGuideOverlay,
  drawActiveStencilOverlay,
  drawArtistThumbnail,
  drawDraftOpaqueSegments,
  drawDraftSpraySlice,
  drawHighlightHalo,
  drawInfiniteWallSurface,
  drawMinimap,
  drawStrokeTactile,
  findContiguousStrokeIds,
  findNearestStroke,
  findStrokesInRect,
  isDraftingKitUnlocked,
  isMasterPaletteUnlocked,
  isMasterPigment,
  isStreetKitUnlocked,
  isToolUnlocked,
  masterPaletteProgress,
  parseSector,
  projectDraftingGuidePoints,
  renderNibPreview,
  sanitizeCustomArtistName,
  sanitizeDraftingGuide,
  sanitizeStencil,
  sectorCoord,
  snapAngleWithMagnet,
  studioSurfaceToneById,
  toolById,
  toolProgress
} from "./renderer.js?v=55";

const WEB_BUNDLE_REV = (() => {
  try {
    const rev = new URL(import.meta.url).searchParams.get("v");
    return rev ? `r${rev}` : "dev";
  } catch {
    return "dev";
  }
})();
const STORAGE_KEY = "pubwall_web_state_v1";
const STROKE_CACHE_KEY = "pubwall_stroke_cache_v1";
const STUDIO_CACHE_PREFIX = "pubwall_studio_cache_v1_";
const RECENT_MARKS_KEY = "pubwall_recent_marks_v1";
const WALL_SEED_URL = "./archive/wall-seed.json";
const WALL_SEED_INDEX_URL = "./archive/seed-index.json";
const WALL_SEED_ARCHIVE_BASE_URL = "./archive";
const WALL_ARCHIVE_INDEX_URL = "./archive/index.json";
const SEED_CHUNK_FETCH_CONCURRENCY = 6;
const SEED_CHUNK_MAX_BATCH = 24;
const SEED_CHUNK_DEBOUNCE_MS = 120;
const WALL_CACHE_IDB_NAME = "pubwall_wall_cache_v1";
const WALL_CACHE_IDB_VERSION = 2;
const WALL_CACHE_IDB_LEGACY_STORE = "snapshots";
const WALL_CACHE_IDB_STROKES_STORE = "strokes";
const WALL_CACHE_IDB_META_STORE = "meta";
const WALL_CACHE_IDB_KEY = "public_wall";
const WALL_CACHE_META_VERSION = 3;
const WALL_SEED_CHECK_COOLDOWN_MS = 5 * 60 * 1000;
const WALL_SEED_REFRESH_MS = 4 * 60 * 60 * 1000;
const ADMIRES_REFRESH_MS = 5 * 60 * 1000;
const NAV_TIP_KEY = "pubwall_nav_tip_dismissed_v1";
const SIGNIN_NUDGE_DISMISSED_KEY = "pubwall_signin_nudge_dismissed_v1";
const SIGNIN_NUDGE_DISMISSED_AT_KEY = "pubwall_signin_nudge_dismissed_at_v2";
const SIGNIN_NUDGE_COOLDOWN_MS = 60 * 60 * 1000; // Re-remind once per hour while actively drawing locally
const MINIMAP_POS_KEY = "pubwall_minimap_pos_v1";
const GRID_STYLE_KEY = "pubwall_grid_style_v1";
const POSTCARD_PREFS_KEY = "pubwall_postcard_prefs_v1";
const CLOUD_SESSION_HINT_KEY = "pubwall_cloud_session_hint_v1";
const COOKIE_NAME = "pubwall_device_id";
const MAX_LOCAL_STROKES = 400;
const MIN_ZOOM = 0.2;
const MAX_ZOOM = 6.0;
const WORLD_LIMIT = 950000;
const MAX_FRONTIER_SECTORS = 3;

// --- Cookie & Local Storage Store ---
function readCookie(name) {
  const match = document.cookie.split("; ").find((row) => row.startsWith(`${name}=`));
  return match ? decodeURIComponent(match.split("=")[1]) : "";
}

function writeCookie(name, value, days = 365) {
  const expires = new Date(Date.now() + days * 86400000).toUTCString();
  document.cookie = `${name}=${encodeURIComponent(value)}; expires=${expires}; path=/; SameSite=Lax`;
}

function generateDeviceId() {
  const bytes = new Uint8Array(12);
  if (window.crypto && window.crypto.getRandomValues) {
    window.crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
  }
  return "web_" + Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function currentHourBucket(now = Date.now()) {
  return Math.floor(now / 3600000);
}

function secondsUntilNextHour(now = Date.now()) {
  const elapsed = Math.floor(now / 1000) % 3600;
  return Math.max(1, 3600 - elapsed);
}

function formatCountdown(sec) {
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return m > 0 ? `${m}m ${String(s).padStart(2, "0")}s` : `${s}s`;
}

function utcDateString(now = Date.now()) {
  return new Date(now).toISOString().slice(0, 10);
}

function yesterdayUtcDateString(now = Date.now()) {
  return utcDateString(now - 86400000);
}

function loadLocalStore() {
  let deviceId = readCookie(COOKIE_NAME);
  let parsed = null;
  try {
    parsed = JSON.parse(localStorage.getItem(STORAGE_KEY) || "null");
  } catch {
    parsed = null;
  }
  if (!deviceId) {
    deviceId = parsed?.deviceId || generateDeviceId();
    writeCookie(COOKIE_NAME, deviceId);
  }
  const rawLocalName = parsed?.profile?.artistName || "Local Artist";
  const safeLocalName = sanitizeCustomArtistName(rawLocalName, "Local Artist");
  const profile = {
    userId: deviceId,
    artistName: safeLocalName,
    totalStrokes: Number(parsed?.profile?.totalStrokes || 0),
    activeDays: Number(parsed?.profile?.activeDays || 0),
    currentStreak: Number(parsed?.profile?.currentStreak || 0),
    longestStreak: Number(parsed?.profile?.longestStreak || 0),
    lastActiveDay: parsed?.profile?.lastActiveDay || "",
    hourBucket: Number(parsed?.profile?.hourBucket || 0),
    strokesThisHour: Number(parsed?.profile?.strokesThisHour || 0),
    selectedTool: parsed?.profile?.selectedTool || "graphite_pencil",
    selectedColor: Number(parsed?.profile?.selectedColor || ATELIER_PIGMENTS[0].argb),
    lastViewportX: Number(parsed?.profile?.lastViewportX || 0),
    lastViewportY: Number(parsed?.profile?.lastViewportY || 0),
    lastViewportZoom: Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Number(parsed?.profile?.lastViewportZoom || 1))),
    blockedUserIds: [],
    guidelinesAccepted: Boolean(parsed?.profile?.guidelinesAccepted)
  };
  const strokes = Array.isArray(parsed?.strokes)
    ? parsed.strokes.map((s) => ({
        ...s,
        authorName: sanitizeCustomArtistName(s.authorName || safeLocalName, "Local Artist")
      }))
    : [];
  const rawPerf = parsed?.perfSettings || {};
  const perfSettings = {
    liveWallStream: rawPerf.liveWallStream !== false,
    liveAdmiresStream: rawPerf.liveAdmiresStream !== false,
    animationsEnabled: rawPerf.animationsEnabled !== false,
    floatingNibsEnabled: rawPerf.floatingNibsEnabled !== false,
    richSurfaceGrain: rawPerf.richSurfaceGrain !== false,
    frostedOverlays: rawPerf.frostedOverlays !== false,
    frontierSpawnEveryVisit: Boolean(rawPerf.frontierSpawnEveryVisit),
    studioSoundEnabled: Boolean(rawPerf.studioSoundEnabled),
    studioSoundVolume: Number.isFinite(Number(rawPerf.studioSoundVolume))
      ? Math.max(0.05, Math.min(1, Number(rawPerf.studioSoundVolume)))
      : 0.65
  };
  const hasSavedViewport =
    Boolean(parsed?.hasSavedViewport) ||
    profile.totalStrokes > 0 ||
    Math.abs(profile.lastViewportX) > 1 ||
    Math.abs(profile.lastViewportY) > 1;
  const bookmarks = Array.isArray(parsed?.bookmarks)
    ? parsed.bookmarks
        .filter((b) => b && typeof b.id === "string" && Number.isFinite(Number(b.x)) && Number.isFinite(Number(b.y)))
        .slice(0, 30)
        .map((b) => ({
          id: b.id,
          label: String(b.label || "Pinned Spot").slice(0, 32),
          x: Number(b.x),
          y: Number(b.y),
          zoom: Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Number(b.zoom) || 1)),
          chunkId: String(b.chunkId || chunkIdFor(Number(b.x), Number(b.y)))
        }))
    : [];
  return {
    deviceId,
    profile,
    strokes,
    publishedIds: Array.isArray(parsed?.publishedIds) ? parsed.publishedIds : [],
    perfSettings,
    hasSavedViewport,
    bookmarks
  };
}

function saveLocalStore(store) {
  writeCookie(COOKIE_NAME, store.deviceId);
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(store));
  } catch {
    // Trim oldest local strokes if storage quota is tight
    store.strokes = store.strokes.slice(-150);
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(store)); } catch { /* ignore */ }
  }
}

function simplifyPoints(rawPts) {
  if (!rawPts.length) return [];
  const clampCoord = (v) => Math.max(-999000, Math.min(999000, Number(v) || 0));
  const clampPressure = (p) => (typeof p === "number" && Number.isFinite(p) && p >= 0 ? Math.max(0.05, Math.min(1, p)) : -1);
  const clamped = rawPts.map((pt) => ({ x: clampCoord(pt.x), y: clampCoord(pt.y), p: clampPressure(pt.p) }));
  const deduped = [clamped[0]];
  for (let i = 1; i < clamped.length; i++) {
    const prev = deduped[deduped.length - 1];
    const curr = clamped[i];
    if (Math.hypot(curr.x - prev.x, curr.y - prev.y) >= 1.4) deduped.push(curr);
  }
  if (deduped.length === 1) {
    deduped.push({ x: clampCoord(deduped[0].x + 1.5), y: clampCoord(deduped[0].y + 0.8), p: deduped[0].p });
  }
  if (deduped.length <= 240) return deduped;
  const out = [];
  const step = (deduped.length - 1) / 239;
  for (let i = 0; i < 240; i++) {
    out.push(deduped[Math.min(deduped.length - 1, Math.round(i * step))]);
  }
  return out;
}

/**
 * Extracts a compact quantized pressure array ONLY when real varying stylus pressure was recorded.
 * Mouse and finger strokes return null so Firestore documents stay zero-overhead.
 */
function extractPressureArray(preparedPts) {
  if (!Array.isArray(preparedPts) || preparedPts.length < 2) return null;
  let validCount = 0;
  let minP = 1;
  let maxP = 0;
  for (const pt of preparedPts) {
    if (typeof pt.p === "number" && pt.p >= 0) {
      validCount += 1;
      if (pt.p < minP) minP = pt.p;
      if (pt.p > maxP) maxP = pt.p;
    }
  }
  if (validCount < 2) return null;
  const varies = (maxP - minP) >= 0.03 || (Math.abs(minP - 0.5) >= 0.04 && Math.abs(minP - 1.0) >= 0.04);
  if (!varies) return null;
  return preparedPts.map((pt) => Number((pt.p >= 0 ? pt.p : 0.5).toFixed(2)));
}

function loadAllRecentMarks() {
  try {
    const raw = localStorage.getItem(RECENT_MARKS_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" ? parsed : {};
  } catch {
    return {};
  }
}

function currentMarksSpaceKey() {
  return isInPrivateStudio() ? `studio:${state.activeSpace}` : "public";
}

const MAX_RECENT_MARKS = 5;

function activeRecentMarks() {
  const all = loadAllRecentMarks();
  const list = all[currentMarksSpaceKey()];
  return Array.isArray(list) ? list.slice(0, MAX_RECENT_MARKS) : [];
}

function recordRecentMark(cx, cy, zoom, toolId) {
  try {
    const all = loadAllRecentMarks();
    const key = currentMarksSpaceKey();
    const list = Array.isArray(all[key]) ? [...all[key]] : [];
    const now = Date.now();
    const sx = sectorCoord(cx);
    const sy = sectorCoord(cy);
    const existingIdx = list.findIndex((m) => Math.hypot((m.x || 0) - cx, (m.y || 0) - cy) <= 480);
    if (existingIdx >= 0) {
      const prev = list[existingIdx];
      list.splice(existingIdx, 1);
      list.unshift({
        ...prev,
        x: Math.round(cx),
        y: Math.round(cy),
        zoom: Number(Math.max(0.25, Math.min(2.5, zoom || 1)).toFixed(2)),
        chunkId: `c_${sx}_${sy}`,
        toolId: toolId || prev.toolId || "graphite_pencil",
        strokeCount: (prev.strokeCount || 1) + 1,
        updatedAtMs: now
      });
    } else {
      list.unshift({
        id: `mk_${now}_${Math.floor(100 + Math.random() * 899)}`,
        x: Math.round(cx),
        y: Math.round(cy),
        zoom: Number(Math.max(0.25, Math.min(2.5, zoom || 1)).toFixed(2)),
        chunkId: `c_${sx}_${sy}`,
        toolId: toolId || "graphite_pencil",
        strokeCount: 1,
        updatedAtMs: now
      });
    }
    all[key] = list.slice(0, MAX_RECENT_MARKS);
    localStorage.setItem(RECENT_MARKS_KEY, JSON.stringify(all));
  } catch {
    // Ignore storage quota errors
  }
}

function formatRelativeMarkTime(tsMs) {
  const diffSec = Math.max(0, Math.floor((Date.now() - (Number(tsMs) || 0)) / 1000));
  if (diffSec < 45) return "Just now";
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHr = Math.floor(diffMin / 60);
  if (diffHr < 24) return `${diffHr}h ago`;
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay < 30) return `${diffDay}d ago`;
  return new Date(tsMs).toLocaleDateString(undefined, { month: "short", day: "numeric" });
}

const MEDIUM_SETTINGS_KEY = "pubwall_medium_settings_v1";
const MAX_REDO_STACK = 30;

function loadAllMediumSettings() {
  try {
    const raw = localStorage.getItem(MEDIUM_SETTINGS_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
  } catch {
    return {};
  }
}

let mediumSettingsMap = loadAllMediumSettings();

function clampMediumSettings(tool, raw) {
  const minW = Number(tool?.minWidth) || 1;
  const maxW = Number(tool?.maxWidth) || 32;
  const defW = Number(tool?.defaultWidth) || 4;
  const defO = Number(tool?.defaultOpacity) || 0.85;
  const width = Number.isFinite(Number(raw?.width))
    ? Math.max(minW, Math.min(maxW, Number(raw.width)))
    : defW;
  const opacity = Number.isFinite(Number(raw?.opacity))
    ? Math.max(0.15, Math.min(1, Number(raw.opacity)))
    : defO;
  const blend = BLEND_MODES.some((m) => m.id === raw?.blend) ? raw.blend : "normal";
  return { width, opacity, blend };
}

function getMediumSettings(tool) {
  if (!tool) return { width: 4, opacity: 0.85, blend: "normal" };
  return clampMediumSettings(tool, mediumSettingsMap[tool.id]);
}

function isMediumCustomized(tool, width, opacity, blend) {
  if (!tool) return false;
  return (
    Math.abs(Number(width) - Number(tool.defaultWidth)) > 0.05 ||
    Math.abs(Number(opacity) - Number(tool.defaultOpacity)) > 0.005 ||
    (blend || "normal") !== "normal"
  );
}

function persistMediumSettingsMap() {
  try {
    if (Object.keys(mediumSettingsMap).length === 0) {
      localStorage.removeItem(MEDIUM_SETTINGS_KEY);
    } else {
      localStorage.setItem(MEDIUM_SETTINGS_KEY, JSON.stringify(mediumSettingsMap));
    }
  } catch {
    // Ignore storage quota errors
  }
}

function saveMediumSettings(tool, width, opacity, blend) {
  if (!tool) return;
  const clamped = clampMediumSettings(tool, { width, opacity, blend });
  if (!isMediumCustomized(tool, clamped.width, clamped.opacity, clamped.blend)) {
    if (tool.id in mediumSettingsMap) {
      delete mediumSettingsMap[tool.id];
      persistMediumSettingsMap();
    }
    return;
  }
  mediumSettingsMap[tool.id] = {
    width: Number(clamped.width.toFixed(2)),
    opacity: Number(clamped.opacity.toFixed(3)),
    blend: clamped.blend
  };
  persistMediumSettingsMap();
}

function clearAllMediumSettings() {
  mediumSettingsMap = {};
  persistMediumSettingsMap();
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

// --- Application State ---
const localStore = loadLocalStore();
const cloud = new CloudWallBridge();
const initialSelectedTool = toolById(localStore.profile.selectedTool);
const initialMediumSettings = getMediumSettings(initialSelectedTool);

// Parse optional shareable spot link query params (?x=420&y=-180&z=1.2)
const urlSpot = (() => {
  try {
    const params = new URLSearchParams(window.location.search);
    if (!params.has("x") || !params.has("y")) return null;
    const x = Number(params.get("x"));
    const y = Number(params.get("y"));
    const zRaw = params.has("z") ? Number(params.get("z")) : 1;
    if (!Number.isFinite(x) || !Number.isFinite(y)) return null;
    const z = Number.isFinite(zRaw) ? Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zRaw)) : 1;
    return {
      centerX: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, x)),
      centerY: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, y)),
      zoom: z
    };
  } catch {
    return null;
  }
})();

// Parse optional Private Studio invite query param (?studioInvite=CODE or ?invite=CODE)
const urlStudioInvite = (() => {
  try {
    const params = new URLSearchParams(window.location.search);
    const raw = params.get("studioInvite") || params.get("invite") || "";
    const cleaned = raw.trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
    return cleaned.length >= 6 && cleaned.length <= 16 ? cleaned : "";
  } catch {
    return "";
  }
})();

const state = {
  user: null,
  cloudProfile: null,
  restoringSession: (() => {
    try { return Boolean(cloud.configured && localStorage.getItem(CLOUD_SESSION_HINT_KEY) === "1"); } catch { return false; }
  })(),
  restoringSessionTimer: null,
  cloudStrokes: [],
  sectorCache: new Map(), // chunkId -> strokes[] (LRU capped at 48 sectors)
  pendingSectorFetches: new Set(),
  activeSectorStrokes: [],
  deletedCloudStrokeIds: new Set(),
  deletedSnapshotStrokesById: new Map(), // id -> { id, chunkId, seedChunkKey, userId, createdAtMs, seedGeneratedAt }
  deletedSnapshotRevision: 0,
  mergedCloudStrokes: [],
  sectorLoadTimer: null,
  cloudBookmarks: [],
  activeSpace: "public", // "public" | studioId
  myStudios: [],
  adminAllStudios: [],
  studioStrokes: [],
  studioBookmarks: [],
  studioWatermarkMs: 0,
  savedPublicCamera: null,
  savedStudioCameras: new Map(),
  managingStudioId: null,
  confirmDeleteStudioId: null,
  studioCreateName: "",
  studioCreateTone: "limestone",
  studioJoinCode: urlStudioInvite,
  studioBusy: false,
  pendingStudioInviteCode: urlStudioInvite,
  pendingStudioInvitePrompted: false,
  admireCountByStroke: new Map(),
  admiredStrokeIds: new Set(),
  totalAdmiresReceived: 0,
  strokeAdmireCache: new Map(), // strokeId -> { count, admiredByMe, uid, fetchedAtMs }
  strokeAdmireInFlight: new Set(), // strokeIds currently loading
  artistAdmireCache: new Map(), // artistUid -> { count, fetchedAtMs }
  artistAdmireInFlight: new Set(), // artistUids currently loading
  isRefreshingWall: false,
  showPinComposer: false,
  showAtlasWarp: false,
  atlasWarpX: "",
  atlasWarpY: "",
  atlasWarpError: "",
  mode: "draw", // "draw" | "pan" | "zoom"
  wallGazer: false,
  gazerHudHidden: false,
  gazerHudHintTimer: null,
  selectedTool: initialSelectedTool,
  selectedColor: localStore.profile.selectedColor,
  strokeWidth: initialMediumSettings.width,
  strokeOpacity: initialMediumSettings.opacity,
  selectedBlendMode: initialMediumSettings.blend,
  redoStack: [],
  activeStencil: null,
  activeGuide: null,
  activeKitTab: initialSelectedTool.isSecretKit
    ? "street"
    : initialSelectedTool.isDraftingKit
      ? "drafting"
      : "atelier",
  camera: urlSpot ? { ...urlSpot } : {
    centerX: localStore.profile.lastViewportX,
    centerY: localStore.profile.lastViewportY,
    zoom: localStore.profile.lastViewportZoom
  },
  hasUrlSpot: Boolean(urlSpot),
  hasUserMovedCamera: false,
  hasAppliedFrontierSpawn: false,
  pendingFrontierSpawn: !urlSpot && (localStore.perfSettings.frontierSpawnEveryVisit || !localStore.hasSavedViewport),
  showMinimap: false,
  showPigments: false,
  draftPoints: [],
  draftSeed: 1,
  zoomBox: null,
  selectionBox: null,
  selectedArea: null,
  inspectedArtist: null,
  inspectedStroke: null,
  inspectedToolName: "",
  inspectedIsSelf: false,
  newlyUnlockedTool: null,
  newlyUnlockedMasterPigments: false,
  notice: null,
  noticeTimer: null,
  viewportSaveTimer: null,
  cloudPrefSyncTimer: null,
  pendingCloudPrefs: null,
  lastSyncedCloudViewport: null,
  bgSleepTimer: null,
  listenersSleeping: false,
  cameraGlideRaf: null,
  minimapTransform: null,
  knownCloudIds: null,
  knownStudioIds: null,
  freshPulses: [],
  freshPulseRaf: null,
  presenceRaf: null,
  presenceLastTickMs: 0,
  activeModal: null, // "studio" | "atlas" | "shortcuts" | "archive" | "safety" | "admin" | ...
  atlasTab: "auto", // "auto" | "marks" | "corners" | "sectors"
  stylusDetected: false,
  galleryStroll: false,
  galleryStrollTimer: null,
  galleryStrollVisited: [],
  strollHudAutoHidden: false,
  strollHudIdleTimer: null,
  reportTarget: null,
  blockTarget: null,
  modDeleteStrokeTarget: null,
  deleteAreaTarget: null,
  modPurgeArtistTarget: null,
  staffRole: "none", // "none" | "moderator" | "admin"
  wallIsCapped: false,
  wallWatermarkMs: 0,
  wallSeedMode: "monolithic", // "chunked" | "monolithic"
  wallSeedIndex: null,
  wallSeedChunksById: new Map(), // chunkId -> seed-index chunk entry
  loadedSeedChunkHashes: new Map(), // chunkId -> immutable content hash persisted & hydrated
  pendingSeedChunkFetches: new Set(),
  seedChunkLoadTimer: null,
  wallSeedGeneratedAt: "",
  wallSeedStrokeCount: 0,
  wallSeedCheckedAtMs: 0,
  needsSeedReconcile: false,
  wallCacheSaveTimer: null,
  serverQuotaExceeded: false,
  serverQuotaDismissed: false,
  sessionLocalStrokes: 0,
  signInNudgeDismissedAtMs: (() => {
    try {
      const raw = Number(localStorage.getItem(SIGNIN_NUDGE_DISMISSED_AT_KEY) || "0");
      return Number.isFinite(raw) && raw > 0 ? raw : 0;
    } catch {
      return 0;
    }
  })(),
  authModalReason: "default", // "default" | "publish" | "admire" | "private_studios" | "studio"
  authTab: "signin", // "signin" | "signup" | "reset"
  authEmail: "",
  authPassword: "",
  authArtistName: "",
  authShowPassword: false,
  authBusy: false,
  authError: "",
  authInfo: "",
  deleteReauthPassword: "",
  deleteError: "",
  studioLinkPwOpen: false,
  studioLinkBusy: false,
  studioLinkError: "",
  studioLinkSuccess: "",
  ...(() => {
    const defaults = {
      postcardFrame: "archival",
      postcardShowBrand: true,
      postcardShowCoords: true,
      postcardShowDate: true,
      postcardShowArtists: false
    };
    try {
      const raw = localStorage.getItem(POSTCARD_PREFS_KEY);
      if (!raw) return defaults;
      const p = JSON.parse(raw);
      return {
        postcardFrame: ["archival", "gallery_dark", "studio_polaroid", "borderless"].includes(p?.frame) ? p.frame : defaults.postcardFrame,
        postcardShowBrand: typeof p?.showBrand === "boolean" ? p.showBrand : defaults.postcardShowBrand,
        postcardShowCoords: typeof p?.showCoords === "boolean" ? p.showCoords : defaults.postcardShowCoords,
        postcardShowDate: typeof p?.showDate === "boolean" ? p.showDate : defaults.postcardShowDate,
        postcardShowArtists: typeof p?.showArtists === "boolean" ? p.showArtists : defaults.postcardShowArtists
      };
    } catch {
      return defaults;
    }
  })(),
  svgExportData: null,
  deleteBusy: false,
  adminReports: [],
  adminArtists: [],
  staffMembers: [],
  artistAlertStatus: null,
  adminTab: "reports", // "reports" | "artists" | "staff"
  adminSearch: "",
  archiveLoading: false,
  archiveError: null,
  archiveManifest: null,
  timelapseIndex: 0,
  timelapsePlaying: false,
  timelapseSpeedStep: 0,
  timelapseTimer: null,
  exporting4k: false,
  showNavTip: (() => {
    try { return localStorage.getItem(NAV_TIP_KEY) !== "1"; } catch { return true; }
  })(),
  gridStyle: (() => {
    try {
      const saved = localStorage.getItem(GRID_STYLE_KEY);
      return GRID_STYLES.some((g) => g.id === saved) ? saved : "square";
    } catch {
      return "square";
    }
  })()
};

const MINIMAP_ZOOM_MIN = 0.35;
const MINIMAP_DEFAULT_ZOOM = 14;
const MINIMAP_ZOOM_MAX = 28;

const minimapView = {
  zoom: MINIMAP_DEFAULT_ZOOM,
  custom: false,
  initialized: false,
  centerX: 0,
  centerY: 0,
  baseHalfW: 1300,
  baseHalfH: 900,
  expanded: false,
  hoverViewport: false
};

const minimapDrag = {
  active: false,
  mode: null, // "drag-viewport" | "pending-outside" | "scrub-viewport" | "pan-map" | "pinch"
  pointerId: null,
  bounds: null,
  transform: null,
  grabOffsetWorldX: 0,
  grabOffsetWorldY: 0,
  startMx: 0,
  startMy: 0,
  startWx: 0,
  startWy: 0,
  lastMx: 0,
  lastMy: 0,
  panStartCenterX: 0,
  panStartCenterY: 0,
  edgePanRaf: null,
  edgePanLastTs: 0,
  pointers: new Map(),
  pinchPrevMidX: 0,
  pinchPrevMidY: 0,
  pinchPrevDist: 0
};

function perfSettings() {
  return localStore.perfSettings;
}

function isSlowConnectionMode(p = localStore.perfSettings) {
  return !p.liveWallStream && !p.liveAdmiresStream && !p.animationsEnabled && !p.richSurfaceGrain;
}

function activePrivateStudio() {
  if (state.activeSpace === "public") return null;
  return state.myStudios.find((s) => s.id === state.activeSpace) || null;
}

function isInPrivateStudio() {
  return Boolean(activePrivateStudio());
}

function activeSurfaceTone() {
  const studio = activePrivateStudio();
  return studio ? studioSurfaceToneById(studio.surfaceTone).id : "limestone";
}

function myStudioRole(studio = activePrivateStudio()) {
  if (!studio || !state.user) return null;
  if (studio.ownerId === state.user.uid) return "owner";
  return studio.memberRoles?.[state.user.uid] === "visitor" ? "visitor" : "collaborator";
}

function isStudioOwner(studio = activePrivateStudio()) {
  return Boolean(studio && state.user && studio.ownerId === state.user.uid);
}

function isStudioGrace(studio = activePrivateStudio()) {
  return Boolean(studio && studio.leaseStatus === "grace");
}

function isCurrentSpaceReadOnly() {
  const studio = activePrivateStudio();
  if (!studio) return false;
  if (studio.leaseStatus === "grace") return true;
  return myStudioRole(studio) === "visitor";
}

function allToolsUnlockedInCurrentSpace() {
  const studio = activePrivateStudio();
  return Boolean(studio && !isCurrentSpaceReadOnly());
}

function ownedStudioCount() {
  if (!state.user) return 0;
  return state.myStudios.filter((s) => s.ownerId === state.user.uid).length;
}

function totalLeaseSlots() {
  const p = activeProfile();
  return Math.max(0, Math.min(MAX_STUDIO_LEASE_SLOTS, Math.floor(Number(p?.studioLeaseSlots || 0))));
}

function remainingLeaseSlots() {
  return Math.max(0, totalLeaseSlots() - ownedStudioCount());
}

function canCreateNewStudio() {
  if (!state.user) return false;
  if (isAdminUser()) return true;
  return remainingLeaseSlots() > 0;
}

function formatGraceDaysRemaining(studio) {
  if (!studio || !studio.graceEndsAtMs) return 90;
  return Math.max(1, Math.ceil((studio.graceEndsAtMs - Date.now()) / 86400000));
}

function buildStudioInviteLink(inviteCode) {
  const base = `${window.location.origin}${window.location.pathname}`;
  return `${base}?studioInvite=${encodeURIComponent(inviteCode)}`;
}

function loadStudioCache(studioId) {
  try {
    const raw = localStorage.getItem(`${STUDIO_CACHE_PREFIX}${studioId}`);
    if (!raw) return { watermarkMs: 0, strokes: [] };
    const parsed = JSON.parse(raw);
    const strokes = Array.isArray(parsed?.strokes) ? parsed.strokes.filter((s) => s && s.id) : [];
    const watermarkMs = Number(parsed?.watermarkMs || 0);
    return { watermarkMs: Number.isFinite(watermarkMs) ? watermarkMs : 0, strokes };
  } catch {
    return { watermarkMs: 0, strokes: [] };
  }
}

function saveStudioCache(studioId, strokes, watermarkMs) {
  if (!studioId) return;
  try {
    const trimmed = strokes.slice(-WALL_GLOBAL_LIMIT);
    localStorage.setItem(
      `${STUDIO_CACHE_PREFIX}${studioId}`,
      JSON.stringify({ watermarkMs: Number(watermarkMs || 0), strokes: trimmed })
    );
  } catch {
    // Ignore localStorage quota errors
  }
}

function ingestStudioStrokeDelta(studioId, { addedOrModified = [], removedIds = [], isBootstrap = false }) {
  if (state.activeSpace !== studioId) return;
  if (state.serverQuotaExceeded) {
    state.serverQuotaExceeded = false;
    state.serverQuotaDismissed = false;
  }
  const removedSet = new Set(removedIds || []);
  let nextList;
  if (isBootstrap) {
    nextList = addedOrModified.filter((s) => s && s.id && !removedSet.has(s.id));
  } else {
    const byId = new Map();
    for (const s of state.studioStrokes) {
      if (s && s.id && !removedSet.has(s.id)) byId.set(s.id, s);
    }
    for (const s of addedOrModified) {
      if (s && s.id && !removedSet.has(s.id)) byId.set(s.id, s);
    }
    nextList = Array.from(byId.values());
  }
  const prevStudioKnown = state.knownStudioIds;
  nextList.sort((a, b) => strokeTimestampMs(a) - strokeTimestampMs(b));
  state.studioStrokes = nextList;
  state.studioWatermarkMs = computeWatermarkMs(nextList, state.studioWatermarkMs);
  saveStudioCache(studioId, nextList, state.studioWatermarkMs);
  const studioIds = new Set(nextList.map((s) => s.id));
  if (
    prevStudioKnown === null ||
    isBootstrap ||
    !perfSettings().animationsEnabled ||
    !perfSettings().liveWallStream ||
    perfSettings().floatingNibsEnabled === false
  ) {
    state.knownStudioIds = studioIds;
  } else {
    const myId = state.user ? state.user.uid : localStore.deviceId;
    const nowMs = Date.now();
    const newlyArrived = addedOrModified.filter(
      (s) => s && s.id && !prevStudioKnown.has(s.id) && s.userId !== myId && isFreshLiveStroke(s, nowMs)
    );
    state.knownStudioIds = studioIds;
    if (newlyArrived.length > 0) {
      if (presenceOverlay.ingestStrokes(newlyArrived, nowMs, sanitizeCustomArtistName)) {
        ensurePresenceLoop();
      }
    }
  }
  renderCanvas();
  renderHUD();
}

function attachActiveStudioListeners(studioId) {
  if (!cloud.configured || !cloud.initialized || !studioId) return;
  const uid = state.user ? state.user.uid : null;
  if (perfSettings().liveWallStream) {
    cloud.subscribeStudioStrokesDelta(
      studioId,
      state.studioWatermarkMs,
      uid,
      (delta) => ingestStudioStrokeDelta(studioId, delta),
      (err) => {
        if (!handlePotentialServerQuotaError(err)) {
          showNotice(err?.message || "Unable to sync studio wall.");
        }
      }
    );
  } else {
    cloud.detachStudioStrokesListener();
    cloud.fetchStudioStrokesDeltaOnce(studioId, state.studioWatermarkMs, uid)
      .then(({ strokes, isBootstrap }) => {
        ingestStudioStrokeDelta(studioId, { addedOrModified: strokes, removedIds: [], isBootstrap });
      })
      .catch((err) => handlePotentialServerQuotaError(err));
  }
  cloud.subscribeStudioBookmarks(
    studioId,
    (bookmarks) => {
      if (state.activeSpace !== studioId) return;
      state.studioBookmarks = bookmarks;
      if (state.activeModal === "atlas") renderModal({ liveUpdate: true });
    },
    () => {}
  );
}

function applyMediumSettings(tool) {
  const remembered = getMediumSettings(tool);
  state.strokeWidth = remembered.width;
  state.strokeOpacity = remembered.opacity;
  state.selectedBlendMode = remembered.blend;
}

function clampPublicSelectionIfNeeded() {
  const p = activeProfile();
  if (!isToolUnlocked(state.selectedTool, p.totalStrokes, p.activeDays)) {
    state.selectedTool = toolById(p.selectedTool || "graphite_pencil");
    if (!isToolUnlocked(state.selectedTool, p.totalStrokes, p.activeDays)) {
      state.selectedTool = toolById("graphite_pencil");
    }
    applyMediumSettings(state.selectedTool);
  }
  if (!isStreetKitUnlocked(p.totalStrokes)) {
    if (state.activeKitTab === "street") state.activeKitTab = "atelier";
    state.activeStencil = null;
  }
  if (!isDraftingKitUnlocked(p.totalStrokes)) {
    if (state.activeKitTab === "drafting") state.activeKitTab = "atelier";
    state.activeGuide = null;
  }
  if (isMasterPigment(state.selectedColor) && !isMasterPaletteUnlocked(p.totalStrokes, p.activeDays)) {
    state.selectedColor = ATELIER_PIGMENTS[0].argb;
  }
}

function enterPublicWall(announce = true) {
  const wasTvPainters = tvPainters.isOpen();
  if (wasTvPainters) tvPainters.close();
  if (state.activeSpace !== "public") {
    state.savedStudioCameras.set(state.activeSpace, { ...state.camera });
    cloud.detachStudioListeners();
    state.activeSpace = "public";
    state.studioStrokes = [];
    state.studioBookmarks = [];
    state.studioWatermarkMs = 0;
    state.knownStudioIds = null;
    state.redoStack = [];
    wallTileCache.clear();
    clearPresenceOverlay();
    clearCanvasSelection();
    state.draftPoints = [];
    clampPublicSelectionIfNeeded();
    if (state.savedPublicCamera) {
      state.camera = { ...state.savedPublicCamera };
    }
    syncWallSubscription();
    if (announce) showNotice("Returned to the Public Wall");
  } else if (wasTvPainters && announce) {
    showNotice("Returned to the Public Wall");
  }
  renderCanvas();
  renderHUD();
}

function enterPrivateStudio(studioId, announce = true) {
  const studio = state.myStudios.find((s) => s.id === studioId);
  if (!studio) return;
  if (tvPainters.isOpen()) tvPainters.close();
  flushPendingCloudPrefs();
  if (state.activeSpace === "public") {
    state.savedPublicCamera = { ...state.camera };
    cloud.detachWallListener();
  } else if (state.activeSpace !== studioId) {
    state.savedStudioCameras.set(state.activeSpace, { ...state.camera });
    cloud.detachStudioListeners();
  }
  state.activeSpace = studioId;
  state.knownStudioIds = null;
  state.redoStack = [];
  wallTileCache.clear();
  clearPresenceOverlay();
  clearCanvasSelection();
  state.draftPoints = [];
  const cached = loadStudioCache(studioId);
  state.studioStrokes = cached.strokes;
  state.studioWatermarkMs = cached.watermarkMs;
  state.studioBookmarks = [];
  const savedCam = state.savedStudioCameras.get(studioId);
  state.camera = savedCam ? { ...savedCam } : { centerX: 0, centerY: 0, zoom: 1 };
  if (isCurrentSpaceReadOnly() && state.mode === "draw") {
    state.mode = "pan";
  }
  attachActiveStudioListeners(studioId);
  if (announce) {
    showNotice(
      isStudioGrace(studio)
        ? `Opened "${studio.name}" (90-day grace period · read-only)`
        : myStudioRole(studio) === "visitor"
          ? `Visiting "${studio.name}" (read-only)`
          : `Entered "${studio.name}" · All tools & unlimited ink unlocked`
    );
  }
  renderCanvas();
  renderHUD();
}

function activeBookmarks() {
  if (isInPrivateStudio()) return state.studioBookmarks;
  return state.user ? state.cloudBookmarks : localStore.bookmarks;
}

function clearAdmireCachesAndState() {
  state.admireCountByStroke = new Map();
  state.admiredStrokeIds = new Set();
  state.totalAdmiresReceived = 0;
  state.strokeAdmireCache = new Map();
  state.strokeAdmireInFlight = new Set();
  state.artistAdmireCache = new Map();
  state.artistAdmireInFlight = new Set();
}

function resetUserAdmireStateOnSignOut() {
  state.admiredStrokeIds = new Set();
  state.totalAdmiresReceived = 0;
  state.artistAdmireCache = new Map();
  state.artistAdmireInFlight = new Set();
  // Preserve public per-stroke counts while clearing user-specific admiredByMe flags
  const nextCache = new Map();
  for (const [strokeId, entry] of state.strokeAdmireCache.entries()) {
    nextCache.set(strokeId, {
      count: entry.count,
      admiredByMe: false,
      uid: null,
      fetchedAtMs: entry.fetchedAtMs
    });
  }
  state.strokeAdmireCache = nextCache;
}

// Lazy-loaded Studio Audio facade (avoids parsing studio-audio.js on startup; loads on first enabled sound interaction)
const studioAudio = (() => {
  let engine = null;
  let loadPromise = null;
  let volume = 0.65;
  let enabled = false;
  let strokeActive = false;

  const ensureEngine = () => {
    if (engine) return Promise.resolve(engine);
    if (!loadPromise) {
      loadPromise = import("./studio-audio.js?v=44")
        .then((mod) => {
          const instance = new mod.StudioSoundEngine();
          instance.setVolume(volume);
          instance.setEnabled(enabled);
          engine = instance;
          return instance;
        })
        .catch(() => {
          loadPromise = null;
          return null;
        });
    }
    return loadPromise;
  };

  return {
    setVolume(v) {
      volume = v;
      if (engine) engine.setVolume(v);
    },
    setEnabled(flag) {
      enabled = Boolean(flag);
      if (engine) engine.setEnabled(enabled);
    },
    beginStroke(toolId, clientX, clientY, viewW, strokeWidth) {
      if (!enabled) return;
      strokeActive = true;
      if (engine) {
        engine.beginStroke(toolId, clientX, clientY, viewW, strokeWidth);
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled && strokeActive) {
          inst.beginStroke(toolId, clientX, clientY, viewW, strokeWidth);
        }
      });
    },
    updateStroke(clientX, clientY, viewW) {
      if (engine && enabled) engine.updateStroke(clientX, clientY, viewW);
    },
    endStroke() {
      strokeActive = false;
      if (engine) engine.endStroke();
    },
    playStudioTick() {
      if (!enabled) return;
      if (engine) {
        engine.playStudioTick();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playStudioTick();
      });
    },
    playStencilTap() {
      if (!enabled) return;
      if (engine) {
        engine.playStencilTap();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playStencilTap();
      });
    },
    playCanRattle() {
      if (!enabled) return;
      if (engine) {
        engine.playCanRattle();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playCanRattle();
      });
    },
    playBrassRatchetTick(pan = 0) {
      if (!enabled) return;
      if (engine) {
        engine.playBrassRatchetTick(pan);
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playBrassRatchetTick(pan);
      });
    },
    playHardCanShake() {
      if (!enabled) return;
      if (engine) {
        engine.playHardCanShake();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playHardCanShake();
      });
    },
    playPerfectCircleChime() {
      if (!enabled) return;
      if (engine) {
        engine.playPerfectCircleChime();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playPerfectCircleChime();
      });
    },
    playCourtyardBell() {
      if (!enabled) return;
      if (engine) {
        engine.playCourtyardBell();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playCourtyardBell();
      });
    },
    playCourtyardBreeze() {
      if (!enabled) return;
      if (engine) {
        engine.playCourtyardBreeze();
        return;
      }
      ensureEngine().then((inst) => {
        if (inst && enabled) inst.playCourtyardBreeze();
      });
    },
    suspend() {
      strokeActive = false;
      if (engine) engine.suspend();
    }
  };
})();
studioAudio.setVolume(localStore.perfSettings.studioSoundVolume);
studioAudio.setEnabled(localStore.perfSettings.studioSoundEnabled);

function applyPerformanceSettings(next) {
  const prevSound = Boolean(localStore.perfSettings?.studioSoundEnabled);
  const nextSound = Boolean(next.studioSoundEnabled);
  const nextVolume = Number.isFinite(Number(next.studioSoundVolume))
    ? Math.max(0.05, Math.min(1, Number(next.studioSoundVolume)))
    : (localStore.perfSettings?.studioSoundVolume ?? 0.65);
  localStore.perfSettings = {
    liveWallStream: Boolean(next.liveWallStream),
    liveAdmiresStream: Boolean(next.liveAdmiresStream),
    animationsEnabled: Boolean(next.animationsEnabled),
    floatingNibsEnabled: next.floatingNibsEnabled !== false,
    richSurfaceGrain: Boolean(next.richSurfaceGrain),
    frostedOverlays: next.frostedOverlays !== false,
    frontierSpawnEveryVisit: Boolean(next.frontierSpawnEveryVisit),
    studioSoundEnabled: nextSound,
    studioSoundVolume: nextVolume
  };
  saveLocalStore(localStore);
  studioAudio.setVolume(nextVolume);
  studioAudio.setEnabled(nextSound);
  if (!prevSound && nextSound) {
    studioAudio.playStudioTick();
  }
  document.body.classList.toggle("no-animations", !localStore.perfSettings.animationsEnabled);
  document.body.classList.toggle("no-frosted-blur", !localStore.perfSettings.frostedOverlays);
  if (!localStore.perfSettings.animationsEnabled || !localStore.perfSettings.liveWallStream) {
    state.freshPulses = [];
    clearPresenceOverlay();
  } else if (!localStore.perfSettings.floatingNibsEnabled) {
    clearPresenceOverlay();
  }
  if (!localStore.perfSettings.animationsEnabled) {
    hudFade.wakeNow();
  }
  if (isInPrivateStudio()) {
    attachActiveStudioListeners(state.activeSpace);
  } else {
    syncWallSubscription();
  }
  syncAdmiresSubscription();
  renderCanvas();
  renderHUD();
  if (state.activeModal === "studio") renderModal();
}

if (!isToolUnlocked(state.selectedTool, localStore.profile.totalStrokes, localStore.profile.activeDays)) {
  state.selectedTool = toolById("graphite_pencil");
  applyMediumSettings(state.selectedTool);
}
if (isMasterPigment(state.selectedColor) && !isMasterPaletteUnlocked(localStore.profile.totalStrokes, localStore.profile.activeDays)) {
  state.selectedColor = ATELIER_PIGMENTS[0].argb;
}

function formatDailyResetHint(nowMs = Date.now()) {
  const nextUtcMidnight = new Date((Math.floor(nowMs / 86400000) + 1) * 86400000);
  if (nextUtcMidnight.getTimezoneOffset() === 0) {
    return "Resets 00:00 UTC";
  }
  const opts = nextUtcMidnight.getMinutes() === 0
    ? { hour: "numeric" }
    : { hour: "numeric", minute: "2-digit" };
  const localTime = nextUtcMidnight.toLocaleTimeString(undefined, opts);
  return `Resets ${localTime} (00:00 UTC)`;
}

function setCloudSessionHint(signedIn) {
  try {
    if (signedIn) localStorage.setItem(CLOUD_SESSION_HINT_KEY, "1");
    else localStorage.removeItem(CLOUD_SESSION_HINT_KEY);
  } catch {}
}

function isRestoringSession() {
  return Boolean(state.restoringSession);
}

function startRestoringSessionTimeout() {
  if (state.restoringSessionTimer) return;
  state.restoringSessionTimer = setTimeout(() => {
    state.restoringSessionTimer = null;
    if (state.restoringSession) {
      state.restoringSession = false;
      renderHUD();
    }
  }, 8000);
}

function clearRestoringSession() {
  if (state.restoringSessionTimer) {
    clearTimeout(state.restoringSessionTimer);
    state.restoringSessionTimer = null;
  }
  state.restoringSession = false;
}

function activeProfile() {
  return state.user && state.cloudProfile ? state.cloudProfile : localStore.profile;
}

const MAX_CACHED_SECTORS = 48;

function strokeTimestampMs(stroke) {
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

function isFreshLiveStroke(stroke, nowMs = Date.now(), maxAgeMs = 90000) {
  const ms = strokeTimestampMs(stroke);
  return ms === Number.MAX_SAFE_INTEGER || (nowMs - ms) <= maxAgeMs;
}

function exactCacheNum(n, fallback = 0) {
  const v = Number(n);
  return Number.isFinite(v) ? v : fallback;
}

function compareCloudStrokes(a, b) {
  const ta = strokeTimestampMs(a);
  const tb = strokeTimestampMs(b);
  if (ta !== tb) return ta - tb;
  const idA = String(a && a.id ? a.id : "");
  const idB = String(b && b.id ? b.id : "");
  if (idA < idB) return -1;
  if (idA > idB) return 1;
  return 0;
}

function normalizeStrokeRecord(raw) {
  if (!raw || !raw.id || !Array.isArray(raw.pointsX) || !Array.isArray(raw.pointsY) || raw.pointsX.length < 2) {
    return null;
  }
  const pointsX = raw.pointsX.map(Number);
  const pointsY = raw.pointsY.map(Number);
  if (pointsY.length < 2) return null;
  const createdMs = strokeTimestampMs(raw);
  const safeMs = createdMs < Number.MAX_SAFE_INTEGER && createdMs > 0 ? createdMs : 0;
  const normalized = {
    id: String(raw.id),
    userId: String(raw.userId || ""),
    authorName: sanitizeCustomArtistName(raw.authorName, "Wall Artist"),
    visibility: "public",
    toolId: String(raw.toolId || "graphite_pencil"),
    colorArgb: Number(raw.colorArgb) || 0xFF231F1C,
    strokeWidth: Number(raw.strokeWidth) || 4,
    opacity: Number(raw.opacity) || 0.85,
    blendMode: String(raw.blendMode || "normal"),
    seed: Number(raw.seed) || 7,
    chunkId: String(raw.chunkId || chunkIdFor(pointsX[0], pointsY[0])),
    pointsX,
    pointsY,
    minX: Number.isFinite(Number(raw.minX)) ? Number(raw.minX) : Math.min(...pointsX),
    minY: Number.isFinite(Number(raw.minY)) ? Number(raw.minY) : Math.min(...pointsY),
    maxX: Number.isFinite(Number(raw.maxX)) ? Number(raw.maxX) : Math.max(...pointsX),
    maxY: Number.isFinite(Number(raw.maxY)) ? Number(raw.maxY) : Math.max(...pointsY),
    createdAtMs: safeMs
  };
  if (Array.isArray(raw.pointsP) && raw.pointsP.length === pointsX.length) {
    normalized.pointsP = raw.pointsP.map((p) => {
      const n = Number(p);
      return Number.isFinite(n) ? Math.max(0.05, Math.min(1, n)) : 0.5;
    });
  }
  if (raw.stencil && typeof raw.stencil === "object") {
    normalized.stencil = sanitizeStencil(raw.stencil);
  }
  if (typeof raw._seedChunkKey === "string" && raw._seedChunkKey) {
    normalized._seedChunkKey = raw._seedChunkKey;
  }
  return normalized;
}

function serializeStrokeForCache(s) {
  const ms = strokeTimestampMs(s);
  const out = {
    id: String(s.id || ""),
    userId: String(s.userId || ""),
    authorName: String(s.authorName || "Wall Artist"),
    visibility: "public",
    toolId: String(s.toolId || "graphite_pencil"),
    colorArgb: Number(s.colorArgb) || 0xFF231F1C,
    strokeWidth: exactCacheNum(s.strokeWidth, 4),
    opacity: exactCacheNum(s.opacity, 0.85),
    blendMode: String(s.blendMode || "normal"),
    seed: exactCacheNum(s.seed, 7),
    chunkId: String(s.chunkId || "c_0_0"),
    pointsX: (s.pointsX || []).map((v) => exactCacheNum(v, 0)),
    pointsY: (s.pointsY || []).map((v) => exactCacheNum(v, 0)),
    minX: exactCacheNum(s.minX, 0),
    minY: exactCacheNum(s.minY, 0),
    maxX: exactCacheNum(s.maxX, 0),
    maxY: exactCacheNum(s.maxY, 0),
    createdAtMs: ms < Number.MAX_SAFE_INTEGER && ms > 0 ? ms : Date.now()
  };
  if (Array.isArray(s.pointsP) && s.pointsP.length === out.pointsX.length) {
    out.pointsP = s.pointsP.map((p) => Math.max(0.05, Math.min(1, exactCacheNum(p, 0.5))));
  }
  if (s.stencil && typeof s.stencil === "object") {
    out.stencil = s.stencil;
  }
  if (typeof s._seedChunkKey === "string" && s._seedChunkKey) {
    out._seedChunkKey = s._seedChunkKey;
  }
  return out;
}

function computeWatermarkMs(strokes, floorMs = 0) {
  let maxMs = Number.isFinite(Number(floorMs)) ? Number(floorMs) : 0;
  for (const s of strokes || []) {
    const ms = strokeTimestampMs(s);
    if (ms < Number.MAX_SAFE_INTEGER && ms > maxMs) {
      maxMs = ms;
    }
  }
  return maxMs;
}

let wallCacheIdbPromise = null;
let wallCacheDb = null;
let wallCacheWriteQueue = Promise.resolve();
const wallCacheDirty = {
  upserts: new Map(), // strokeId -> stroke record
  deletes: new Set(), // confirmed deleted strokeId
  metaDirty: false,
  fullReplace: false,
  legacyCleanupNeeded: false
};

function markWallCacheDirty(opts) {
  const o = opts || {};
  if (o.legacyCleanup) {
    wallCacheDirty.legacyCleanupNeeded = true;
  }
  if (o.fullReplace) {
    wallCacheDirty.fullReplace = true;
    wallCacheDirty.upserts.clear();
    wallCacheDirty.deletes.clear();
    wallCacheDirty.metaDirty = true;
    return;
  }
  let changed = false;
  if (Array.isArray(o.upserts) && o.upserts.length > 0) {
    for (const s of o.upserts) {
      if (s && s.id) {
        wallCacheDirty.deletes.delete(s.id);
        wallCacheDirty.upserts.set(s.id, s);
        changed = true;
      }
    }
  }
  if (Array.isArray(o.deletes) && o.deletes.length > 0) {
    for (const id of o.deletes) {
      if (id) {
        wallCacheDirty.upserts.delete(id);
        wallCacheDirty.deletes.add(id);
        changed = true;
      }
    }
  }
  if (o.metaOnly || changed) {
    wallCacheDirty.metaDirty = true;
  }
}

function hasWallCachePendingChanges() {
  return (
    wallCacheDirty.fullReplace ||
    wallCacheDirty.metaDirty ||
    wallCacheDirty.upserts.size > 0 ||
    wallCacheDirty.deletes.size > 0 ||
    wallCacheDirty.legacyCleanupNeeded
  );
}

function restoreFailedWallCacheBatch(batch) {
  if (!batch) return;
  if (batch.legacyCleanupNeeded) {
    wallCacheDirty.legacyCleanupNeeded = true;
  }
  if (batch.fullReplace) {
    wallCacheDirty.fullReplace = true;
    wallCacheDirty.upserts.clear();
    wallCacheDirty.deletes.clear();
    wallCacheDirty.metaDirty = true;
    return;
  }
  if (!wallCacheDirty.fullReplace) {
    for (const s of batch.upserts || []) {
      if (s && s.id && !wallCacheDirty.deletes.has(s.id) && !wallCacheDirty.upserts.has(s.id)) {
        wallCacheDirty.upserts.set(s.id, s);
      }
    }
    for (const id of batch.deletes || []) {
      if (id && !wallCacheDirty.upserts.has(id)) {
        wallCacheDirty.deletes.add(id);
      }
    }
  }
  if (batch.metaDirty) {
    wallCacheDirty.metaDirty = true;
  }
}

function openWallCacheDb() {
  if (typeof indexedDB === "undefined") return Promise.resolve(null);
  if (wallCacheDb) return Promise.resolve(wallCacheDb);
  if (wallCacheIdbPromise) return wallCacheIdbPromise;
  wallCacheIdbPromise = new Promise((resolve) => {
    try {
      const req = indexedDB.open(WALL_CACHE_IDB_NAME, WALL_CACHE_IDB_VERSION);
      req.onupgradeneeded = () => {
        const db = req.result;
        if (!db.objectStoreNames.contains(WALL_CACHE_IDB_STROKES_STORE)) {
          const strokesStore = db.createObjectStore(WALL_CACHE_IDB_STROKES_STORE, { keyPath: "id" });
          strokesStore.createIndex("by_chunk", "chunkId", { unique: false });
        }
        if (!db.objectStoreNames.contains(WALL_CACHE_IDB_META_STORE)) {
          db.createObjectStore(WALL_CACHE_IDB_META_STORE);
        }
        // Keep legacy "snapshots" store intact during upgrade so loadStrokeCacheFromStorage()
        // can run a clean one-time migration and delete the monolithic entry afterward.
      };
      req.onsuccess = () => {
        const db = req.result;
        wallCacheDb = db;
        db.onversionchange = () => {
          try { db.close(); } catch {}
          if (wallCacheDb === db) wallCacheDb = null;
          wallCacheIdbPromise = null;
        };
        db.onclose = () => {
          if (wallCacheDb === db) wallCacheDb = null;
          wallCacheIdbPromise = null;
        };
        resolve(db);
      };
      req.onerror = () => {
        wallCacheIdbPromise = null;
        resolve(null);
      };
      req.onblocked = () => {
        wallCacheIdbPromise = null;
        resolve(null);
      };
    } catch {
      wallCacheIdbPromise = null;
      resolve(null);
    }
  });
  return wallCacheIdbPromise;
}

async function readWallCacheFromIdb() {
  const db = await openWallCacheDb();
  if (!db) return null;
  const hasV2Stores =
    db.objectStoreNames.contains(WALL_CACHE_IDB_STROKES_STORE) &&
    db.objectStoreNames.contains(WALL_CACHE_IDB_META_STORE);
  const hasLegacyStore = db.objectStoreNames.contains(WALL_CACHE_IDB_LEGACY_STORE);

  if (hasV2Stores) {
    const v2Result = await new Promise((resolve) => {
      try {
        const tx = db.transaction([WALL_CACHE_IDB_META_STORE, WALL_CACHE_IDB_STROKES_STORE], "readonly");
        const metaReq = tx.objectStore(WALL_CACHE_IDB_META_STORE).get(WALL_CACHE_IDB_KEY);
        const strokesReq = tx.objectStore(WALL_CACHE_IDB_STROKES_STORE).getAll();
        let meta = null;
        let strokes = null;
        metaReq.onsuccess = () => { meta = metaReq.result || null; };
        strokesReq.onsuccess = () => { strokes = Array.isArray(strokesReq.result) ? strokesReq.result : []; };
        tx.oncomplete = () => {
          if (meta && Array.isArray(strokes) && strokes.length > 0) {
            resolve({
              version: Number(meta.version || WALL_CACHE_META_VERSION),
              savedAtMs: Number(meta.savedAtMs || 0),
              seedGeneratedAt: String(meta.seedGeneratedAt || ""),
              seedStrokeCount: Number(meta.seedStrokeCount || 0),
              seedCheckedAtMs: Number(meta.seedCheckedAtMs || 0),
              watermarkMs: Number(meta.watermarkMs || 0),
              seedMode: meta.seedMode === "chunked" ? "chunked" : "monolithic",
              loadedChunkHashes: meta.loadedChunkHashes && typeof meta.loadedChunkHashes === "object"
                ? meta.loadedChunkHashes
                : null,
              deletedSnapshotStrokes: Array.isArray(meta.deletedSnapshotStrokes)
                ? meta.deletedSnapshotStrokes
                : [],
              strokes,
              source: "idb_v2"
            });
          } else {
            resolve(null);
          }
        };
        tx.onerror = () => resolve(null);
        tx.onabort = () => resolve(null);
      } catch {
        wallCacheDb = null;
        wallCacheIdbPromise = null;
        resolve(null);
      }
    });
    if (v2Result) return v2Result;
  }

  // Fallback / one-time migration read from legacy v1 monolithic "snapshots" store
  if (!hasLegacyStore) return null;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(WALL_CACHE_IDB_LEGACY_STORE, "readonly");
      const req = tx.objectStore(WALL_CACHE_IDB_LEGACY_STORE).get(WALL_CACHE_IDB_KEY);
      req.onsuccess = () => {
        const legacy = req.result || null;
        if (legacy && Array.isArray(legacy.strokes) && legacy.strokes.length > 0) {
          resolve({ ...legacy, source: "idb_legacy_v1" });
        } else {
          resolve(null);
        }
      };
      req.onerror = () => resolve(null);
      tx.onabort = () => resolve(null);
    } catch {
      wallCacheDb = null;
      wallCacheIdbPromise = null;
      resolve(null);
    }
  });
}

async function writeWallCacheBatchToIdb(batch, metaRecord) {
  const db = await openWallCacheDb();
  if (!db) return { ok: false, idbUnavailable: true };
  if (
    !db.objectStoreNames.contains(WALL_CACHE_IDB_STROKES_STORE) ||
    !db.objectStoreNames.contains(WALL_CACHE_IDB_META_STORE)
  ) {
    return { ok: false, idbUnavailable: true };
  }
  const shouldCleanLegacy =
    Boolean(batch.legacyCleanupNeeded) &&
    db.objectStoreNames.contains(WALL_CACHE_IDB_LEGACY_STORE);
  const touchesStrokes =
    Boolean(batch.fullReplace) ||
    (Array.isArray(batch.upserts) && batch.upserts.length > 0) ||
    (Array.isArray(batch.deletes) && batch.deletes.length > 0);

  const storeNames = [];
  if (touchesStrokes) storeNames.push(WALL_CACHE_IDB_STROKES_STORE);
  storeNames.push(WALL_CACHE_IDB_META_STORE);
  if (shouldCleanLegacy) storeNames.push(WALL_CACHE_IDB_LEGACY_STORE);

  return new Promise((resolve) => {
    try {
      const tx = db.transaction(storeNames, "readwrite");
      if (touchesStrokes) {
        const strokesStore = tx.objectStore(WALL_CACHE_IDB_STROKES_STORE);
        if (batch.fullReplace) {
          strokesStore.clear();
          for (const s of batch.fullStrokes || []) {
            const serialized = serializeStrokeForCache(s);
            if (serialized.id) strokesStore.put(serialized);
          }
        } else {
          for (const s of batch.upserts || []) {
            const serialized = serializeStrokeForCache(s);
            if (serialized.id) strokesStore.put(serialized);
          }
          for (const id of batch.deletes || []) {
            if (id) strokesStore.delete(id);
          }
        }
      }
      tx.objectStore(WALL_CACHE_IDB_META_STORE).put(metaRecord, WALL_CACHE_IDB_KEY);
      if (shouldCleanLegacy) {
        tx.objectStore(WALL_CACHE_IDB_LEGACY_STORE).delete(WALL_CACHE_IDB_KEY);
      }
      tx.oncomplete = () => resolve({ ok: true, idbUnavailable: false });
      tx.onerror = () => resolve({ ok: false, idbUnavailable: false });
      tx.onabort = () => resolve({ ok: false, idbUnavailable: false });
    } catch {
      wallCacheDb = null;
      wallCacheIdbPromise = null;
      resolve({ ok: false, idbUnavailable: false });
    }
  });
}

async function loadStrokeCacheFromStorage() {
  try {
    let parsed = await readWallCacheFromIdb();
    let loadedFromLegacyLocalStorage = false;
    let loadedFromLegacyIdbV1 = Boolean(parsed && parsed.source === "idb_legacy_v1");
    if (!parsed) {
      const raw = localStorage.getItem(STROKE_CACHE_KEY);
      if (raw) {
        parsed = JSON.parse(raw);
        loadedFromLegacyLocalStorage = true;
      }
    }
    if (!parsed || !Array.isArray(parsed.strokes) || parsed.strokes.length === 0) return false;
    const strokes = parsed.strokes.map(normalizeStrokeRecord).filter(Boolean);
    if (strokes.length === 0) return false;
    strokes.sort(compareCloudStrokes);
    const savedSeedCount = Number(parsed.seedStrokeCount || 0);
    const isChunkedCache = parsed.seedMode === "chunked";
    state.cloudStrokes = strokes;
    state.wallSeedMode = isChunkedCache ? "chunked" : "monolithic";
    state.loadedSeedChunkHashes = new Map();
    if (parsed.loadedChunkHashes && typeof parsed.loadedChunkHashes === "object") {
      for (const [cid, h] of Object.entries(parsed.loadedChunkHashes)) {
        if (cid && typeof h === "string" && h) {
          state.loadedSeedChunkHashes.set(cid, h);
        }
      }
    }
    state.deletedSnapshotStrokesById = new Map();
    if (Array.isArray(parsed.deletedSnapshotStrokes)) {
      for (const rec of parsed.deletedSnapshotStrokes) {
        if (!rec || !rec.id) continue;
        const cleanRec = createDeletedSnapshotStrokeRecord(rec, rec.seedChunkKey || "", null);
        if (cleanRec) {
          state.deletedSnapshotStrokesById.set(cleanRec.id, cleanRec);
          state.deletedCloudStrokeIds.add(cleanRec.id);
        }
      }
      if (state.deletedSnapshotStrokesById.size > 0) {
        state.deletedSnapshotRevision += 1;
      }
    }
    state.wallSeedGeneratedAt = String(parsed.seedGeneratedAt || "");
    state.wallSeedStrokeCount = savedSeedCount;
    state.wallSeedCheckedAtMs = Number(parsed.seedCheckedAtMs || 0);
    // Heal any older localStorage/monolithic cache that may have been silently truncated;
    // in chunked mode, holding only visited chunks is expected and reconciled per chunk hash.
    state.needsSeedReconcile = isChunkedCache
      ? false
      : (
          loadedFromLegacyLocalStorage ||
          !savedSeedCount ||
          strokes.length < savedSeedCount
        );
    state.wallWatermarkMs = computeWatermarkMs(strokes, Number(parsed.watermarkMs || 0));
    state.knownCloudIds = new Set(strokes.map((s) => s.id));
    state.wallIsCapped = false;
    rebuildMergedCloudStrokes();

    // One-time background migration from monolithic v1 IndexedDB entry or legacy localStorage
    if (loadedFromLegacyIdbV1 || loadedFromLegacyLocalStorage) {
      markWallCacheDirty({ fullReplace: true, legacyCleanup: true });
      scheduleSaveStrokeCache();
    }
    return true;
  } catch {
    return false;
  }
}

function saveStrokeCacheNow() {
  if (state.wallCacheSaveTimer) {
    clearTimeout(state.wallCacheSaveTimer);
    state.wallCacheSaveTimer = null;
  }
  if (!hasWallCachePendingChanges()) return;
  if (wallCacheDirty.fullReplace && state.cloudStrokes.length === 0) {
    wallCacheDirty.fullReplace = false;
    wallCacheDirty.metaDirty = false;
    return;
  }

  // Drain dirty queue before async IDB transaction so new live strokes accumulate cleanly
  const batch = {
    fullReplace: wallCacheDirty.fullReplace,
    fullStrokes: wallCacheDirty.fullReplace ? state.cloudStrokes.slice() : null,
    upserts: wallCacheDirty.fullReplace ? [] : Array.from(wallCacheDirty.upserts.values()),
    deletes: wallCacheDirty.fullReplace ? [] : Array.from(wallCacheDirty.deletes),
    metaDirty: wallCacheDirty.metaDirty,
    legacyCleanupNeeded: wallCacheDirty.legacyCleanupNeeded
  };
  wallCacheDirty.fullReplace = false;
  wallCacheDirty.upserts.clear();
  wallCacheDirty.deletes.clear();
  wallCacheDirty.metaDirty = false;
  wallCacheDirty.legacyCleanupNeeded = false;

  const loadedChunkHashesObj = {};
  for (const [cid, h] of state.loadedSeedChunkHashes.entries()) {
    loadedChunkHashesObj[cid] = h;
  }
  const metaRecord = {
    version: WALL_CACHE_META_VERSION,
    savedAtMs: Date.now(),
    seedMode: state.wallSeedMode || "monolithic",
    loadedChunkHashes: loadedChunkHashesObj,
    deletedSnapshotStrokes: Array.from(state.deletedSnapshotStrokesById.values()).slice(-500),
    seedGeneratedAt: state.wallSeedGeneratedAt || "",
    seedStrokeCount: state.wallSeedStrokeCount || 0,
    seedCheckedAtMs: state.wallSeedCheckedAtMs || 0,
    watermarkMs: computeWatermarkMs(state.cloudStrokes, state.wallWatermarkMs),
    strokeCount: state.cloudStrokes.length
  };

  wallCacheWriteQueue = wallCacheWriteQueue
    .then(() => writeWallCacheBatchToIdb(batch, metaRecord))
    .then((result) => {
      if (result && result.ok) {
        // Remove legacy bloated localStorage stroke cache once IndexedDB v2 is persisted
        try {
          localStorage.removeItem(STROKE_CACHE_KEY);
        } catch {
          // Ignore storage errors
        }
      } else if (result && result.idbUnavailable) {
        // Only fall back to localStorage when IndexedDB is unavailable — never silently truncate
        if (state.cloudStrokes.length > 0) {
          try {
            const legacyPayload = {
              version: 2,
              savedAtMs: metaRecord.savedAtMs,
              seedGeneratedAt: metaRecord.seedGeneratedAt,
              seedStrokeCount: metaRecord.seedStrokeCount,
              seedCheckedAtMs: metaRecord.seedCheckedAtMs,
              watermarkMs: metaRecord.watermarkMs,
              strokes: state.cloudStrokes.map(serializeStrokeForCache)
            };
            localStorage.setItem(STROKE_CACHE_KEY, JSON.stringify(legacyPayload));
          } catch {
            // Leave localStorage untouched so next boot fetches the full zero-read CDN seed cleanly
          }
        }
      } else {
        // Transient IDB failure: re-queue failed mutations so the next flush retries
        restoreFailedWallCacheBatch(batch);
      }
    })
    .catch(() => {
      restoreFailedWallCacheBatch(batch);
    });
}

function scheduleSaveStrokeCache() {
  if (!hasWallCachePendingChanges()) return;
  if (state.wallCacheSaveTimer) clearTimeout(state.wallCacheSaveTimer);
  const delayMs = drawingActive ? 3500 : 1200;
  state.wallCacheSaveTimer = setTimeout(() => {
    state.wallCacheSaveTimer = null;
    if (drawingActive) {
      scheduleSaveStrokeCache();
      return;
    }
    if (typeof requestIdleCallback === "function") {
      requestIdleCallback(() => {
        if (!drawingActive) saveStrokeCacheNow();
        else scheduleSaveStrokeCache();
      }, { timeout: 1500 });
    } else {
      saveStrokeCacheNow();
    }
  }, delayMs);
}

async function fetchArchiveIndexMeta(cacheBucket) {
  try {
    const res = await fetch(`${WALL_ARCHIVE_INDEX_URL}?b=${cacheBucket}`, { cache: "no-cache" });
    if (!res.ok) return null;
    const idx = await res.json();
    const latest = Array.isArray(idx?.snapshots) && idx.snapshots.length > 0 ? idx.snapshots[0] : null;
    return {
      updatedAt: String(idx?.updatedAt || latest?.capturedAt || ""),
      strokeCount: Number(latest?.strokeCount || 0),
      latestCreatedAtMs: Number(latest?.latestCreatedAtMs || 0)
    };
  } catch {
    return null;
  }
}

async function fetchWallSeedIndex(cacheBucket) {
  try {
    const res = await fetch(`${WALL_SEED_INDEX_URL}?b=${cacheBucket}`, { cache: "no-cache" });
    if (!res.ok) return null;
    const data = await res.json();
    if (!data || Number(data.version) !== 1 || !Array.isArray(data.chunks)) return null;
    return data;
  } catch {
    return null;
  }
}

let seedChunkFetchGeneration = 0;

function pickFrontierSpotFromSeedIndex(index) {
  const chunks = Array.isArray(index?.chunks) ? index.chunks : [];
  if (!chunks.length) return null;
  const sectorChunks = chunks.filter((c) => c && c.k === "s" && Array.isArray(c.b) && c.b.length === 4);
  const pool = sectorChunks.length > 0 ? sectorChunks : chunks.filter((c) => c && Array.isArray(c.b) && c.b.length === 4);
  if (!pool.length) return null;
  const chosen = pool[Math.floor(Math.random() * pool.length)];
  const [minX, minY, maxX, maxY] = chosen.b;
  const cx = (minX + maxX) * 0.5;
  const cy = (minY + maxY) * 0.5;
  const angle = Math.random() * Math.PI * 2;
  const nudge = 160 + Math.random() * 160;
  return {
    x: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, cx + Math.cos(angle) * nudge)),
    y: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, cy + Math.sin(angle) * nudge))
  };
}

function findSeedChunksForCamera(cam, opts) {
  const index = state.wallSeedIndex;
  if (!index || !Array.isArray(index.chunks) || index.chunks.length === 0) {
    return { batch: [], hasMore: false };
  }
  const o = opts || {};
  const includeNeighbors = o.includeNeighbors !== false;
  const safeZoom = Math.max(MIN_ZOOM, Number(cam?.zoom) || 1);
  const safeW = Math.max(360, viewW || 1280);
  const safeH = Math.max(640, viewH || 800);
  const cx = Number(cam?.centerX) || 0;
  const cy = Number(cam?.centerY) || 0;

  const coreHalfW = (safeW * 0.5) / safeZoom;
  const coreHalfH = (safeH * 0.5) / safeZoom;
  const coreMinX = cx - coreHalfW;
  const coreMaxX = cx + coreHalfW;
  const coreMinY = cy - coreHalfH;
  const coreMaxY = cy + coreHalfH;

  const margin = includeNeighbors ? WALL_SECTOR_SIZE : WALL_SECTOR_SIZE * 0.35;
  const expMinX = coreMinX - margin;
  const expMaxX = coreMaxX + margin;
  const expMinY = coreMinY - margin;
  const expMaxY = coreMaxY + margin;

  const candidates = [];
  for (let i = 0; i < index.chunks.length; i++) {
    const entry = index.chunks[i];
    if (!entry || !entry.id || !entry.f || !entry.h || !Array.isArray(entry.b) || entry.b.length < 4) continue;
    if (state.loadedSeedChunkHashes.get(entry.id) === entry.h) continue;
    if (state.pendingSeedChunkFetches.has(entry.id)) continue;

    const [bMinX, bMinY, bMaxX, bMaxY] = entry.b;
    if (bMaxX < expMinX || bMinX > expMaxX || bMaxY < expMinY || bMinY > expMaxY) continue;

    const inCore = !(bMaxX < coreMinX || bMinX > coreMaxX || bMaxY < coreMinY || bMinY > coreMaxY);
    const midX = (bMinX + bMaxX) * 0.5;
    const midY = (bMinY + bMaxY) * 0.5;
    const dx = midX - cx;
    const dy = midY - cy;
    candidates.push({
      entry,
      inCore,
      distSq: dx * dx + dy * dy
    });
  }

  if (candidates.length === 0) return { batch: [], hasMore: false };
  candidates.sort((a, b) => {
    if (a.inCore !== b.inCore) return a.inCore ? -1 : 1;
    return a.distSq - b.distSq;
  });

  const maxBatch = Math.max(1, Number(o.maxBatch) || SEED_CHUNK_MAX_BATCH);
  return {
    batch: candidates.slice(0, maxBatch).map((c) => c.entry),
    hasMore: candidates.length > maxBatch
  };
}

function recordDeletedSnapshotStrokes(strokeList, seedChunkKeyOverride = "") {
  if (!strokeList || !strokeList.length) return false;
  let changed = false;
  for (const s of strokeList) {
    if (!s || !s.id) continue;
    const candidateKey = seedChunkKeyOverride || s._seedChunkKey || s.seedChunkKey || "";
    const checkStroke = candidateKey && !s._seedChunkKey ? { ...s, _seedChunkKey: candidateKey } : s;
    if (state.wallSeedIndex && !isSnapshotSeedStroke(checkStroke, state.wallSeedIndex)) {
      continue;
    }
    if (!state.wallSeedIndex && !candidateKey) {
      continue;
    }
    const rec = createDeletedSnapshotStrokeRecord(checkStroke, candidateKey, state.wallSeedIndex);
    if (!rec) continue;
    const prev = state.deletedSnapshotStrokesById.get(rec.id);
    if (
      !prev ||
      prev.chunkId !== rec.chunkId ||
      prev.userId !== rec.userId ||
      prev.seedChunkKey !== rec.seedChunkKey
    ) {
      state.deletedSnapshotStrokesById.set(rec.id, rec);
      changed = true;
    }
  }
  if (changed) {
    state.deletedSnapshotRevision += 1;
  }
  return changed;
}

function recordDeletedSnapshotStrokesByIds(ids, extraCandidates = null) {
  const idSet = new Set();
  for (const id of ids || []) {
    if (id) idSet.add(String(id));
  }
  if (idSet.size === 0) return false;
  const foundById = new Map();
  const inspect = (list) => {
    if (!Array.isArray(list)) return;
    for (const s of list) {
      if (s && s.id && idSet.has(s.id) && !foundById.has(s.id)) {
        foundById.set(s.id, s);
      }
    }
  };
  inspect(extraCandidates);
  inspect(state.cloudStrokes);
  inspect(state.mergedCloudStrokes);
  inspect(state.activeSectorStrokes);
  for (const list of state.sectorCache.values()) {
    inspect(list);
  }
  return recordDeletedSnapshotStrokes(Array.from(foundById.values()));
}

function applyFetchedSeedChunks(fetchedItems) {
  if (!Array.isArray(fetchedItems) || fetchedItems.length === 0) return false;
  const indexLatestMs = Number(state.wallSeedIndex?.latestCreatedAtMs || 0);
  const fetchedByChunkId = new Map();
  const upserts = [];
  let snapshotDeleteMetadataChanged = false;

  for (const item of fetchedItems) {
    if (!item || !item.entry || !Array.isArray(item.strokes)) continue;
    const chunkKey = item.entry.id;
    const incomingIds = new Set();
    const rawIncomingIds = new Set();
    const normalizedList = [];
    const skippedDeletedSnapshots = [];
    for (const raw of item.strokes) {
      if (raw && raw.id) rawIncomingIds.add(String(raw.id));
      const s = normalizeStrokeRecord(raw);
      if (!s || !s.id) continue;
      s._seedChunkKey = chunkKey;
      const isDeleted =
        state.deletedCloudStrokeIds.has(s.id) ||
        (typeof cloud?.isConfirmedDeleted === "function" && cloud.isConfirmedDeleted(s.id));
      if (isDeleted) {
        state.deletedCloudStrokeIds.add(s.id);
        skippedDeletedSnapshots.push(s);
        continue;
      }
      incomingIds.add(s.id);
      normalizedList.push(s);
    }
    if (skippedDeletedSnapshots.length > 0 && recordDeletedSnapshotStrokes(skippedDeletedSnapshots, chunkKey)) {
      snapshotDeleteMetadataChanged = true;
    }
    fetchedByChunkId.set(chunkKey, { entry: item.entry, incomingIds, rawIncomingIds, strokes: normalizedList });
  }
  if (fetchedByChunkId.size === 0) return false;

  for (const [delId, delRec] of Array.from(state.deletedSnapshotStrokesById.entries())) {
    if (!delRec.seedChunkKey || !fetchedByChunkId.has(delRec.seedChunkKey)) continue;
    const rec = fetchedByChunkId.get(delRec.seedChunkKey);
    // Snapshot chunk updated and already excludes this deleted stroke -> stop deducting it from seed summary
    if (!rec.rawIncomingIds.has(delId)) {
      state.deletedSnapshotStrokesById.delete(delId);
      snapshotDeleteMetadataChanged = true;
    }
  }
  if (snapshotDeleteMetadataChanged) {
    state.deletedSnapshotRevision += 1;
  }

  const byId = new Map();
  const removedIds = [];

  for (const existing of state.cloudStrokes) {
    if (!existing || !existing.id || state.deletedCloudStrokeIds.has(existing.id)) continue;
    const prevChunkKey = existing._seedChunkKey || "";
    if (prevChunkKey && fetchedByChunkId.has(prevChunkKey)) {
      const rec = fetchedByChunkId.get(prevChunkKey);
      const ms = strokeTimestampMs(existing);
      // Reconcile offline deletions within this chunk while preserving newer live strokes
      if (!rec.incomingIds.has(existing.id) && indexLatestMs > 0 && ms <= indexLatestMs) {
        removedIds.push(existing.id);
        continue;
      }
    }
    byId.set(existing.id, existing);
  }

  for (const rec of fetchedByChunkId.values()) {
    for (const s of rec.strokes) {
      byId.set(s.id, s);
      upserts.push(s);
    }
    state.loadedSeedChunkHashes.set(rec.entry.id, rec.entry.h);
  }

  const nextList = Array.from(byId.values());
  nextList.sort(compareCloudStrokes);
  state.cloudStrokes = nextList;
  state.wallWatermarkMs = computeWatermarkMs(nextList, Math.max(state.wallWatermarkMs, indexLatestMs));
  state.knownCloudIds = new Set(nextList.map((s) => s.id));
  state.wallIsCapped = false;
  rebuildMergedCloudStrokes();
  if (snapshotDeleteMetadataChanged) {
    invalidateAtlasSectorCache();
  }
  markWallCacheDirty({ upserts, deletes: removedIds, metaOnly: true });
  scheduleSaveStrokeCache();
  return true;
}

function pruneRemovedSeedChunks(index) {
  if (!index || !Array.isArray(index.chunks)) return;
  const activeChunkIds = new Set(index.chunks.map((c) => c && c.id).filter(Boolean));
  let prunedDeleteMeta = false;
  for (const [delId, delRec] of Array.from(state.deletedSnapshotStrokesById.entries())) {
    if (delRec.seedChunkKey && !activeChunkIds.has(delRec.seedChunkKey)) {
      state.deletedSnapshotStrokesById.delete(delId);
      prunedDeleteMeta = true;
    }
  }
  if (prunedDeleteMeta) {
    state.deletedSnapshotRevision += 1;
  }
  if (state.loadedSeedChunkHashes.size === 0) return;
  const removedChunkIds = new Set();
  for (const cid of state.loadedSeedChunkHashes.keys()) {
    if (!activeChunkIds.has(cid)) removedChunkIds.add(cid);
  }
  if (removedChunkIds.size === 0) return;

  const indexLatestMs = Number(index.latestCreatedAtMs || 0);
  const removedStrokeIds = [];
  const kept = [];
  for (const s of state.cloudStrokes) {
    if (!s || !s.id) continue;
    const ms = strokeTimestampMs(s);
    if (s._seedChunkKey && removedChunkIds.has(s._seedChunkKey) && indexLatestMs > 0 && ms <= indexLatestMs) {
      removedStrokeIds.push(s.id);
    } else {
      kept.push(s);
    }
  }
  for (const cid of removedChunkIds) {
    state.loadedSeedChunkHashes.delete(cid);
  }
  if (removedStrokeIds.length > 0) {
    state.cloudStrokes = kept;
    state.knownCloudIds = new Set(kept.map((s) => s.id));
    rebuildMergedCloudStrokes();
    invalidateAtlasSectorCache();
    markWallCacheDirty({ deletes: removedStrokeIds, metaOnly: true });
    scheduleSaveStrokeCache();
  } else {
    markWallCacheDirty({ metaOnly: true });
    scheduleSaveStrokeCache();
  }
}

async function loadSeedChunksForCameraNow(cam, opts) {
  const index = state.wallSeedIndex;
  if (!index || isInPrivateStudio()) return false;
  const o = opts || {};
  const { batch, hasMore } = findSeedChunksForCamera(cam || state.camera, o);
  if (batch.length === 0) return false;

  const myGen = o.generation != null ? o.generation : ++seedChunkFetchGeneration;
  const chunkDir = String(index.chunkDir || "chunks").replace(/^\/+|\/+$/g, "");
  for (const entry of batch) {
    state.pendingSeedChunkFetches.add(entry.id);
  }

  const fetched = [];
  let cursor = 0;
  try {
    const workerCount = Math.min(SEED_CHUNK_FETCH_CONCURRENCY, batch.length);
    const workers = [];
    for (let w = 0; w < workerCount; w++) {
      workers.push(
        (async () => {
          while (cursor < batch.length) {
            const idx = cursor++;
            const entry = batch[idx];
            if (!entry) continue;
            try {
              // Content-hashed immutable chunk files can be served straight from HTTP/CDN cache
              const url = `${WALL_SEED_ARCHIVE_BASE_URL}/${chunkDir}/${encodeURIComponent(entry.f)}`;
              const res = await fetch(url, { cache: "force-cache" });
              if (!res.ok) continue;
              const payload = await res.json();
              if (payload && Array.isArray(payload.strokes)) {
                fetched.push({ entry, strokes: payload.strokes });
              }
            } catch {
              // Ignore transient chunk fetch failure; next viewport tick retries cleanly
            }
          }
        })()
      );
    }
    await Promise.all(workers);
  } finally {
    for (const entry of batch) {
      state.pendingSeedChunkFetches.delete(entry.id);
    }
  }

  const updated = applyFetchedSeedChunks(fetched);
  if (updated) {
    renderCanvas();
    renderHUD();
    if (state.activeModal === "atlas") renderModal({ liveUpdate: true });
  }

  if (hasMore && myGen === seedChunkFetchGeneration && !document.hidden) {
    setTimeout(() => {
      if (myGen === seedChunkFetchGeneration && !document.hidden) {
        loadSeedChunksForCameraNow(state.camera, { includeNeighbors: true, generation: myGen });
      }
    }, 80);
  }
  return updated;
}

function scheduleSeedChunkLoad(camOverride) {
  if (!state.wallSeedIndex || isInPrivateStudio()) return;
  if (state.seedChunkLoadTimer) clearTimeout(state.seedChunkLoadTimer);
  const myGen = ++seedChunkFetchGeneration;
  const targetCam = camOverride || null;
  state.seedChunkLoadTimer = setTimeout(() => {
    state.seedChunkLoadTimer = null;
    if (myGen !== seedChunkFetchGeneration) return;
    loadSeedChunksForCameraNow(targetCam || state.camera, { includeNeighbors: true, generation: myGen });
  }, SEED_CHUNK_DEBOUNCE_MS);
}

function prefetchSeedChunksForCamera(cam) {
  if (!state.wallSeedIndex || !cam || isInPrivateStudio()) return;
  loadSeedChunksForCameraNow(cam, { includeNeighbors: true, maxBatch: 16 });
}

async function fetchCdnWallSeedIfNeeded(force = false) {
  const now = Date.now();
  const hasStrokes = state.cloudStrokes.length > 0;
  const needsReconcile = Boolean(state.needsSeedReconcile);
  const cacheBucket = Math.floor(now / 300000); // 5-minute CDN bucket

  // 1. Preferred path: versioned spatial world index + immutable content-hashed chunks
  const shouldFetchIndex =
    force ||
    !state.wallSeedIndex ||
    needsReconcile ||
    !hasStrokes ||
    state.wallSeedCheckedAtMs === 0 ||
    (now - state.wallSeedCheckedAtMs) >= WALL_SEED_CHECK_COOLDOWN_MS;

  if (shouldFetchIndex) {
    const seedIndex = await fetchWallSeedIndex(cacheBucket);
    if (seedIndex) {
      state.wallSeedMode = "chunked";
      state.wallSeedIndex = seedIndex;
      state.wallSeedChunksById = new Map();
      for (const c of seedIndex.chunks) {
        if (c && c.id) state.wallSeedChunksById.set(c.id, c);
      }
      state.wallSeedGeneratedAt = String(seedIndex.generatedAt || "");
      state.wallSeedStrokeCount = Number(seedIndex.strokeCount || 0);
      state.wallSeedCheckedAtMs = now;
      state.needsSeedReconcile = false;
      state.wallIsCapped = false;
      const indexLatestMs = Number(seedIndex.latestCreatedAtMs || 0);
      if (indexLatestMs > state.wallWatermarkMs) {
        state.wallWatermarkMs = indexLatestMs;
      }

      pruneRemovedSeedChunks(seedIndex);
      invalidateAtlasSectorCache();

      // Apply frontier spawn directly from the world index before fetching chunks so we load the destination immediately
      if (
        state.pendingFrontierSpawn &&
        !state.hasAppliedFrontierSpawn &&
        !state.hasUrlSpot &&
        !state.hasUserMovedCamera &&
        state.cloudStrokes.length === 0
      ) {
        const spot = pickFrontierSpotFromSeedIndex(seedIndex);
        if (spot) {
          state.hasAppliedFrontierSpawn = true;
          state.pendingFrontierSpawn = false;
          state.camera = { centerX: spot.x, centerY: spot.y, zoom: 1 };
          localStore.hasSavedViewport = true;
          scheduleViewportSave();
          const sx = sectorCoord(spot.x);
          const sy = sectorCoord(spot.y);
          showNotice(`Landed on the frontier · Sector (${sx}, ${sy})`);
        }
      }

      markWallCacheDirty({ metaOnly: true });
      scheduleSaveStrokeCache();
      if (state.activeModal === "atlas") renderModal({ liveUpdate: true });
      await loadSeedChunksForCameraNow(state.camera, { includeNeighbors: true });
      renderCanvas();
      renderHUD();
      return true;
    }
  } else if (state.wallSeedIndex) {
    await loadSeedChunksForCameraNow(state.camera, { includeNeighbors: true });
    return false;
  }

  // 2. Temporary safe fallback to legacy monolithic wall-seed.json if seed-index.json is missing
  if (
    !force &&
    !needsReconcile &&
    hasStrokes &&
    state.wallSeedCheckedAtMs > 0 &&
    (now - state.wallSeedCheckedAtMs) < WALL_SEED_CHECK_COOLDOWN_MS
  ) {
    return false;
  }
  try {
    // Check tiny ~5 KB archive index first so we skip downloading the multi-MB wall-seed.json
    // whenever our IndexedDB cache already holds 100% of the latest baseline.
    if (!force && hasStrokes) {
      const meta = await fetchArchiveIndexMeta(cacheBucket);
      if (meta && meta.updatedAt && meta.strokeCount > 0) {
        const sameGen = meta.updatedAt === state.wallSeedGeneratedAt;
        const hasAllSeedStrokes = state.cloudStrokes.length >= meta.strokeCount;
        if (sameGen && hasAllSeedStrokes) {
          state.wallSeedCheckedAtMs = now;
          state.wallSeedStrokeCount = meta.strokeCount;
          state.needsSeedReconcile = false;
          markWallCacheDirty({ metaOnly: true });
          scheduleSaveStrokeCache();
          return false;
        }
      } else if (!needsReconcile && state.wallSeedCheckedAtMs > 0 && (now - state.wallSeedCheckedAtMs) < WALL_SEED_REFRESH_MS) {
        return false;
      }
    }

    const res = await fetch(`${WALL_SEED_URL}?b=${cacheBucket}`, { cache: "no-cache" });
    if (!res.ok) return false;
    const data = await res.json();
    if (!data || !Array.isArray(data.strokes)) return false;

    state.wallSeedCheckedAtMs = now;
    const seedGenAt = String(data.generatedAt || "");
    const seedStrokeCount = Number(data.strokeCount || data.strokes.length || 0);
    if (
      !force &&
      !needsReconcile &&
      seedGenAt &&
      seedGenAt === state.wallSeedGeneratedAt &&
      state.cloudStrokes.length >= seedStrokeCount &&
      state.cloudStrokes.length > 0
    ) {
      state.wallSeedStrokeCount = seedStrokeCount;
      markWallCacheDirty({ metaOnly: true });
      scheduleSaveStrokeCache();
      return false;
    }

    const seedStrokes = data.strokes.map(normalizeStrokeRecord).filter(Boolean);
    const seedLatestMs = computeWatermarkMs(seedStrokes, Number(data.latestCreatedAtMs || 0));

    // Use the fresh CDN seed as clean historical baseline (reconciling offline deletes),
    // while keeping any newer in-memory strokes created after the seed snapshot.
    const mergedById = new Map();
    for (const s of seedStrokes) {
      if (!state.deletedCloudStrokeIds.has(s.id)) mergedById.set(s.id, s);
    }
    for (const existing of state.cloudStrokes) {
      if (!existing || !existing.id || state.deletedCloudStrokeIds.has(existing.id)) continue;
      const ms = strokeTimestampMs(existing);
      if (ms > seedLatestMs && !mergedById.has(existing.id)) {
        mergedById.set(existing.id, existing);
      }
    }

    const merged = Array.from(mergedById.values());
    merged.sort(compareCloudStrokes);
    state.wallSeedMode = "monolithic";
    state.cloudStrokes = merged;
    state.wallSeedGeneratedAt = seedGenAt;
    state.wallSeedStrokeCount = seedStrokeCount;
    state.needsSeedReconcile = false;
    state.wallWatermarkMs = (force || needsReconcile) && seedLatestMs > 0
      ? seedLatestMs
      : computeWatermarkMs(merged, seedLatestMs);
    state.wallIsCapped = false;
    state.knownCloudIds = new Set(merged.map((s) => s.id));
    rebuildMergedCloudStrokes();
    tryApplyPendingFrontierSpawn(merged);
    markWallCacheDirty({ fullReplace: true });
    scheduleSaveStrokeCache();
    renderCanvas();
    renderHUD();
    return true;
  } catch {
    return false;
  }
}

function putSectorCacheLru(chunkId, strokes) {
  if (!chunkId) return;
  if (state.sectorCache.has(chunkId)) {
    state.sectorCache.delete(chunkId);
  }
  state.sectorCache.set(chunkId, strokes);
  while (state.sectorCache.size > MAX_CACHED_SECTORS) {
    const oldestKey = state.sectorCache.keys().next().value;
    if (oldestKey === undefined) break;
    state.sectorCache.delete(oldestKey);
  }
}

function rebuildMergedCloudStrokes() {
  const deleted = state.deletedCloudStrokeIds;
  if (state.sectorCache.size === 0 && state.activeSectorStrokes.length === 0 && deleted.size === 0) {
    state.mergedCloudStrokes = state.cloudStrokes;
    return;
  }
  const byId = new Map();
  for (const list of state.sectorCache.values()) {
    for (const s of list) {
      if (s && s.id && !deleted.has(s.id)) byId.set(s.id, s);
    }
  }
  for (const s of state.cloudStrokes) {
    if (s && s.id && !deleted.has(s.id)) byId.set(s.id, s);
  }
  for (const s of state.activeSectorStrokes) {
    if (s && s.id && !deleted.has(s.id)) byId.set(s.id, s);
  }
  const merged = Array.from(byId.values());
  merged.sort(compareCloudStrokes);
  state.mergedCloudStrokes = merged;
}

function computeVisibleSectorIds(maxSectors = 9) {
  const safeZoom = Math.max(MIN_ZOOM, Number(state.camera.zoom) || 1);
  const safeW = Math.max(360, viewW || 1280);
  const safeH = Math.max(640, viewH || 800);
  const halfWorldW = (safeW * 0.5) / safeZoom + 360;
  const halfWorldH = (safeH * 0.5) / safeZoom + 360;

  const centerCx = sectorCoord(state.camera.centerX);
  const centerCy = sectorCoord(state.camera.centerY);
  const minCx = Math.max(centerCx - 2, sectorCoord(state.camera.centerX - halfWorldW));
  const maxCx = Math.min(centerCx + 2, sectorCoord(state.camera.centerX + halfWorldW));
  const minCy = Math.max(centerCy - 2, sectorCoord(state.camera.centerY - halfWorldH));
  const maxCy = Math.min(centerCy + 2, sectorCoord(state.camera.centerY + halfWorldH));

  const candidates = [];
  for (let cx = minCx; cx <= maxCx; cx++) {
    for (let cy = minCy; cy <= maxCy; cy++) {
      const dx = cx - centerCx;
      const dy = cy - centerCy;
      candidates.push({ id: `c_${cx}_${cy}`, distSq: dx * dx + dy * dy });
    }
  }
  candidates.sort((a, b) => a.distSq - b.distSq);
  return candidates.slice(0, Math.max(1, maxSectors)).map((c) => c.id);
}

function syncActiveSectorSubscription() {
  // Never open a redundant second live sector listener; CDN seed + delta stream covers the entire wall.
  if (!cloud.configured || !cloud.initialized) return;
  cloud.detachSectorListener();
  if (state.activeSectorStrokes.length > 0) {
    state.activeSectorStrokes = [];
    rebuildMergedCloudStrokes();
  }
}

let sectorFetchGeneration = 0;

async function fetchVisibleSectorsNow(forceRefresh = false) {
  if (!cloud.configured || !cloud.initialized) return;
  // Strictly skip per-sector fetches unless the fallback cold bootstrap hit WALL_GLOBAL_LIMIT
  if (!state.wallIsCapped) return;
  const uid = state.user ? state.user.uid : null;
  const visibleIds = computeVisibleSectorIds(3);
  const targets = visibleIds.filter((id) => {
    if (state.pendingSectorFetches.has(id)) return false;
    return forceRefresh || !state.sectorCache.has(id);
  });
  if (targets.length === 0) return;

  const myGen = ++sectorFetchGeneration;
  const visibleSet = new Set(visibleIds);
  for (const id of targets) state.pendingSectorFetches.add(id);
  try {
    const results = await Promise.all(
      targets.map(async (chunkId) => {
        try {
          if (myGen !== sectorFetchGeneration && !visibleSet.has(chunkId)) {
            cloud.stats.abortedFetches += 1;
            return null;
          }
          const strokes = await cloud.fetchSectorStrokes(chunkId, uid);
          return [chunkId, strokes];
        } catch {
          return null;
        }
      })
    );
    let updated = false;
    for (const entry of results) {
      if (!entry) continue;
      putSectorCacheLru(entry[0], entry[1]);
      updated = true;
    }
    if (updated) {
      rebuildMergedCloudStrokes();
      if (myGen === sectorFetchGeneration || results.some((e) => e && computeVisibleSectorIds(5).includes(e[0]))) {
        renderCanvas();
        renderHUD();
        if (state.activeModal === "atlas") renderModal();
      }
    }
  } finally {
    for (const id of targets) state.pendingSectorFetches.delete(id);
  }
}

function scheduleViewportSectorLoad() {
  if (!cloud.configured || !cloud.initialized || state.listenersSleeping || !state.wallIsCapped) return;
  if (state.sectorLoadTimer) clearTimeout(state.sectorLoadTimer);
  sectorFetchGeneration += 1;
  state.sectorLoadTimer = setTimeout(() => {
    state.sectorLoadTimer = null;
    if (state.listenersSleeping || !state.wallIsCapped) return;
    fetchVisibleSectorsNow(false);
  }, 550);
}

// Optimistic local strokes drawn immediately before Firestore ACK
let optimisticPublicStrokes = [];
let optimisticStudioStrokes = [];
let optimisticStrokeCommitChain = Promise.resolve();
let activeStrokesCache = { key: "", list: [] };
let hasMyStrokeCache = { ref: null, len: -1, lastId: "", myId: "", value: false };
let lastSpatialVisibleCount = 0;

function activeStrokes() {
  if (isInPrivateStudio()) {
    const base = state.studioStrokes;
    const activeId = state.activeSpace;
    const opt = optimisticStudioStrokes;
    if (opt.length === 0) return base;
    const baseLen = base.length;
    const baseLast = baseLen > 0 ? base[baseLen - 1]?.id || "" : "";
    const optLast = opt[opt.length - 1]?.id || "";
    const cacheKey = `st|${activeId}|${baseLen}|${baseLast}|${opt.length}|${optLast}`;
    if (activeStrokesCache.key === cacheKey) return activeStrokesCache.list;
    const pendingForStudio = opt.filter((s) => s._studioId === activeId);
    if (pendingForStudio.length === 0) {
      activeStrokesCache = { key: cacheKey, list: base };
      return base;
    }
    const existingIds = new Set();
    for (let i = Math.max(0, baseLen - 200); i < baseLen; i++) existingIds.add(base[i]?.id);
    const merged = base.concat(pendingForStudio.filter((s) => !existingIds.has(s.id)));
    activeStrokesCache = { key: cacheKey, list: merged };
    return merged;
  }

  const cloudCombined = state.mergedCloudStrokes;
  const cloudLen = cloudCombined.length;
  const cloudLast = cloudLen > 0 ? cloudCombined[cloudLen - 1]?.id || "" : "";
  const opt = optimisticPublicStrokes;
  const optKey = opt.length > 0 ? `${opt.length}:${opt[opt.length - 1]?.id || ""}` : "0";

  if (state.user) {
    const blockedArr = activeProfile().blockedUserIds || [];
    const blockedKey = blockedArr.length > 0 ? blockedArr.join(",") : "";
    if (blockedArr.length === 0 && opt.length === 0) return cloudCombined;
    const cacheKey = `u|${state.user.uid}|${cloudLen}|${cloudLast}|${blockedKey}|${optKey}`;
    if (activeStrokesCache.key === cacheKey) return activeStrokesCache.list;
    let base = cloudCombined;
    if (blockedArr.length > 0) {
      const blocked = new Set(blockedArr);
      base = cloudCombined.filter((s) => !blocked.has(s.userId));
    }
    if (opt.length > 0) {
      const existingIds = new Set();
      for (let i = Math.max(0, base.length - 200); i < base.length; i++) existingIds.add(base[i]?.id);
      base = base.concat(opt.filter((s) => !existingIds.has(s.id)));
    }
    activeStrokesCache = { key: cacheKey, list: base };
    return base;
  }

  if (state.wallGazer) {
    return cloudLen ? cloudCombined : localStore.strokes;
  }

  const loc = localStore.strokes;
  const pubIds = localStore.publishedIds || [];
  const locLast = loc.length > 0 ? loc[loc.length - 1]?.id || "" : "";
  const cacheKey = `g|${cloudLen}|${cloudLast}|${loc.length}|${locLast}|${pubIds.length}`;
  if (activeStrokesCache.key === cacheKey) return activeStrokesCache.list;
  let result;
  if (!cloudLen) {
    result = loc;
  } else if (loc.length === 0) {
    result = cloudCombined;
  } else {
    const publishedSet = new Set(pubIds);
    const pendingLocal = loc.filter((s) => !publishedSet.has(s.id));
    result = pendingLocal.length > 0 ? cloudCombined.concat(pendingLocal) : cloudCombined;
  }
  activeStrokesCache = { key: cacheKey, list: result };
  return result;
}

const adaptiveFidelity = new AdaptiveFidelityController();
const wallTileCache = new WallTileCache(
  adaptiveFidelity.hardware.maxTiles,
  adaptiveFidelity.hardware.maxTileBytes
);
const perfSparkScratch = [];
const perfDiagnostics = new PerfDiagnostics(() => {
  const tileStats = wallTileCache.getStats();
  const dbStats = cloud.getStats();
  const pct = adaptiveFidelity.getPercentiles();
  const strokes = activeStrokes();
  return {
    p50Ms: pct.p50Ms,
    p95Ms: pct.p95Ms,
    p99Ms: pct.p99Ms,
    inputLatencyMs: adaptiveFidelity.getAverageInputLatency(),
    tier: adaptiveFidelity.tier,
    phase: adaptiveFidelity.phase,
    visibleStrokes: lastSpatialVisibleCount || tileStats.lastVisibleStrokes,
    totalStrokes: strokes.length,
    activeSectors: tileStats.lastActiveSectors,
    cachedTiles: tileStats.cachedTiles,
    tileHits: tileStats.hits,
    tileMisses: tileStats.misses,
    tileEvictions: tileStats.evictions,
    tileBytes: tileStats.bytesUsed,
    maxTileBytes: tileStats.maxBytes,
    pendingOps: dbStats.pendingOps + optimisticPublicStrokes.length + optimisticStudioStrokes.length,
    listeners: dbStats.listeners,
    dbReads: dbStats.reads,
    dbWrites: dbStats.writes,
    snapshots: dbStats.snapshots,
    sparkline: adaptiveFidelity.getRecentSparkline(perfSparkScratch)
  };
});
let spatialIndexCache = { len: -1, firstId: "", lastId: "", midId: "", index: null };
function getSpatialIndex(strokes) {
  const len = strokes.length;
  const firstId = len > 0 ? strokes[0].id : "";
  const lastId = len > 0 ? strokes[len - 1].id : "";
  const midId = len > 2 ? strokes[len >> 1].id : "";
  if (
    spatialIndexCache.index &&
    spatialIndexCache.len === len &&
    spatialIndexCache.firstId === firstId &&
    spatialIndexCache.lastId === lastId &&
    spatialIndexCache.midId === midId
  ) {
    return spatialIndexCache.index;
  }
  // O(k) incremental append when new strokes arrive at the tail of the current space
  const prevLen = spatialIndexCache.len;
  if (
    spatialIndexCache.index &&
    prevLen > 0 &&
    len > prevLen &&
    firstId === spatialIndexCache.firstId &&
    strokes[prevLen - 1]?.id === spatialIndexCache.lastId
  ) {
    const idx = spatialIndexCache.index.appendFrom(strokes, prevLen);
    spatialIndexCache = { len, firstId, lastId, midId, index: idx };
    return idx;
  }
  const idx = new SpatialStrokeIndex(strokes);
  spatialIndexCache = { len, firstId, lastId, midId, index: idx };
  return idx;
}

function maxStrokesPerHour(p = activeProfile()) {
  const extra = Math.max(0, Math.min(MAX_EXTRA_HOURLY_QUOTA, Math.floor(Number(p?.extraHourlyQuota || 0))));
  return MAX_STROKES_PER_HOUR + extra;
}

function effectiveStrokesThisHour(p = activeProfile()) {
  const maxHr = maxStrokesPerHour(p);
  return p.hourBucket === currentHourBucket() ? Math.min(maxHr, Number(p.strokesThisHour || 0)) : 0;
}

function strokesRemaining(p = activeProfile()) {
  return Math.max(0, maxStrokesPerHour(p) - effectiveStrokesThisHour(p));
}

let unpublishedLocalCache = { strokesLen: -1, lastId: "", pubLen: -1, count: 0 };
function countUnpublishedLocalStrokes() {
  const list = localStore.strokes || [];
  const pub = localStore.publishedIds || [];
  const lastId = list.length > 0 ? list[list.length - 1]?.id || "" : "";
  if (
    unpublishedLocalCache.strokesLen === list.length &&
    unpublishedLocalCache.lastId === lastId &&
    unpublishedLocalCache.pubLen === pub.length
  ) {
    return unpublishedLocalCache.count;
  }
  const publishedSet = new Set(pub);
  let count = 0;
  for (let i = 0; i < list.length; i++) {
    if (!publishedSet.has(list[i].id)) count += 1;
  }
  unpublishedLocalCache = { strokesLen: list.length, lastId, pubLen: pub.length, count };
  return count;
}

function canModerate() {
  return state.staffRole === "admin" || state.staffRole === "moderator";
}

function isAdminUser() {
  return state.staffRole === "admin";
}

let noticeSeq = 0;

function showNotice(msg, options = {}) {
  const durationMs = Math.max(1200, Number(options.durationMs) || (options.actionLabel ? 5600 : 4200));
  noticeSeq += 1;
  state.notice = {
    id: noticeSeq,
    text: String(msg || ""),
    actionLabel: options.actionLabel ? String(options.actionLabel) : "",
    onAction: typeof options.onAction === "function" ? options.onAction : null,
    tone: options.tone || ""
  };
  if (state.noticeTimer) clearTimeout(state.noticeTimer);
  state.noticeTimer = setTimeout(() => {
    state.notice = null;
    renderHUD();
  }, durationMs);
  if (typeof hudFade !== "undefined" && hudFade && typeof hudFade.wakeNow === "function") {
    hudFade.wakeNow();
  }
  renderHUD();
}

let populatedSectorCache = { strokesRef: null, len: -1, firstId: "", lastId: "", map: new Map() };

function getPopulatedSectorMap(strokes = activeStrokes()) {
  const len = Array.isArray(strokes) ? strokes.length : 0;
  const firstId = len > 0 ? String(strokes[0]?.id || "") : "";
  const lastId = len > 0 ? String(strokes[len - 1]?.id || "") : "";
  if (
    populatedSectorCache.strokesRef === strokes &&
    populatedSectorCache.len === len &&
    populatedSectorCache.lastId === lastId
  ) {
    return populatedSectorCache.map;
  }

  const addStrokeToMap = (sectors, s) => {
    if (!s) return;
    const hasBounds = Number.isFinite(Number(s.minX)) && Number.isFinite(Number(s.maxX)) &&
      Number.isFinite(Number(s.minY)) && Number.isFinite(Number(s.maxY));
    const cx = hasBounds
      ? (Number(s.minX) + Number(s.maxX)) * 0.5
      : (Array.isArray(s.pointsX) && s.pointsX.length ? Number(s.pointsX[0]) || 0 : 0);
    const cy = hasBounds
      ? (Number(s.minY) + Number(s.maxY)) * 0.5
      : (Array.isArray(s.pointsY) && s.pointsY.length ? Number(s.pointsY[0]) || 0 : 0);
    const parsed = parseSector(s.chunkId);
    const ax = parsed ? parsed[0] : sectorCoord(cx);
    const ay = parsed ? parsed[1] : sectorCoord(cy);
    const key = `${ax}_${ay}`;
    let rec = sectors.get(key);
    if (!rec) {
      rec = { ax, ay, sumX: 0, sumY: 0, count: 0 };
      sectors.set(key, rec);
    }
    rec.sumX += cx;
    rec.sumY += cy;
    rec.count += 1;
  };

  // O(k) incremental tail append when new strokes arrive at the end
  if (
    populatedSectorCache.len > 0 &&
    len > populatedSectorCache.len &&
    firstId === populatedSectorCache.firstId &&
    String(strokes[populatedSectorCache.len - 1]?.id || "") === populatedSectorCache.lastId
  ) {
    const sectors = populatedSectorCache.map;
    for (let i = populatedSectorCache.len; i < len; i++) {
      addStrokeToMap(sectors, strokes[i]);
    }
    populatedSectorCache = { strokesRef: strokes, len, firstId, lastId, map: sectors };
    return sectors;
  }

  const sectors = new Map();
  for (let i = 0; i < len; i++) {
    addStrokeToMap(sectors, strokes[i]);
  }
  populatedSectorCache = { strokesRef: strokes, len, firstId, lastId, map: sectors };
  return sectors;
}

// --- Cached Wall Atlas Sector Aggregates + Virtualized List Engine ---
let atlasSectorAggregateVersion = 0;
let atlasSectorCache = {
  strokesRef: null,
  len: -1,
  firstId: "",
  lastId: "",
  midId: "",
  seedSig: "",
  delSig: "",
  aggState: null,
  byChunkId: new Map(),
  sectors: [],
  version: 0
};

function invalidateAtlasSectorCache() {
  atlasSectorCache = {
    strokesRef: null,
    len: -1,
    firstId: "",
    lastId: "",
    midId: "",
    seedSig: "",
    delSig: "",
    aggState: null,
    byChunkId: new Map(),
    sectors: [],
    version: ++atlasSectorAggregateVersion
  };
}

function getAtlasSectorAggregates(strokes = activeStrokes()) {
  const len = Array.isArray(strokes) ? strokes.length : 0;
  const firstId = len > 0 ? String(strokes[0]?.id || "") : "";
  const lastId = len > 0 ? String(strokes[len - 1]?.id || "") : "";
  const midId = len > 2 ? String(strokes[len >> 1]?.id || "") : "";
  const useSeedIndex = !isInPrivateStudio() && Boolean(state.wallSeedIndex && Array.isArray(state.wallSeedIndex.sectors));
  const seedSig = useSeedIndex
    ? `${state.wallSeedIndex.generatedAt || ""}|${state.wallSeedIndex.fingerprint || ""}|${state.wallSeedIndex.sectorCount || state.wallSeedIndex.sectors.length}`
    : "";
  const delSig = `${state.deletedSnapshotRevision}|${state.deletedCloudStrokeIds.size}`;

  if (
    atlasSectorCache.strokesRef === strokes &&
    atlasSectorCache.len === len &&
    atlasSectorCache.firstId === firstId &&
    atlasSectorCache.lastId === lastId &&
    atlasSectorCache.midId === midId &&
    atlasSectorCache.seedSig === seedSig &&
    atlasSectorCache.delSig === delSig
  ) {
    return atlasSectorCache;
  }

  // O(k) incremental tail update when live strokes append without seed/deletion state changes
  const prevLen = atlasSectorCache.len;
  if (
    prevLen > 0 &&
    len > prevLen &&
    firstId === atlasSectorCache.firstId &&
    String(strokes[prevLen - 1]?.id || "") === atlasSectorCache.lastId &&
    atlasSectorCache.seedSig === seedSig &&
    atlasSectorCache.delSig === delSig &&
    atlasSectorCache.aggState
  ) {
    const nextAgg = appendTailStrokesToAtlasAggregate(
      atlasSectorCache.aggState,
      strokes,
      prevLen,
      useSeedIndex ? state.wallSeedIndex : null
    );
    atlasSectorCache = {
      strokesRef: strokes,
      len,
      firstId,
      lastId,
      midId,
      seedSig,
      delSig,
      aggState: nextAgg,
      byChunkId: nextAgg.byChunkId,
      sectors: nextAgg.sectors,
      version: ++atlasSectorAggregateVersion
    };
    return atlasSectorCache;
  }

  const aggState = aggregateAtlasSectors({
    strokes,
    seedIndex: state.wallSeedIndex,
    deletedSnapshotStrokes: state.deletedSnapshotStrokesById,
    deletedStrokeIds: state.deletedCloudStrokeIds,
    useSeedIndex,
    sectorSize: WALL_SECTOR_SIZE
  });
  atlasSectorCache = {
    strokesRef: strokes,
    len,
    firstId,
    lastId,
    midId,
    seedSig,
    delSig,
    aggState,
    byChunkId: aggState.byChunkId,
    sectors: aggState.sectors,
    version: ++atlasSectorAggregateVersion
  };
  return atlasSectorCache;
}

const ATLAS_VIRTUAL_ROW_GAP = 8;
const ATLAS_VIRTUAL_ESTIMATED_ROW_H = 61;
const ATLAS_VIRTUAL_ESTIMATED_STRIDE = ATLAS_VIRTUAL_ESTIMATED_ROW_H + ATLAS_VIRTUAL_ROW_GAP;
const ATLAS_VIRTUAL_OVERSCAN = 8;

let atlasVirtualCleanup = null;
let atlasVirtualController = null;

function cleanupAtlasVirtualList() {
  if (typeof atlasVirtualCleanup === "function") {
    try { atlasVirtualCleanup(); } catch {}
  }
  atlasVirtualCleanup = null;
  atlasVirtualController = null;
}

function createAtlasSectorRowNode(sec, idx, total, currentChunkKey) {
  const isCurrent = sec.chunkId === currentChunkKey;
  const row = document.createElement("div");
  row.className = isCurrent ? "atlas-sector-row is-current" : "atlas-sector-row";
  row.dataset.jumpSector = `${sec.ax},${sec.ay}`;
  row.dataset.sectorIndex = String(idx);
  row.tabIndex = 0;
  row.setAttribute("role", "button");
  row.setAttribute("aria-posinset", String(idx + 1));
  row.setAttribute("aria-setsize", String(total));

  const left = document.createElement("div");
  left.className = "atlas-sector-left";

  const badge = document.createElement("span");
  badge.className = "atlas-sector-badge";
  badge.textContent = `${sec.ax}, ${sec.ay}`;

  const info = document.createElement("div");
  const name = document.createElement("div");
  name.className = "medium-name";
  name.textContent = `Sector (${sec.ax}, ${sec.ay})`;

  const desc = document.createElement("div");
  desc.className = "medium-desc";
  const strokeWord = sec.count === 1 ? "stroke" : "strokes";
  const artistCount = sec.artistCount ?? sec.artists?.size ?? 0;
  const artistWord = artistCount === 1 ? "artist" : "artists";
  desc.textContent = `${sec.count} ${strokeWord} · ${artistCount} ${artistWord}`;

  info.appendChild(name);
  info.appendChild(desc);
  left.appendChild(badge);
  left.appendChild(info);

  const action = document.createElement("span");
  action.className = "atlas-sector-action";
  action.textContent = isCurrent ? "HERE" : "WARP →";

  row.appendChild(left);
  row.appendChild(action);
  return row;
}

function mountAtlasVirtualSectors(scrollEl, containerEl, sectors, currentChunkKey) {
  cleanupAtlasVirtualList();
  if (!scrollEl || !containerEl || !Array.isArray(sectors) || sectors.length === 0) return;

  const topSpacer = containerEl.querySelector("#atlas-virtual-top");
  const itemsEl = containerEl.querySelector("#atlas-virtual-items");
  const bottomSpacer = containerEl.querySelector("#atlas-virtual-bottom");
  if (!topSpacer || !itemsEl || !bottomSpacer) return;

  const total = sectors.length;
  let rowStride = ATLAS_VIRTUAL_ESTIMATED_STRIDE;
  let measured = false;
  let mountedStart = -1;
  let mountedEnd = -1;
  let rafId = 0;

  const computeRange = (pinIndex = -1) => {
    if (total <= 40) {
      return { start: 0, end: total };
    }
    const listRect = containerEl.getBoundingClientRect();
    const scrollRect = scrollEl.getBoundingClientRect();
    const viewportH = scrollEl.clientHeight || window.innerHeight || 640;
    const visibleTop = Math.max(0, scrollRect.top - listRect.top);
    const visibleBottom = Math.max(visibleTop + viewportH, scrollRect.bottom - listRect.top);
    const firstVisible = Math.max(0, Math.min(total - 1, Math.floor(visibleTop / rowStride)));
    const lastVisible = Math.max(firstVisible + 1, Math.min(total, Math.ceil(visibleBottom / rowStride)));
    let start = Math.max(0, firstVisible - ATLAS_VIRTUAL_OVERSCAN);
    let end = Math.min(total, lastVisible + ATLAS_VIRTUAL_OVERSCAN);
    if (pinIndex >= 0 && pinIndex < total) {
      if (pinIndex < start) start = Math.max(0, pinIndex - 2);
      if (pinIndex >= end) end = Math.min(total, pinIndex + 3);
    }
    return { start, end };
  };

  const applyRange = (pinIndex = -1) => {
    const { start, end } = computeRange(pinIndex);
    if (start !== mountedStart || end !== mountedEnd) {
      const overlaps =
        mountedStart >= 0 &&
        mountedEnd > mountedStart &&
        start < mountedEnd &&
        end > mountedStart;

      if (overlaps) {
        while (mountedStart < start && itemsEl.firstElementChild) {
          itemsEl.firstElementChild.remove();
          mountedStart += 1;
        }
        while (mountedEnd > end && itemsEl.lastElementChild) {
          itemsEl.lastElementChild.remove();
          mountedEnd -= 1;
        }
        if (start < mountedStart) {
          const frag = document.createDocumentFragment();
          for (let i = start; i < mountedStart; i++) {
            frag.appendChild(createAtlasSectorRowNode(sectors[i], i, total, currentChunkKey));
          }
          itemsEl.insertBefore(frag, itemsEl.firstElementChild);
          mountedStart = start;
        }
        if (end > mountedEnd) {
          const frag = document.createDocumentFragment();
          for (let i = mountedEnd; i < end; i++) {
            frag.appendChild(createAtlasSectorRowNode(sectors[i], i, total, currentChunkKey));
          }
          itemsEl.appendChild(frag);
          mountedEnd = end;
        }
      } else {
        const frag = document.createDocumentFragment();
        for (let i = start; i < end; i++) {
          frag.appendChild(createAtlasSectorRowNode(sectors[i], i, total, currentChunkKey));
        }
        itemsEl.replaceChildren(frag);
        mountedStart = start;
        mountedEnd = end;
      }

      if (!measured && itemsEl.firstElementChild) {
        const rect = itemsEl.firstElementChild.getBoundingClientRect();
        if (rect && rect.height >= 32) {
          rowStride = Math.round((rect.height + ATLAS_VIRTUAL_ROW_GAP) * 10) / 10;
          measured = true;
        }
      }
    }

    topSpacer.style.height = mountedStart > 0 ? `${Math.round(mountedStart * rowStride)}px` : "0px";
    bottomSpacer.style.height = mountedEnd < total ? `${Math.round((total - mountedEnd) * rowStride)}px` : "0px";
  };

  const scheduleUpdate = () => {
    if (rafId) return;
    rafId = requestAnimationFrame(() => {
      rafId = 0;
      const activeIdx = document.activeElement && itemsEl.contains(document.activeElement)
        ? Number(document.activeElement.dataset?.sectorIndex ?? -1)
        : -1;
      applyRange(Number.isFinite(activeIdx) ? activeIdx : -1);
    });
  };

  const focusSectorIndex = (targetIdx) => {
    const clamped = Math.max(0, Math.min(total - 1, targetIdx));
    const listRect = containerEl.getBoundingClientRect();
    const scrollRect = scrollEl.getBoundingClientRect();
    const listOffsetTop = scrollEl.scrollTop + (listRect.top - scrollRect.top);
    const targetTop = listOffsetTop + clamped * rowStride;
    const targetBottom = targetTop + (rowStride - ATLAS_VIRTUAL_ROW_GAP);
    const viewTop = scrollEl.scrollTop;
    const viewBottom = viewTop + scrollEl.clientHeight;
    if (targetTop < viewTop + 12) {
      scrollEl.scrollTop = Math.max(0, targetTop - 12);
    } else if (targetBottom > viewBottom - 12) {
      scrollEl.scrollTop = Math.max(0, targetBottom - scrollEl.clientHeight + 12);
    }
    applyRange(clamped);
    const targetRow = itemsEl.querySelector(`[data-sector-index="${clamped}"]`);
    if (targetRow) {
      try { targetRow.focus({ preventScroll: true }); } catch { targetRow.focus(); }
    }
  };

  applyRange();

  scrollEl.addEventListener("scroll", scheduleUpdate, { passive: true });
  window.addEventListener("resize", scheduleUpdate, { passive: true });

  atlasVirtualController = {
    total,
    focusSectorIndex
  };
  atlasVirtualCleanup = () => {
    if (rafId) {
      cancelAnimationFrame(rafId);
      rafId = 0;
    }
    scrollEl.removeEventListener("scroll", scheduleUpdate);
    window.removeEventListener("resize", scheduleUpdate);
  };
}

function checkStrokeFrontier(worldX, worldY) {
  const sx = sectorCoord(worldX);
  const sy = sectorCoord(worldY);
  const populated = getPopulatedSectorMap();

  if (populated.size === 0) {
    const dist = Math.max(Math.abs(sx - 0), Math.abs(sy - 0));
    if (dist <= MAX_FRONTIER_SECTORS) {
      return { allowed: true, sx, sy, nearest: null };
    }
    return {
      allowed: false,
      sx,
      sy,
      nearest: { ax: 0, ay: 0, centerX: 0, centerY: 0 }
    };
  }

  let best = null;
  let bestCheb = Infinity;
  let bestDistSq = Infinity;

  for (const rec of populated.values()) {
    const cheb = Math.max(Math.abs(sx - rec.ax), Math.abs(sy - rec.ay));
    if (cheb <= MAX_FRONTIER_SECTORS) {
      return { allowed: true, sx, sy, nearest: null };
    }
    const targetX = rec.sumX / rec.count;
    const targetY = rec.sumY / rec.count;
    const dx = targetX - worldX;
    const dy = targetY - worldY;
    const distSq = dx * dx + dy * dy;
    if (cheb < bestCheb || (cheb === bestCheb && distSq < bestDistSq)) {
      bestCheb = cheb;
      bestDistSq = distSq;
      best = {
        ax: rec.ax,
        ay: rec.ay,
        centerX: targetX,
        centerY: targetY
      };
    }
  }

  return { allowed: false, sx, sy, nearest: best };
}

function showFrontierBlockedToast(nearest) {
  const target = nearest || { ax: 0, ay: 0, centerX: 0, centerY: 0 };
  showNotice(`Uncharted stone \u2014 draw within ${MAX_FRONTIER_SECTORS} sectors of existing art`, {
    actionLabel: "Nearest Art",
    durationMs: 5600,
    onAction: () => {
      const targetZoom = state.camera.zoom < 0.75 ? 1 : state.camera.zoom;
      glideCameraTo(target.centerX, target.centerY, targetZoom, 520);
    }
  });
}

// --- DOM References ---
const canvas = document.getElementById("wall-canvas");
const ctx =
  canvas.getContext("2d", { alpha: false, desynchronized: true }) ||
  canvas.getContext("2d", { alpha: false }) ||
  canvas.getContext("2d");
const presenceCanvas = document.getElementById("presence-canvas");
const presenceCtx = presenceCanvas ? presenceCanvas.getContext("2d") : null;
const presenceEdgeLayer = document.getElementById("presence-edge-layer");
const presenceOverlay = new PresenceNibOverlay();
const courtyardDelights = new CourtyardDelightsController({
  showWhisper: (msg) => showNotice(msg, { durationMs: 4200 }),
  playBrassRatchetTick: (pan) => studioAudio.playBrassRatchetTick(pan),
  playHardCanShake: () => studioAudio.playHardCanShake(),
  playPerfectCircleChime: () => studioAudio.playPerfectCircleChime(),
  playCourtyardBell: () => studioAudio.playCourtyardBell(),
  playCourtyardBreeze: () => studioAudio.playCourtyardBreeze(),
  playStudioTick: () => studioAudio.playStudioTick(),
  requestOverlayFrame: () => ensurePresenceLoop(),
  getViewportSize: () => ({ w: viewW, h: viewH, animationsEnabled: perfSettings().animationsEnabled !== false })
});
let courtyardLandmarkTimer = null;
const elHudTop = document.querySelector(".hud-top");
const elHudRight = document.querySelector(".hud-right");
const elHudBottom = document.querySelector(".hud-bottom");
const minimapCard = document.getElementById("minimap-card");
const minimapHeader = document.getElementById("minimap-header");
const minimapCanvas = document.getElementById("minimap-canvas");
const modalRoot = document.getElementById("modal-root");
const emptyWhisper = document.getElementById("empty-whisper");

// --- Sketching Flow Hold + Per-Zone Edge-Proximity 0% HUD Fade ---
const HUD_FADE_OUT_DELAY_MS = 180;
const HUD_BURST_WINDOW_MS = 1400;
const HUD_SINGLE_HOLD_MS = 650;
const HUD_BURST_HOLD_MS = 1300;
const HUD_EDGE_ENTER_PAD = 52;
const HUD_EDGE_EXIT_PAD = 72;

const hudFade = (() => {
  const zones = [
    { el: elHudTop, childSelector: ".hud-group, .server-quota-bar:not(.hidden), .banner:not(.hidden)", rects: [], hidden: false },
    { el: elHudRight, childSelector: null, rects: [], hidden: false },
    { el: elHudBottom, childSelector: ".nav-tip-card:not(.hidden), .inspector-card:not(.hidden), .pigment-drawer:not(.hidden), .frontier-pill:not(.hidden), .atelier-dock:not(.hidden), .gazer-bar:not(.hidden)", rects: [], hidden: false },
    { el: minimapCard, childSelector: null, rects: [], hidden: false }
  ];

  let strokeLive = false;
  let flowDimmed = false;
  let burstCount = 0;
  let lastStrokeEndMs = 0;
  let fadeDelayTimer = null;
  let wakeTimer = null;

  function clearEdgeHides() {
    for (const z of zones) {
      if (z.hidden && z.el) {
        z.el.classList.remove("hud-edge-hide");
      }
      z.hidden = false;
    }
  }

  function cacheZoneRects() {
    for (const z of zones) {
      z.rects = [];
      if (!z.el || z.el.classList.contains("hidden")) continue;
      if (z.childSelector) {
        const nodes = z.el.querySelectorAll(z.childSelector);
        for (const node of nodes) {
          const r = node.getBoundingClientRect();
          if (r.width > 1 && r.height > 1) z.rects.push(r);
        }
      } else {
        const r = z.el.getBoundingClientRect();
        if (r.width > 1 && r.height > 1) z.rects.push(r);
      }
    }
  }

  function pointNearAnyRect(x, y, rects, pad) {
    for (const r of rects) {
      if (x >= r.left - pad && x <= r.right + pad && y >= r.top - pad && y <= r.bottom + pad) {
        return true;
      }
    }
    return false;
  }

  function wakeNow() {
    if (fadeDelayTimer) { clearTimeout(fadeDelayTimer); fadeDelayTimer = null; }
    if (wakeTimer) { clearTimeout(wakeTimer); wakeTimer = null; }
    strokeLive = false;
    flowDimmed = false;
    document.body.classList.remove("stroke-live", "hud-flow-dim");
    clearEdgeHides();
  }

  function updatePointer(clientX, clientY) {
    if (!strokeLive || !perfSettings().animationsEnabled) return;
    for (const z of zones) {
      if (!z.el || z.rects.length === 0) continue;
      const pad = z.hidden ? HUD_EDGE_EXIT_PAD : HUD_EDGE_ENTER_PAD;
      const shouldHide = pointNearAnyRect(clientX, clientY, z.rects, pad);
      if (shouldHide !== z.hidden) {
        z.hidden = shouldHide;
        z.el.classList.toggle("hud-edge-hide", shouldHide);
      }
    }
  }

  function beginStroke(clientX, clientY) {
    if (!perfSettings().animationsEnabled) {
      wakeNow();
      return;
    }
    if (fadeDelayTimer) { clearTimeout(fadeDelayTimer); fadeDelayTimer = null; }
    if (wakeTimer) { clearTimeout(wakeTimer); wakeTimer = null; }

    const now = performance.now();
    if (lastStrokeEndMs > 0 && now - lastStrokeEndMs <= HUD_BURST_WINDOW_MS) {
      burstCount += 1;
    } else {
      burstCount = 1;
    }

    strokeLive = true;
    document.body.classList.add("stroke-live");
    cacheZoneRects();
    updatePointer(clientX, clientY);

    if (flowDimmed || burstCount >= 2) {
      flowDimmed = true;
      document.body.classList.add("hud-flow-dim");
    } else {
      fadeDelayTimer = setTimeout(() => {
        fadeDelayTimer = null;
        if (strokeLive && perfSettings().animationsEnabled) {
          flowDimmed = true;
          document.body.classList.add("hud-flow-dim");
        }
      }, HUD_FADE_OUT_DELAY_MS);
    }
  }

  function endStroke(cancelled = false) {
    if (fadeDelayTimer) { clearTimeout(fadeDelayTimer); fadeDelayTimer = null; }
    strokeLive = false;
    document.body.classList.remove("stroke-live");
    clearEdgeHides();

    if (cancelled || !perfSettings().animationsEnabled) {
      wakeNow();
      return;
    }
    lastStrokeEndMs = performance.now();
    if (!flowDimmed) return;

    const holdMs = burstCount >= 2 ? HUD_BURST_HOLD_MS : HUD_SINGLE_HOLD_MS;
    if (wakeTimer) clearTimeout(wakeTimer);
    wakeTimer = setTimeout(() => {
      wakeTimer = null;
      flowDimmed = false;
      document.body.classList.remove("hud-flow-dim");
    }, holdMs);
  }

  // Instant wake when the user intentionally moves onto or presses any HUD control during post-lift hold
  const wakeIfHolding = (e) => {
    if (strokeLive || !flowDimmed) return;
    if (e.type === "pointerenter" && e.pointerType !== "mouse") return;
    wakeNow();
  };
  for (const z of zones) {
    if (!z.el) continue;
    z.el.addEventListener("pointerdown", wakeIfHolding, true);
    z.el.addEventListener("pointerenter", wakeIfHolding, true);
  }

  return { beginStroke, updatePointer, endStroke, wakeNow };
})();

const elSpaceSwitcherBtn = document.getElementById("btn-space-switcher");
const elSpaceToneDot = document.getElementById("space-tone-dot");
const elSpaceSwitcherLabel = document.getElementById("space-switcher-label");
const elTvPaintersWorld = document.getElementById("tv-painters-world");
// Lazy-loaded TV Painters facade (defers ~83 KB tv-painters.js until the user enters TV Painters)
const tvPainters = (() => {
  let controller = null;
  let loadPromise = null;
  let openRequestSeq = 0;

  const ensureController = () => {
    if (controller) return Promise.resolve(controller);
    if (!loadPromise) {
      loadPromise = import("./tv-painters.js?v=1")
        .then((mod) => {
          controller = mod.createTvPaintersController({
            rootEl: elTvPaintersWorld,
            cloud,
            getUser: () => state.user,
            getArtistName: () => sanitizeCustomArtistName(activeProfile().artistName, "Wall Artist"),
            canModerate: () => canModerate(),
            onExitToPublic: () => {
              tvPainters.close();
              enterPublicWall(false);
              renderHUD();
            },
            onOpenSpaceSwitcher: () => {
              state.managingStudioId = null;
              state.confirmDeleteStudioId = null;
              openModal("private_studios");
            },
            onRequestSignIn: (reason) => openSignInModal(reason || "tv_painters"),
            showNotice
          });
          return controller;
        })
        .catch((err) => {
          loadPromise = null;
          throw err;
        });
    }
    return loadPromise;
  };

  return {
    isOpen() {
      return controller ? controller.isOpen() : false;
    },
    close() {
      openRequestSeq += 1;
      if (controller) controller.close();
    },
    onAuthChanged() {
      if (controller) controller.onAuthChanged();
    },
    handleKeyDown(e) {
      if (controller && controller.isOpen()) controller.handleKeyDown(e);
    },
    async open(opts) {
      const seq = ++openRequestSeq;
      if (controller) {
        controller.open(opts);
        renderHUD();
        return;
      }
      try {
        const inst = await ensureController();
        if (seq !== openRequestSeq) return;
        inst.open(opts);
        renderHUD();
      } catch (err) {
        console.warn("Failed to load TV Painters module:", err);
        showNotice("Could not open TV Painters studio. Please try again.");
      }
    },
    async openEaselOrSetup() {
      if (controller) {
        controller.openEaselOrSetup();
        return;
      }
      try {
        const inst = await ensureController();
        if (inst.isOpen()) inst.openEaselOrSetup();
      } catch (err) {
        console.warn("Failed to load TV Painters studio:", err);
      }
    }
  };
})();
const elStudioReadonlyBanner = document.getElementById("studio-readonly-banner");
const elStudioReadonlyText = document.getElementById("studio-readonly-text");
const elReadonlyExportBtn = document.getElementById("btn-readonly-export");
const elAtlasBtn = document.getElementById("btn-atlas");
const elAtlasLabel = document.getElementById("atlas-label");
const elSyncDot = document.getElementById("sync-dot");
const elRefreshWallBtn = document.getElementById("btn-refresh-wall");
const elQuotaBtn = document.getElementById("btn-quota");
const elQuotaLabel = document.getElementById("quota-label");
const elAdminTopBtn = document.getElementById("btn-admin-console");
const elUndoBtn = document.getElementById("btn-undo");
const elRedoBtn = document.getElementById("btn-redo");
const IS_MAC_PLATFORM = /Mac|iPhone|iPad|iPod/i.test(navigator.platform || navigator.userAgent || "");
if (elUndoBtn) {
  elUndoBtn.title = IS_MAC_PLATFORM ? "Undo last stroke (⌘Z)" : "Undo last stroke (Ctrl+Z)";
}
if (elRedoBtn) {
  elRedoBtn.title = IS_MAC_PLATFORM ? "Redo undone stroke (⌘⇧Z)" : "Redo undone stroke (Ctrl+Y)";
}
const elGazerBtn = document.getElementById("btn-gazer");
const elSignInBtn = document.getElementById("btn-signin");
const elSignInPrefix = document.getElementById("signin-local-prefix");
const elSignInLabel = document.getElementById("signin-label");
const elServerQuotaBar = document.getElementById("server-quota-bar");
const elDismissServerQuotaBtn = document.getElementById("btn-dismiss-server-quota");
const elBanner = document.getElementById("status-banner");
const elUnlockBanner = document.getElementById("unlock-banner");
const elZoomReadout = document.getElementById("zoom-readout");
const elMinimapToggle = document.getElementById("btn-minimap-toggle");
const elGridToggle = document.getElementById("btn-grid-toggle");
const elSoundToggle = document.getElementById("btn-sound-toggle");
const elNavTipCard = document.getElementById("nav-tip-card");
const elInspector = document.getElementById("inspector-card");
const elPigmentDrawer = document.getElementById("pigment-drawer");
const elKitTabs = document.getElementById("kit-tabs");
const elKitTabAtelier = document.getElementById("kit-tab-atelier");
const elKitTabDrafting = document.getElementById("kit-tab-drafting");
const elKitTabStreet = document.getElementById("kit-tab-street");
const elToolSectionLabel = document.getElementById("tool-section-label");
const elGuideSection = document.getElementById("guide-section");
const elGuideRow = document.getElementById("guide-row");
const elGuideBar = document.getElementById("guide-bar");
const elStencilSection = document.getElementById("stencil-section");
const elStencilRow = document.getElementById("stencil-row");
const elStencilBar = document.getElementById("stencil-bar");
const elSwatchRow = document.getElementById("swatch-row");
const elActivePigmentName = document.getElementById("active-pigment-name");
const elMasterSwatchRow = document.getElementById("master-swatch-row");
const elMasterPigmentMeta = document.getElementById("master-pigment-meta");
const elTipSlider = document.getElementById("tip-slider");
const elTipLabel = document.getElementById("tip-label");
const elOpacitySlider = document.getElementById("opacity-slider");
const elOpacityLabel = document.getElementById("opacity-label");
const elNibPreviewCanvas = document.getElementById("nib-preview-canvas");
const elNibPreviewTool = document.getElementById("nib-preview-tool");
const elNibPressurePill = document.getElementById("nib-pressure-pill");
const elSwatchPadFrame = document.getElementById("swatch-pad-frame");
const elSwatchPadCanvas = document.getElementById("swatch-pad-canvas");
const elSwatchPadEmpty = document.getElementById("swatch-pad-empty");
const elSwatchPadClearBtn = document.getElementById("btn-swatch-pad-clear");
const elSwatchPadCtx = elSwatchPadCanvas
  ? elSwatchPadCanvas.getContext("2d", { alpha: false }) || elSwatchPadCanvas.getContext("2d")
  : null;
const elBlendRow = document.getElementById("blend-row");
const elResetMediumBtn = document.getElementById("btn-reset-medium");
const elFrontierPill = document.getElementById("frontier-pill");
const elDock = document.getElementById("atelier-dock");
const elGazerBar = document.getElementById("gazer-bar");
const elGazerStrollBtn = document.getElementById("btn-gazer-stroll");
const elGazerStrollIcon = document.getElementById("gazer-stroll-icon");
const elGazerStrollLabel = document.getElementById("gazer-stroll-label");
const elGazerHideHudBtn = document.getElementById("btn-gazer-hide-hud");
const elGazerHudRestoreBtn = document.getElementById("gazer-hud-restore-btn");
const elGazerHudHint = document.getElementById("gazer-hud-hint");
const elToolRow = document.getElementById("tool-row");
const elPigmentToggle = document.getElementById("btn-pigment-toggle");
const elActiveToolIcon = document.getElementById("active-tool-icon");
const elActiveToolLabel = document.getElementById("active-tool-label");
const elPigmentDot = document.getElementById("pigment-dot");
const elBrushCursorRing = document.getElementById("brush-cursor-ring");
const elBrushWheelHud = document.getElementById("brush-wheel-hud");
const elBrushWheelSwatch = document.getElementById("brush-wheel-swatch");
const elBrushWheelValue = document.getElementById("brush-wheel-value");
const elShortcutsKbdBtn = document.getElementById("btn-shortcuts-kbd");
const elHudTooltip = document.getElementById("hud-tooltip");

function setHudTooltip(el, text) {
  if (!el) return;
  const nextText = String(text || "");
  el.dataset.tooltip = nextText;
  if (el.hasAttribute("title")) {
    el.removeAttribute("title");
  }
  if (hudTooltipController.activeTarget === el) {
    hudTooltipController.refresh();
  }
}

const hudTooltipController = (() => {
  let activeTarget = null;
  let showTimer = null;
  let hideTimer = null;
  let lastClosedAt = 0;

  function canShowDesktopTooltips() {
    if (!elHudTooltip || typeof window.matchMedia !== "function") return false;
    return window.matchMedia("(hover: hover) and (pointer: fine)").matches;
  }

  function renderTooltipContent(rawText) {
    if (!elHudTooltip) return;
    const text = String(rawText || "").trim();
    elHudTooltip.textContent = "";
    const splitIdx = text.lastIndexOf(" · ");
    if (splitIdx > 0) {
      const labelPart = text.slice(0, splitIdx);
      const kbdPart = text.slice(splitIdx + 3).trim();
      if (kbdPart.length > 0 && kbdPart.length <= 6 && !/\s/.test(kbdPart)) {
        const span = document.createElement("span");
        span.textContent = labelPart;
        const kbd = document.createElement("kbd");
        kbd.className = "hud-tooltip-kbd";
        kbd.textContent = kbdPart;
        elHudTooltip.append(span, kbd);
        return;
      }
    }
    elHudTooltip.textContent = text;
  }

  function positionTooltip(target) {
    if (!elHudTooltip || !target) return;
    const rect = target.getBoundingClientRect();
    const tipRect = elHudTooltip.getBoundingClientRect();
    const side = target.dataset.tooltipSide || (rect.left > window.innerWidth * 0.72 ? "left" : "bottom");
    const gap = 9;
    let left = rect.left + (rect.width - tipRect.width) / 2;
    let top = rect.bottom + gap;
    if (side === "left") {
      left = rect.left - tipRect.width - gap;
      top = rect.top + (rect.height - tipRect.height) / 2;
    } else if (side === "top") {
      left = rect.left + (rect.width - tipRect.width) / 2;
      top = rect.top - tipRect.height - gap;
    }
    const maxLeft = Math.max(8, window.innerWidth - tipRect.width - 8);
    const maxTop = Math.max(8, window.innerHeight - tipRect.height - 8);
    left = Math.min(maxLeft, Math.max(8, left));
    top = Math.min(maxTop, Math.max(8, top));
    elHudTooltip.style.left = `${Math.round(left)}px`;
    elHudTooltip.style.top = `${Math.round(top)}px`;
  }

  function hideImmediate() {
    if (showTimer != null) {
      clearTimeout(showTimer);
      showTimer = null;
    }
    if (hideTimer != null) {
      clearTimeout(hideTimer);
      hideTimer = null;
    }
    if (activeTarget) {
      lastClosedAt = performance.now();
    }
    activeTarget = null;
    if (!elHudTooltip) return;
    elHudTooltip.classList.remove("visible");
    elHudTooltip.classList.add("hidden");
    elHudTooltip.setAttribute("aria-hidden", "true");
  }

  function showNow(target) {
    if (!elHudTooltip || !target || !target.isConnected) {
      hideImmediate();
      return;
    }
    if (!canShowDesktopTooltips() || state.activeModal || document.body.classList.contains("gazer-hud-hidden") || document.body.classList.contains("stroll-hud-auto-hidden")) {
      hideImmediate();
      return;
    }
    const text = target.dataset.tooltip || "";
    if (!text) {
      hideImmediate();
      return;
    }
    if (target.hasAttribute("title")) target.removeAttribute("title");
    renderTooltipContent(text);
    elHudTooltip.classList.remove("hidden");
    elHudTooltip.classList.remove("visible");
    positionTooltip(target);
    elHudTooltip.setAttribute("aria-hidden", "false");
    requestAnimationFrame(() => {
      if (activeTarget === target && elHudTooltip) {
        elHudTooltip.classList.add("visible");
      }
    });
  }

  function scheduleShow(target, fromFocus = false) {
    if (!target || !canShowDesktopTooltips()) return;
    if (target.hasAttribute("title")) target.removeAttribute("title");
    if (showTimer != null) {
      clearTimeout(showTimer);
      showTimer = null;
    }
    if (hideTimer != null) {
      clearTimeout(hideTimer);
      hideTimer = null;
    }
    const warm = activeTarget !== null || (performance.now() - lastClosedAt) < 280;
    activeTarget = target;
    const delayMs = warm ? 120 : (fromFocus ? 220 : 360);
    showTimer = setTimeout(() => {
      showTimer = null;
      showNow(target);
    }, delayMs);
  }

  function refresh() {
    if (!activeTarget || !elHudTooltip || elHudTooltip.classList.contains("hidden")) return;
    renderTooltipContent(activeTarget.dataset.tooltip || "");
    positionTooltip(activeTarget);
  }

  function bind() {
    if (!elHudTooltip) return;
    document.addEventListener("mouseover", (e) => {
      const target = e.target?.closest?.("[data-tooltip]");
      if (!target) {
        if (activeTarget) hideImmediate();
        return;
      }
      if (target === activeTarget) return;
      scheduleShow(target, false);
    });
    document.addEventListener("mouseout", (e) => {
      if (!activeTarget) return;
      const related = e.relatedTarget?.closest?.("[data-tooltip]");
      if (related === activeTarget) return;
      if (e.target?.closest?.("[data-tooltip]") === activeTarget && !related) {
        hideImmediate();
      }
    });
    document.addEventListener("focusin", (e) => {
      const target = e.target?.closest?.("[data-tooltip]");
      if (!target) return;
      // Avoid hover tooltips appearing on mouse click focus
      if (typeof target.matches === "function" && !target.matches(":focus-visible")) return;
      scheduleShow(target, true);
    });
    document.addEventListener("focusout", () => {
      if (activeTarget) hideImmediate();
    });
    window.addEventListener("pointerdown", hideImmediate, { passive: true });
    window.addEventListener("wheel", hideImmediate, { passive: true });
    window.addEventListener("blur", hideImmediate);
    window.addEventListener("resize", hideImmediate, { passive: true });
  }

  return {
    get activeTarget() { return activeTarget; },
    bind,
    hide: hideImmediate,
    refresh
  };
})();

const BRUSH_WHEEL_HUD_HIDE_MS = 750;
const wheelGestureController = createWheelGestureController();
const brushCursor = {
  visible: false,
  x: 0,
  y: 0,
  pointerType: "",
  adjustTimer: null,
  hudTimer: null
};

let canvasCursorHover = "";
let canvasCursorHoverCheckMs = 0;

function isDrawBrushCursorEligible() {
  if (state.activeModal) return false;
  if (state.wallGazer || isCurrentSpaceReadOnly()) return false;
  if (spaceReturnMode !== null) return false;
  if (state.mode !== "draw") return false;
  if (activeStencilHandle || activeGuideHandle || canvasCursorHover.startsWith("handle-")) return false;
  if (brushCursor.pointerType === "touch") return false;
  return true;
}

const canvasCursorCache = {
  mode: "",
  interaction: "",
  tool: "",
  eraser: "",
  spacePan: "",
  gazer: "",
  hover: "",
  guide: "",
  stencil: ""
};

function setCanvasCursorAttr(key, attrName, nextVal) {
  if (canvasCursorCache[key] === nextVal) return;
  canvasCursorCache[key] = nextVal;
  if (nextVal) {
    canvas.setAttribute(attrName, nextVal);
  } else {
    canvas.removeAttribute(attrName);
  }
}

function resolveCanvasInteractionState(resolvedMode) {
  if (activeStencilHandle) return `handle-${activeStencilHandle}`;
  if (activeGuideHandle) return `handle-${activeGuideHandle}`;
  if (drawingActive) return "drawing";
  if (state.selectionBox && singleDragTotal >= 4) return "selecting";
  if (state.zoomBox && singleDragTotal >= 4) return "zooming";
  if ((resolvedMode === "pan" || resolvedMode === "stroll") && activeStrokePointerId !== null && !multiTouchActive) {
    return "panning";
  }
  return "idle";
}

function syncCanvasCursorState() {
  if (!canvas) return;
  const readOnlySpace = isCurrentSpaceReadOnly();
  const baseMode = (state.wallGazer || readOnlySpace) && state.mode === "draw" ? "pan" : state.mode;
  const resolvedMode = state.wallGazer && state.galleryStroll && baseMode === "pan" ? "stroll" : baseMode;
  const interaction = resolveCanvasInteractionState(resolvedMode);
  const toolId = state.selectedTool?.id || "graphite_pencil";
  const isEraser = Boolean(state.selectedTool?.isEraser || toolId === "eraser") ? "true" : "";
  const spacePan = spaceReturnMode !== null ? "true" : "";
  const gazer = state.wallGazer ? "true" : "";
  const hover = interaction === "idle" && !state.activeModal ? canvasCursorHover : "";
  const guide = !state.wallGazer && state.activeGuide?.type ? state.activeGuide.type : "";
  const stencil = !state.wallGazer && state.activeStencil?.shape ? state.activeStencil.shape : "";

  if (canvasCursorCache.mode !== resolvedMode) {
    canvasCursorHoverCheckMs = 0;
  }
  setCanvasCursorAttr("mode", "data-mode", resolvedMode);
  setCanvasCursorAttr("interaction", "data-interaction", interaction);
  setCanvasCursorAttr("tool", "data-tool", toolId);
  setCanvasCursorAttr("eraser", "data-eraser", isEraser);
  setCanvasCursorAttr("spacePan", "data-space-pan", spacePan);
  setCanvasCursorAttr("gazer", "data-gazer", gazer);
  setCanvasCursorAttr("hover", "data-hover", hover);
  setCanvasCursorAttr("guide", "data-guide", guide);
  setCanvasCursorAttr("stencil", "data-stencil", stencil);
}

function clearCanvasCursorHover() {
  if (!canvasCursorHover) return;
  canvasCursorHover = "";
  syncCanvasCursorState();
}

function updateCanvasHoverOnMove(e) {
  if (!e || (e.pointerType && e.pointerType !== "mouse")) {
    clearCanvasCursorHover();
    return;
  }
  if (activePointers.size > 0 || e.buttons !== 0 || state.activeModal || drawingActive || pendingTouchStroke || activeStencilHandle || activeGuideHandle) {
    clearCanvasCursorHover();
    return;
  }
  if (state.activeStencil || state.activeGuide) {
    const sHandle = hitTestActiveStencilHandle(e.clientX, e.clientY);
    const gHandle = sHandle ? null : hitTestActiveGuideHandle(e.clientX, e.clientY);
    const handle = sHandle || gHandle;
    if (handle) {
      const nextHandleHover = `handle-${handle}`;
      if (canvasCursorHover !== nextHandleHover) {
        canvasCursorHover = nextHandleHover;
        syncCanvasCursorState();
        syncBrushCursorRing();
      }
      return;
    }
  }
  const baseMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
  if (baseMode === "select" || (state.wallGazer && baseMode === "pan")) {
    const now = performance.now();
    if (now - canvasCursorHoverCheckMs < 36) return;
    canvasCursorHoverCheckMs = now;
    const strokes = activeStrokes();
    let nextHover = "";
    if (strokes.length > 0) {
      const wPt = screenToWorld(e.clientX, e.clientY);
      const hit = findNearestStroke(
        strokes,
        wPt.x,
        wPt.y,
        Math.max(8, Math.min(85, 26 / state.camera.zoom)),
        getSpatialIndex(strokes)
      );
      if (hit) nextHover = "art";
    }
    if (canvasCursorHover !== nextHover) {
      canvasCursorHover = nextHover;
      syncCanvasCursorState();
    }
    return;
  }
  clearCanvasCursorHover();
}

function syncBrushCursorRing() {
  if (!elBrushCursorRing) return;
  if (!brushCursor.visible || !isDrawBrushCursorEligible()) {
    elBrushCursorRing.classList.add("hidden");
    return;
  }
  const diameterPx = Math.max(4, Math.min(320, state.strokeWidth * state.camera.zoom));
  const half = diameterPx * 0.5;
  const opacity = Math.max(0.15, Math.min(1, Number(state.strokeOpacity) || 1));
  const tintAlpha = Number((0.05 + opacity * 0.25).toFixed(3));
  elBrushCursorRing.classList.remove("hidden");
  elBrushCursorRing.style.width = `${diameterPx.toFixed(1)}px`;
  elBrushCursorRing.style.height = `${diameterPx.toFixed(1)}px`;
  elBrushCursorRing.style.transform = `translate3d(${(brushCursor.x - half).toFixed(1)}px, ${(brushCursor.y - half).toFixed(1)}px, 0)`;
  elBrushCursorRing.style.setProperty("--cursor-tint", argbToRgba(state.selectedColor, tintAlpha));
  elBrushCursorRing.style.opacity = String(Number((0.42 + opacity * 0.58).toFixed(2)));
}

function updateBrushCursorHover(e) {
  if (!e) return;
  const pType = e.pointerType || "mouse";
  if (pType === "touch") {
    brushCursor.pointerType = "touch";
    brushCursor.visible = false;
    syncBrushCursorRing();
    return;
  }
  brushCursor.pointerType = pType;
  brushCursor.x = e.clientX;
  brushCursor.y = e.clientY;
  brushCursor.visible = true;
  syncBrushCursorRing();
}

function hideBrushCursor() {
  brushCursor.visible = false;
  syncBrushCursorRing();
}

function pulseBrushCursorAdjustState() {
  if (!elBrushCursorRing) return;
  elBrushCursorRing.classList.add("is-adjusting");
  if (brushCursor.adjustTimer !== null) clearTimeout(brushCursor.adjustTimer);
  brushCursor.adjustTimer = setTimeout(() => {
    brushCursor.adjustTimer = null;
    elBrushCursorRing.classList.remove("is-adjusting");
  }, BRUSH_WHEEL_HUD_HIDE_MS);
}

function showBrushWheelHud(label, clientX, clientY, showSwatch = true) {
  if (!elBrushWheelHud || !elBrushWheelValue) return;
  elBrushWheelValue.textContent = label;
  if (elBrushWheelSwatch) {
    elBrushWheelSwatch.style.display = showSwatch ? "inline-block" : "none";
    if (showSwatch) {
      elBrushWheelSwatch.style.background = argbToRgba(state.selectedColor, state.strokeOpacity);
    }
  }
  const ringRadius = Math.max(8, Math.min(160, (state.strokeWidth * state.camera.zoom) * 0.5));
  const offsetX = Math.max(16, Math.min(48, ringRadius + 10));
  const offsetY = Math.max(26, Math.min(54, ringRadius + 12));
  const rawX = clientX + offsetX;
  const rawY = clientY - offsetY;
  const maxX = Math.max(12, window.innerWidth - 96);
  const clampedX = Math.max(12, Math.min(maxX, rawX));
  const clampedY = Math.max(12, Math.min(window.innerHeight - 36, rawY < 16 ? clientY + offsetY : rawY));
  elBrushWheelHud.style.transform = `translate3d(${Math.round(clampedX)}px, ${Math.round(clampedY)}px, 0)`;
  elBrushWheelHud.classList.add("visible");
  if (brushCursor.hudTimer !== null) clearTimeout(brushCursor.hudTimer);
  brushCursor.hudTimer = setTimeout(() => {
    brushCursor.hudTimer = null;
    elBrushWheelHud.classList.remove("visible");
  }, BRUSH_WHEEL_HUD_HIDE_MS);
}

function applyBrushWidth(nextWidth) {
  const minW = Number(state.selectedTool?.minWidth) || 1;
  const maxW = Number(state.selectedTool?.maxWidth) || 32;
  const clamped = Math.max(minW, Math.min(maxW, Number(nextWidth) || minW));
  state.strokeWidth = clamped;
  if (elTipSlider) {
    elTipSlider.min = String(minW);
    elTipSlider.max = String(maxW);
    elTipSlider.step = "0.1";
    elTipSlider.value = String(clamped);
  }
  if (elTipLabel) {
    elTipLabel.textContent = `TIP ${formatBrushSizeValue(clamped).replace(" ", "")}`;
  }
  saveCurrentMediumSettings();
  updateNibPreview();
  syncBrushCursorRing();
}

function applyBrushOpacity(nextOpacity) {
  const clamped = Math.max(0.15, Math.min(1, Number(nextOpacity) || 1));
  state.strokeOpacity = clamped;
  if (elOpacitySlider) {
    elOpacitySlider.value = String(clamped);
  }
  if (elOpacityLabel) {
    elOpacityLabel.textContent = `OPACITY ${formatOpacityValue(clamped)}`;
  }
  if (elPigmentDot) {
    elPigmentDot.style.background = argbToRgba(state.selectedColor, state.strokeOpacity);
  }
  if (elActiveToolIcon) {
    elActiveToolIcon.innerHTML = toolSwatchSvg(state.selectedTool.id, state.selectedColor, state.strokeOpacity);
  }
  if (elToolRow) {
    elToolRow.querySelectorAll(".tool-chip").forEach((btn) => {
      const card = btn.querySelector(".tool-swatch-card");
      const oldSvg = card?.querySelector("svg:not(.tool-chip-icon)");
      if (card && oldSvg) {
        oldSvg.outerHTML = toolSwatchSvg(btn.dataset.tool, state.selectedColor, state.strokeOpacity);
      }
    });
  }
  saveCurrentMediumSettings();
  updateNibPreview();
  syncBrushCursorRing();
}

const MAX_SWATCH_PAD_STROKES = 60;
let swatchPadStrokes = [];
let swatchPadDraftPoints = [];
let swatchPadDraftSeed = Math.floor(Math.random() * 1_000_000) + 1;
let swatchPadPointerId = null;
let swatchPadPointerType = "";
let swatchPadRenderRafId = null;
let lastSwatchPadSurfaceKey = "";

function syncSwatchPadControls(surfaceTone = activeSurfaceTone()) {
  const hasMarks = swatchPadStrokes.length > 0 || swatchPadDraftPoints.length > 0;
  if (elSwatchPadFrame) {
    const tone = studioSurfaceToneById(surfaceTone);
    elSwatchPadFrame.classList.toggle("is-dark-surface", Boolean(tone.isDark));
  }
  if (elSwatchPadEmpty) {
    elSwatchPadEmpty.classList.toggle("hidden", hasMarks);
  }
  if (elSwatchPadClearBtn) {
    elSwatchPadClearBtn.disabled = !hasMarks;
  }
}

function renderSwatchPad() {
  if (!elSwatchPadCanvas || !elSwatchPadCtx) return;
  if (state.wallGazer || !state.showPigments) return;

  const rect = elSwatchPadCanvas.getBoundingClientRect();
  const w = Math.round(rect.width || elSwatchPadCanvas.clientWidth || 0);
  const h = Math.round(rect.height || elSwatchPadCanvas.clientHeight || 0);
  if (w < 16 || h < 16) return;

  const dpr = Math.max(1, window.devicePixelRatio || 1);
  const pxW = Math.max(1, Math.round(w * dpr));
  const pxH = Math.max(1, Math.round(h * dpr));
  if (elSwatchPadCanvas.width !== pxW || elSwatchPadCanvas.height !== pxH) {
    elSwatchPadCanvas.width = pxW;
    elSwatchPadCanvas.height = pxH;
  }
  elSwatchPadCtx.setTransform(dpr, 0, 0, dpr, 0, 0);

  const richGrain = perfSettings().richSurfaceGrain;
  const surfaceTone = activeSurfaceTone();
  const swatchCam = { centerX: w * 0.5, centerY: h * 0.5, zoom: 1 };

  drawInfiniteWallSurface(elSwatchPadCtx, w, h, swatchCam, richGrain, state.gridStyle, false, surfaceTone);

  for (let i = 0; i < swatchPadStrokes.length; i++) {
    drawStrokeTactile(elSwatchPadCtx, swatchPadStrokes[i], w, h, swatchCam, 1.0, richGrain);
  }

  if (swatchPadDraftPoints.length > 0) {
    const xs = swatchPadDraftPoints.map((pt) => pt.x);
    const ys = swatchPadDraftPoints.map((pt) => pt.y);
    const hasPressure = swatchPadDraftPoints.some((pt) => typeof pt.p === "number" && pt.p >= 0);
    const ps = hasPressure
      ? swatchPadDraftPoints.map((pt) => (typeof pt.p === "number" && pt.p >= 0 ? pt.p : 0.5))
      : undefined;
    drawStrokeTactile(
      elSwatchPadCtx,
      {
        id: null,
        toolId: state.selectedTool?.id || "graphite_pencil",
        colorArgb: state.selectedColor,
        strokeWidth: state.strokeWidth,
        opacity: state.strokeOpacity,
        blendMode: state.selectedBlendMode || "normal",
        seed: swatchPadDraftSeed,
        pointsX: xs,
        pointsY: ys,
        ...(ps ? { pointsP: ps } : {}),
        minX: Math.min(...xs),
        maxX: Math.max(...xs),
        minY: Math.min(...ys),
        maxY: Math.max(...ys)
      },
      w,
      h,
      swatchCam,
      1.0,
      richGrain
    );
  }

  syncSwatchPadControls(surfaceTone);
}

function scheduleSwatchPadRender() {
  if (swatchPadRenderRafId !== null) return;
  swatchPadRenderRafId = requestAnimationFrame(() => {
    swatchPadRenderRafId = null;
    renderSwatchPad();
  });
}

function releaseSwatchPadPointerCaptureSafe(pointerId) {
  if (!elSwatchPadCanvas || pointerId === null || pointerId === undefined) return;
  try {
    if (typeof elSwatchPadCanvas.hasPointerCapture === "function" && elSwatchPadCanvas.hasPointerCapture(pointerId)) {
      elSwatchPadCanvas.releasePointerCapture(pointerId);
    }
  } catch {}
}

function commitSwatchPadDraft() {
  const raw = swatchPadDraftPoints;
  const seed = swatchPadDraftSeed;
  swatchPadDraftPoints = [];
  if (!raw.length) {
    scheduleSwatchPadRender();
    return;
  }
  const prepared = simplifyPoints(raw);
  if (prepared.length >= 2) {
    const xs = prepared.map((p) => Number(p.x.toFixed(2)));
    const ys = prepared.map((p) => Number(p.y.toFixed(2)));
    const ps = extractPressureArray(prepared);
    const stroke = {
      id: `swatch_${Date.now()}_${seed}`,
      toolId: state.selectedTool?.id || "graphite_pencil",
      colorArgb: state.selectedColor,
      strokeWidth: state.strokeWidth,
      opacity: state.strokeOpacity,
      blendMode: state.selectedBlendMode || "normal",
      seed,
      pointsX: xs,
      pointsY: ys,
      ...(ps ? { pointsP: ps } : {}),
      minX: Math.min(...xs),
      maxX: Math.max(...xs),
      minY: Math.min(...ys),
      maxY: Math.max(...ys)
    };
    swatchPadStrokes.push(stroke);
    if (swatchPadStrokes.length > MAX_SWATCH_PAD_STROKES) {
      swatchPadStrokes.splice(0, swatchPadStrokes.length - MAX_SWATCH_PAD_STROKES);
    }
  }
  scheduleSwatchPadRender();
}

function cancelSwatchPadActiveStroke() {
  if (swatchPadPointerId !== null) {
    releaseSwatchPadPointerCaptureSafe(swatchPadPointerId);
  }
  swatchPadPointerId = null;
  swatchPadPointerType = "";
  if (swatchPadDraftPoints.length > 0) {
    swatchPadDraftPoints = [];
    scheduleSwatchPadRender();
  }
}

function clearSwatchPad({ releaseBacking = false } = {}) {
  if (swatchPadRenderRafId !== null) {
    cancelAnimationFrame(swatchPadRenderRafId);
    swatchPadRenderRafId = null;
  }
  if (swatchPadPointerId !== null) {
    releaseSwatchPadPointerCaptureSafe(swatchPadPointerId);
  }
  swatchPadPointerId = null;
  swatchPadPointerType = "";
  swatchPadStrokes = [];
  swatchPadDraftPoints = [];
  if (releaseBacking && elSwatchPadCanvas) {
    elSwatchPadCanvas.width = 0;
    elSwatchPadCanvas.height = 0;
    syncSwatchPadControls(activeSurfaceTone());
  } else {
    renderSwatchPad();
  }
}

if (elSwatchPadCanvas) {
  const localPointFromEvent = (evt) => {
    const rect = elSwatchPadCanvas.getBoundingClientRect();
    if (!rect || rect.width <= 0 || rect.height <= 0) return null;
    const x = Math.max(-4, Math.min(rect.width + 4, evt.clientX - rect.left));
    const y = Math.max(-4, Math.min(rect.height + 4, evt.clientY - rect.top));
    const p = readEventPressure(evt);
    return { x, y, p };
  };

  const appendSwatchPoint = (evt) => {
    const pt = localPointFromEvent(evt);
    if (!pt) return;
    const prev = swatchPadDraftPoints[swatchPadDraftPoints.length - 1];
    if (!prev || Math.hypot(pt.x - prev.x, pt.y - prev.y) >= 1.1) {
      swatchPadDraftPoints.push(pt);
    }
  };

  const stopBubble = (evt) => {
    evt.stopPropagation();
  };

  // Prevent touch/wheel gestures inside the swatch pad from scrolling or dismissing the drawer
  elSwatchPadCanvas.addEventListener("touchstart", (e) => {
    e.stopPropagation();
  }, { passive: true });
  elSwatchPadCanvas.addEventListener("touchmove", (e) => {
    e.stopPropagation();
    if (e.cancelable) e.preventDefault();
  }, { passive: false });
  elSwatchPadCanvas.addEventListener("touchend", stopBubble, { passive: true });
  elSwatchPadCanvas.addEventListener("touchcancel", stopBubble, { passive: true });
  elSwatchPadCanvas.addEventListener("wheel", (e) => {
    e.stopPropagation();
  }, { passive: true });

  elSwatchPadCanvas.addEventListener("pointerdown", (e) => {
    e.stopPropagation();
    if (e.pointerType === "mouse" && e.button !== 0) return;
    if (e.cancelable) e.preventDefault();

    if (swatchPadPointerId !== null && swatchPadPointerId !== e.pointerId) {
      if (e.pointerType === "pen" && swatchPadPointerType === "touch") {
        cancelSwatchPadActiveStroke();
      } else {
        return;
      }
    }

    swatchPadPointerId = e.pointerId;
    swatchPadPointerType = e.pointerType || "";
    swatchPadDraftSeed = Math.floor(Math.random() * 1_000_000) + 1;
    swatchPadDraftPoints = [];
    try { elSwatchPadCanvas.setPointerCapture(e.pointerId); } catch {}
    appendSwatchPoint(e);
    syncSwatchPadControls();
    scheduleSwatchPadRender();
  });

  elSwatchPadCanvas.addEventListener("pointermove", (e) => {
    e.stopPropagation();
    if (swatchPadPointerId !== e.pointerId) return;
    if (e.cancelable) e.preventDefault();
    const events = typeof e.getCoalescedEvents === "function" ? e.getCoalescedEvents() : null;
    if (events && events.length > 0) {
      for (const ce of events) {
        if (Number.isFinite(ce.clientX) && Number.isFinite(ce.clientY)) {
          appendSwatchPoint(ce);
        }
      }
    }
    appendSwatchPoint(e);
    scheduleSwatchPadRender();
  });

  const endSwatchPointer = (e) => {
    e.stopPropagation();
    if (swatchPadPointerId !== e.pointerId) return;
    releaseSwatchPadPointerCaptureSafe(e.pointerId);
    swatchPadPointerId = null;
    swatchPadPointerType = "";
    if (e.type === "pointercancel") {
      swatchPadDraftPoints = [];
      scheduleSwatchPadRender();
    } else {
      commitSwatchPadDraft();
    }
  };

  elSwatchPadCanvas.addEventListener("pointerup", endSwatchPointer);
  elSwatchPadCanvas.addEventListener("pointercancel", endSwatchPointer);
  elSwatchPadCanvas.addEventListener("lostpointercapture", endSwatchPointer);
}

if (elSwatchPadClearBtn) {
  elSwatchPadClearBtn.addEventListener("pointerdown", (e) => e.stopPropagation());
  elSwatchPadClearBtn.addEventListener("touchstart", (e) => e.stopPropagation(), { passive: true });
  elSwatchPadClearBtn.onclick = (e) => {
    e.stopPropagation();
    clearSwatchPad({ releaseBacking: false });
  };
}

window.addEventListener("blur", cancelSwatchPadActiveStroke);
document.addEventListener("visibilitychange", () => {
  if (document.hidden) cancelSwatchPadActiveStroke();
});

let lastNibPreviewKey = "";
function updateNibPreview() {
  if (!elNibPreviewCanvas || state.wallGazer || !state.showPigments) return;
  const toolId = state.selectedTool?.id || "graphite_pencil";
  const surfaceTone = activeSurfaceTone();
  const rectW = Math.round(elNibPreviewCanvas.clientWidth || 0);
  const rectH = Math.round(elNibPreviewCanvas.clientHeight || 0);
  const key = [
    toolId,
    state.selectedColor,
    state.strokeWidth,
    state.strokeOpacity,
    state.selectedBlendMode || "normal",
    surfaceTone,
    state.stylusDetected ? 1 : 0,
    rectW,
    rectH
  ].join("|");
  if (key === lastNibPreviewKey) return;
  lastNibPreviewKey = key;

  renderNibPreview(elNibPreviewCanvas, {
    toolId,
    colorArgb: state.selectedColor,
    strokeWidth: state.strokeWidth,
    opacity: state.strokeOpacity,
    blendMode: state.selectedBlendMode || "normal",
    surfaceTone,
    simulatePressure: true
  });
  const toolName = state.selectedTool?.displayName || "Pencil";
  if (elNibPreviewTool) {
    elNibPreviewTool.textContent = toolName;
  }
  if (elNibPressurePill) {
    elNibPressurePill.classList.toggle("active", Boolean(state.stylusDetected));
    elNibPressurePill.textContent = state.stylusDetected ? "Stylus pressure active" : "Stylus ready";
  }
  elNibPreviewCanvas.setAttribute(
    "aria-label",
    `Live brush preview: ${toolName}, ${Math.round(state.strokeWidth)} point, ${Math.round(state.strokeOpacity * 100)} percent opacity, ${state.stylusDetected ? "stylus pressure active" : "stylus ready"}`
  );
}

function lockIconSvg(size = 14) {
  return `<svg class="tool-chip-icon" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/></svg>`;
}

function isLightPigmentArgb(argb) {
  const n = Number(argb) >>> 0;
  const r = (n >>> 16) & 255;
  const g = (n >>> 8) & 255;
  const b = n & 255;
  const lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255;
  return lum > 0.72;
}

function swatchCheckSvg(argb) {
  const n = Number(argb) >>> 0;
  const r = (n >>> 16) & 255;
  const g = (n >>> 8) & 255;
  const b = n & 255;
  const lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255;
  const stroke = lum > 0.54 ? "#1D1917" : "#FAF6F0";
  return `<svg class="swatch-check-svg" viewBox="0 0 24 24" fill="none" stroke="${stroke}" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="20 6 9 17 4 12"/></svg>`;
}

function stencilShapeIconSvg(shapeId, size = 18) {
  const attrs = `width="${size}" height="${size}" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"`;
  switch (shapeId) {
    case "circle":
      return `<svg ${attrs}><path d="M12,4.5A7.5,7.5 0,1 1,12 19.5A7.5,7.5 0,1 1,12 4.5Z"/></svg>`;
    case "square":
      return `<svg ${attrs}><path d="M6,4.5h12c0.83,0 1.5,0.67 1.5,1.5v12c0,0.83 -0.67,1.5 -1.5,1.5H6c-0.83,0 -1.5,-0.67 -1.5,-1.5V6c0,-0.83 0.67,-1.5 1.5,-1.5z"/></svg>`;
    case "triangle":
      return `<svg ${attrs}><path d="M12,4.2L20.3,18.8H3.7Z"/></svg>`;
    case "diamond":
      return `<svg ${attrs}><path d="M12,3.2L18.6,12L12,20.8L5.4,12Z"/></svg>`;
    case "arch":
      return `<svg ${attrs}><path d="M5.5,20V11A6.5,6.5 0,0 1,18.5 11V20Z"/></svg>`;
    case "star":
      return `<svg ${attrs}><path d="M12,3.2L14.47,8.8L20.56,9.42L15.99,13.5L17.29,19.48L12,16.4L6.71,19.48L8.01,13.5L3.44,9.42L9.53,8.8Z"/></svg>`;
    default:
      return `<svg ${attrs}><path d="M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69L5.69,16.9C4.63,15.55 4,13.85 4,12zM12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z"/></svg>`;
  }
}

function draftingGuideIconSvg(typeId, size = 18) {
  const attrs = `width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.95" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"`;
  switch (typeId) {
    case "ruler":
      return `<svg ${attrs}><path d="M3.8 15.8 15.8 3.8l4.4 4.4-12 12-4.4-4.4Z"/><path d="M13.2 6.4l1.7 1.7"/><path d="M10.4 9.2l2.1 2.1"/><path d="M7.6 12l1.7 1.7"/></svg>`;
    case "protractor":
      return `<svg ${attrs}><path d="M3 17a9 9 0 0 1 18 0Z"/><path d="M7.8 17a4.2 4.2 0 0 1 8.4 0"/><path d="M12 8v2.6"/><path d="M5.7 10.7l1.8 1.8"/><path d="M18.3 10.7l-1.8 1.8"/></svg>`;
    case "compass":
      return `<svg ${attrs}><circle cx="12" cy="5.5" r="2"/><path d="M12 2.5v1"/><path d="M11 7.3L5.5 21"/><path d="M13 7.3L18.5 21"/><path d="M7.8 14.5a6.5 6.5 0 0 0 8.4 0"/></svg>`;
    default:
      return stencilShapeIconSvg(null, size);
  }
}

function toolSwatchSvg(toolId, colorArgb, opacity = 1) {
  const op = Math.max(0.42, Math.min(1, Number(opacity) || 1));
  const c = (alpha = 1) => argbToRgba(colorArgb, op * alpha);
  const lightPigment = isLightPigmentArgb(colorArgb);
  const grooveLight = lightPigment ? "rgba(255, 255, 255, 0.34)" : "rgba(255, 253, 248, 0.9)";
  const attrs = `viewBox="0 0 64 26" preserveAspectRatio="xMidYMid meet" fill="none" aria-hidden="true"`;

  switch (toolId) {
    case "stone_scratch":
      // Crisp incised chisel scratch with sunlit limestone groove ridge + tiny stone chips
      return `<svg ${attrs}>
        <path d="M8 19 L21 12 L29 16 L43 8 L56 12" stroke="${grooveLight}" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round" transform="translate(0.9, 1.1)"/>
        <path d="M8 19 L21 12 L29 16 L43 8 L56 12" stroke="${c(0.95)}" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round"/>
        <path d="M16 20 L25 15.5 M35 15 L47 10.5" stroke="${c(0.55)}" stroke-width="0.9" stroke-linecap="round"/>
        <circle cx="24" cy="9" r="0.85" fill="${c(0.6)}"/>
        <circle cx="48" cy="15.5" r="0.8" fill="${c(0.55)}"/>
      </svg>`;
    case "graphite_pencil":
      // Fine architectural pencil curve with layered tooth + delicate cross-hatch strokes
      return `<svg ${attrs}>
        <path d="M8 17.5 C19 9.5, 31 19, 44 11 C49 8.5, 53 9, 57 10.5" stroke="${c(0.82)}" stroke-width="1.5" stroke-linecap="round"/>
        <path d="M8.6 18.2 C19.5 10.4, 31.5 19.7, 44.5 11.7 C49.4 9.2, 53.3 9.6, 57 11.1" stroke="${c(0.36)}" stroke-width="1.05" stroke-linecap="round" stroke-dasharray="3.5 2"/>
        <path d="M17 16 L20.5 11.5 M21.5 16.5 L25 12 M37 16 L40.5 11.5 M41.5 15 L44.5 10.5" stroke="${c(0.34)}" stroke-width="0.9" stroke-linecap="round"/>
      </svg>`;
    case "vine_charcoal":
      // Soft powdery charcoal smudge wave with layered dry grain & dust speckles
      return `<svg ${attrs}>
        <path d="M9 17 C20 9, 34 20, 55 10" stroke="${c(0.34)}" stroke-width="8.5" stroke-linecap="round"/>
        <path d="M10 16.5 C21 9.5, 34 19, 54 10.5" stroke="${c(0.58)}" stroke-width="4.8" stroke-linecap="round"/>
        <path d="M11 16 C22 10.2, 34 18.5, 53 11" stroke="${c(0.45)}" stroke-width="2.4" stroke-linecap="round" stroke-dasharray="2.2 2.4"/>
        <circle cx="15" cy="9.5" r="1.2" fill="${c(0.48)}"/>
        <circle cx="24" cy="19.5" r="1.35" fill="${c(0.42)}"/>
        <circle cx="33" cy="9" r="1.05" fill="${c(0.44)}"/>
        <circle cx="42" cy="19.5" r="1.2" fill="${c(0.46)}"/>
        <circle cx="49" cy="7.5" r="1.1" fill="${c(0.38)}"/>
        <circle cx="56" cy="15.5" r="1.0" fill="${c(0.4)}"/>
      </svg>`;
    case "felt_marker":
      // Bold flat chisel-nib felt marker stroke with crisp square caps
      return `<svg ${attrs}>
        <path d="M10 17 L24 10 L39 16 L54 9.5" stroke="${c(0.92)}" stroke-width="6.4" stroke-linecap="square" stroke-linejoin="miter"/>
      </svg>`;
    case "sumi_brush":
      // Expressive velocity-tapered calligraphy S-flourish with fine ink ends
      return `<svg ${attrs}>
        <path d="M7 18.5 C14 14.5, 22 6.5, 32 10.5 C40 13.8, 47 16, 57 9 C48 19, 38 19.5, 29 14.5 C21 10.5, 14 17.5, 7 18.5 Z" fill="${c(0.95)}"/>
        <circle cx="55.5" cy="16.5" r="1.3" fill="${c(0.75)}"/>
      </svg>`;
    case "gouache_paint":
      // Thick creamy impasto gouache sweep with soft sunlit highlight ridge
      return `<svg ${attrs}>
        <path d="M10 16.5 C21 8.5, 37 19.5, 54 11" stroke="${c(0.98)}" stroke-width="9.2" stroke-linecap="round"/>
        <path d="M12.5 14.2 C22.5 7.4, 37.5 16.8, 52 9.4" stroke="rgba(255, 252, 245, 0.42)" stroke-width="2.4" stroke-linecap="round"/>
      </svg>`;
    case "spray_fine":
      // Tight focused fine-cap aerosol line with fine mist edge dots
      return `<svg ${attrs}>
        <path d="M10 15.5 C24 10.5, 40 16.5, 54 11.5" stroke="${c(0.32)}" stroke-width="5.2" stroke-linecap="round"/>
        <path d="M10 15.5 C24 10.5, 40 16.5, 54 11.5" stroke="${c(0.88)}" stroke-width="1.9" stroke-linecap="round"/>
        <circle cx="17" cy="10.5" r="0.85" fill="${c(0.65)}"/>
        <circle cx="29" cy="16.8" r="0.85" fill="${c(0.65)}"/>
        <circle cx="41" cy="10.2" r="0.9" fill="${c(0.65)}"/>
        <circle cx="49" cy="16.4" r="0.85" fill="${c(0.6)}"/>
      </svg>`;
    case "spray_mist":
      // Wide airy translucent aerosol mist cloud
      return `<svg ${attrs}>
        <ellipse cx="32" cy="13" rx="22" ry="8.5" fill="${c(0.18)}"/>
        <ellipse cx="32" cy="13" rx="14" ry="5.5" fill="${c(0.28)}"/>
        <circle cx="14" cy="10" r="1.05" fill="${c(0.45)}"/>
        <circle cx="19" cy="16.5" r="1.15" fill="${c(0.55)}"/>
        <circle cx="24" cy="8.5" r="1.2" fill="${c(0.55)}"/>
        <circle cx="30" cy="13.5" r="1.35" fill="${c(0.68)}"/>
        <circle cx="36" cy="11" r="1.25" fill="${c(0.65)}"/>
        <circle cx="42" cy="16.5" r="1.15" fill="${c(0.52)}"/>
        <circle cx="47" cy="9.5" r="1.1" fill="${c(0.48)}"/>
        <circle cx="52" cy="14.5" r="1.0" fill="${c(0.42)}"/>
      </svg>`;
    case "technical_pen":
      // Razor-crisp architectural fineliner line with precision dimension ticks
      return `<svg ${attrs}>
        <path d="M8 15 L56 11" stroke="${c(0.96)}" stroke-width="1.55" stroke-linecap="round"/>
        <path d="M11 11.5 L11 18.5 M53 7.5 L53 14.5" stroke="${c(0.55)}" stroke-width="1.1" stroke-linecap="round"/>
        <path d="M24 12.2 L24 15.2 M38 11.1 L38 14.1" stroke="${c(0.45)}" stroke-width="1.0" stroke-linecap="round"/>
      </svg>`;
    case "blueprint_chalk":
      // Crisp fine architectural drafting chalk with light dusty grain
      return `<svg ${attrs}>
        <path d="M9 16 L55 10" stroke="${c(0.46)}" stroke-width="4.4" stroke-linecap="round"/>
        <path d="M9 16 L55 10" stroke="${c(0.86)}" stroke-width="2.1" stroke-linecap="round"/>
        <circle cx="17" cy="11.5" r="0.85" fill="${c(0.52)}"/>
        <circle cx="29" cy="16.2" r="0.85" fill="${c(0.48)}"/>
        <circle cx="41" cy="9.2" r="0.9" fill="${c(0.5)}"/>
        <circle cx="49" cy="14.2" r="0.8" fill="${c(0.46)}"/>
      </svg>`;
    case "spray_fat":
      // Heavy bold fat-cap graffiti flare with dense splatter halo & paint drip
      return `<svg ${attrs}>
        <path d="M13 13.5 C25 9.5, 39 16, 51 11.5" stroke="${c(0.26)}" stroke-width="14" stroke-linecap="round"/>
        <path d="M14 13.5 C25 10, 39 15.5, 50 11.8" stroke="${c(0.74)}" stroke-width="7.5" stroke-linecap="round"/>
        <path d="M36 16.5 L36 22.2" stroke="${c(0.84)}" stroke-width="2.1" stroke-linecap="round"/>
        <circle cx="10.5" cy="9" r="1.25" fill="${c(0.65)}"/>
        <circle cx="21" cy="20" r="1.35" fill="${c(0.62)}"/>
        <circle cx="44" cy="6.5" r="1.3" fill="${c(0.62)}"/>
        <circle cx="54.5" cy="16.5" r="1.3" fill="${c(0.65)}"/>
      </svg>`;
    default:
      return `<svg ${attrs}><path d="M10 16 C22 9, 42 17, 54 10" stroke="${c(0.9)}" stroke-width="2.5" stroke-linecap="round"/></svg>`;
  }
}

function toolIconSvg(toolId, size = 15) {
  const attrs = `class="tool-chip-icon" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"`;
  switch (toolId) {
    case "stone_scratch":
      return `<svg ${attrs}><path d="M19.8 4.2a2 2 0 0 0-2.8 0L11.8 9.4l2.8 2.8 5.2-5.2a2 2 0 0 0 0-2.8z"/><path d="M11.8 9.4L3 19.6c4.4.1 8.5-1.7 11.6-7.4"/></svg>`;
    case "graphite_pencil":
      return `<svg ${attrs}><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/><path d="M14 6l4 4"/></svg>`;
    case "vine_charcoal":
      return `<svg ${attrs}><path d="M15.8 3.2l5 5-9.6 9.6-5-5 9.6-9.6z"/><path d="M6.2 12.8l-2 5.4 5.4-2"/><circle cx="17.5" cy="18.5" r="1" fill="currentColor" stroke="none"/><circle cx="20" cy="16" r="0.85" fill="currentColor" stroke="none"/></svg>`;
    case "felt_marker":
      return `<svg ${attrs}><path d="M14.5 3.5l6 6-8.5 8.5-5.5.5.5-5.5 7.5-9.5z"/><path d="M12 6.5l5.5 5.5"/><path d="M5 19.5l3-3"/></svg>`;
    case "sumi_brush":
      return `<svg ${attrs}><path d="M19.5 3.5c.8.8.8 2 0 2.8l-6.8 6.8-2.8-2.8 6.8-6.8c.8-.8 2-.8 2.8 0z"/><path d="M9.9 10.3c-2.2.4-3.7 1.9-4.1 4.1-.3 1.7-1.2 2.8-2.3 3.4 2.3.9 5.5.7 7.3-1.1 1.4-1.4 1.6-3.3 1.1-4.8z"/></svg>`;
    case "gouache_paint":
      return `<svg ${attrs}><path d="M16 3l5 5-5.5 5.5-5-5L16 3z"/><path d="M10.5 8.5l5 5"/><path d="M10.5 8.5L5.2 13.8a3.2 3.2 0 0 0 0 4.5l.5.5a3.2 3.2 0 0 0 4.5 0l5.3-5.3"/><path d="M7.5 16.5l2-2"/></svg>`;
    case "technical_pen":
      return `<svg ${attrs}><path d="M17.5 3.5l3 3-9.5 9.5-3-3 9.5-9.5z"/><path d="M8 13l-2.5 5.5 5.5-2.5"/><path d="M5.5 18.5L3.5 20.5"/><path d="M14.5 6.5l3 3"/></svg>`;
    case "blueprint_chalk":
      return `<svg ${attrs}><path d="M15.5 3.5l5 5-10 10-5-5 10-10z"/><path d="M5.5 13.5L3.5 18l4.5-2"/><path d="M12.5 6.5l5 5"/><circle cx="19" cy="18.5" r="0.9" fill="currentColor" stroke="none"/></svg>`;
    case "spray_fine":
      return `<svg ${attrs}><rect x="5" y="10" width="9" height="11" rx="1.8"/><path d="M7.5 10V7.5h4V10"/><path d="M9.5 7.5V5.5"/><path d="M14.5 6.5h4.5"/><circle cx="20.5" cy="6.5" r="0.9" fill="currentColor" stroke="none"/></svg>`;
    case "spray_mist":
      return `<svg ${attrs}><rect x="4.5" y="10" width="9" height="11" rx="1.8"/><path d="M7 10V7.5h4V10"/><path d="M9 7.5V5.5"/><circle cx="15.5" cy="6.5" r="0.9" fill="currentColor" stroke="none"/><circle cx="18.2" cy="4.8" r="0.95" fill="currentColor" stroke="none"/><circle cx="18.5" cy="8.2" r="0.95" fill="currentColor" stroke="none"/><circle cx="21" cy="6.5" r="0.85" fill="currentColor" stroke="none"/></svg>`;
    case "spray_fat":
      return `<svg ${attrs}><rect x="4" y="10" width="9.5" height="11" rx="1.8"/><path d="M6.5 10V7.5h4.5V10"/><path d="M8.75 7.5V5.5"/><path d="M14.5 6.5l5.5-2.5"/><path d="M14.5 6.5h6"/><path d="M14.5 6.5l5.5 2.5"/></svg>`;
    default:
      return `<svg ${attrs}><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/></svg>`;
  }
}

let viewW = window.innerWidth;
let viewH = window.innerHeight;
let viewDpr = window.devicePixelRatio || 1;

// Offscreen static wall cache: renders surface + grid + committed strokes + halos once,
// so sketching a live draft stroke or moving a stencil/marquee only blits 1 bitmap per frame.
const staticWallCanvas = document.createElement("canvas");
const staticWallCtx = staticWallCanvas.getContext("2d", { alpha: false }) || staticWallCanvas.getContext("2d");
let staticWallCache = {
  valid: false,
  dpr: 0,
  w: 0,
  h: 0,
  cx: NaN,
  cy: NaN,
  zoom: NaN,
  richGrain: false,
  gridStyle: "",
  surfaceTone: "",
  strokesRef: null,
  strokesLen: -1,
  lastStrokeId: "",
  highlightSig: ""
};

// Incremental offscreen draft buffer: stamps only newly added spray or opaque stroke segments
// so long uninterrupted strokes and hold-and-spray dwell stay O(1) per pointer sample.
const draftBufferCanvas = document.createElement("canvas");
const draftBufferCtx = draftBufferCanvas.getContext("2d");
let draftBufferState = {
  dpr: 0,
  w: 0,
  h: 0,
  seed: -1,
  toolId: "",
  colorArgb: 0,
  strokeWidth: -1,
  opacity: -1,
  blendMode: "normal",
  cx: NaN,
  cy: NaN,
  zoom: NaN,
  richGrain: true,
  stencilSig: "",
  bakedCount: 0
};

function resetDraftBuffer() {
  draftBufferState.bakedCount = 0;
  draftBufferState.seed = -1;
}

let renderRafId = null;
let pendingRenderHud = false;
let pendingRenderMinimap = false;
let lastMinimapRenderSig = "";
let idlePrewarmHandle = null;
let idlePrewarmUsingRic = false;

function cancelIdleTilePrewarm() {
  if (idlePrewarmHandle === null) return;
  if (idlePrewarmUsingRic && typeof cancelIdleCallback === "function") {
    cancelIdleCallback(idlePrewarmHandle);
  } else {
    clearTimeout(idlePrewarmHandle);
  }
  idlePrewarmHandle = null;
  idlePrewarmUsingRic = false;
}

function scheduleIdleTilePrewarm() {
  cancelIdleTilePrewarm();
  if (document.hidden || state.draftPoints.length > 0 || state.selectionBox || state.zoomBox) return;
  const run = () => {
    idlePrewarmHandle = null;
    idlePrewarmUsingRic = false;
    if (document.hidden || state.draftPoints.length > 0 || state.selectionBox || state.zoomBox) return;
    const profile = adaptiveFidelity.getRenderProfile(perfSettings().richSurfaceGrain, perfSettings().frostedOverlays !== false);
    if (profile.prewarmBudget <= 0) return;
    const strokes = activeStrokes();
    if (strokes.length < 48) return;
    adaptiveFidelity.decayVelocity(performance.now());
    const spatialIndex = getSpatialIndex(strokes);
    const baked = wallTileCache.prewarmNeighborSectors(
      spatialIndex,
      viewW,
      viewH,
      state.camera,
      viewDpr,
      profile.richGrain,
      profile.prewarmBudget,
      adaptiveFidelity.velX,
      adaptiveFidelity.velY,
      profile.maxTilePx
    );
    if (baked > 0) {
      scheduleIdleTilePrewarm();
    }
  };
  if (typeof requestIdleCallback === "function") {
    idlePrewarmUsingRic = true;
    idlePrewarmHandle = requestIdleCallback(run, { timeout: 220 });
  } else {
    idlePrewarmUsingRic = false;
    idlePrewarmHandle = setTimeout(run, 110);
  }
}

function invalidateStaticWallCache() {
  staticWallCache.valid = false;
}

function scheduleRender({ hud = false, minimap = false } = {}) {
  if (hud) pendingRenderHud = true;
  if (minimap) pendingRenderMinimap = true;
  if (renderRafId !== null) return;
  renderRafId = requestAnimationFrame(() => {
    renderRafId = null;
    const doHud = pendingRenderHud;
    const doMinimap = pendingRenderMinimap;
    pendingRenderHud = false;
    pendingRenderMinimap = false;
    renderCanvas({ skipMinimap: !doMinimap });
    if (doHud) renderHUD();
  });
}

function resizeCanvas() {
  const dpr = window.devicePixelRatio || 1;
  viewDpr = dpr;
  viewW = window.innerWidth;
  viewH = window.innerHeight;
  const pxW = Math.max(1, Math.round(viewW * dpr));
  const pxH = Math.max(1, Math.round(viewH * dpr));
  canvas.width = pxW;
  canvas.height = pxH;
  if (presenceCanvas) {
    presenceCanvas.width = pxW;
    presenceCanvas.height = pxH;
  }
  staticWallCanvas.width = pxW;
  staticWallCanvas.height = pxH;
  draftBufferCanvas.width = pxW;
  draftBufferCanvas.height = pxH;
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  if (presenceCtx) presenceCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  if (staticWallCtx) staticWallCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  if (draftBufferCtx) draftBufferCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  invalidateStaticWallCache();
  resetDraftBuffer();
  lastMinimapRenderSig = "";
  renderCanvas();
  if (state.showPigments && !state.wallGazer) {
    renderSwatchPad();
  }
}

function screenToWorld(sx, sy) {
  return {
    x: state.camera.centerX + (sx - viewW * 0.5) / state.camera.zoom,
    y: state.camera.centerY + (sy - viewH * 0.5) / state.camera.zoom
  };
}

let highlightClusterCache = { strokeId: "", count: -1, ids: new Set() };
function getHighlightedStrokeIds(strokes, spatialIndex = null) {
  if (state.selectionBox) {
    const w = Math.abs(state.selectionBox.x1 - state.selectionBox.x0);
    const h = Math.abs(state.selectionBox.y1 - state.selectionBox.y0);
    if (w > 6 || h > 6) {
      const a = screenToWorld(Math.min(state.selectionBox.x0, state.selectionBox.x1), Math.min(state.selectionBox.y0, state.selectionBox.y1));
      const b = screenToWorld(Math.max(state.selectionBox.x0, state.selectionBox.x1), Math.max(state.selectionBox.y0, state.selectionBox.y1));
      const hits = findStrokesInRect(strokes, a.x, a.y, b.x, b.y, spatialIndex);
      return hits.length > 0 ? new Set(hits.map((s) => s.id)) : null;
    }
  }
  if (state.selectedArea && state.selectedArea.strokeIds && state.selectedArea.strokeIds.size > 0) {
    return state.selectedArea.strokeIds;
  }
  const seed = state.inspectedStroke;
  if (!seed || !seed.id) return null;
  if (highlightClusterCache.strokeId === seed.id && highlightClusterCache.count === strokes.length) {
    return highlightClusterCache.ids;
  }
  const ids = findContiguousStrokeIds(seed, strokes);
  highlightClusterCache = { strokeId: seed.id, count: strokes.length, ids };
  return ids;
}

let pendingInputLatencyStartMs = 0;

function renderCanvas(options = null) {
  const frameStartMs = performance.now();
  const isNavigating = Boolean(
    panInertiaRaf !== null ||
    wheelZoomRaf !== null ||
    state.cameraGlideRaf !== null ||
    activeStencilHandle ||
    activeGuideHandle ||
    (activePointers.size > 0 && !drawingActive)
  );
  adaptiveFidelity.setPhase(
    document.hidden
      ? "hidden"
      : drawingActive || state.draftPoints.length > 0
        ? "drawing"
        : isNavigating
          ? "navigating"
          : state.wallGazer
            ? "gazing"
            : "idle"
  );
  adaptiveFidelity.recordCameraSample(state.camera.centerX, state.camera.centerY, frameStartMs);
  const fidelity = adaptiveFidelity.getRenderProfile(perfSettings().richSurfaceGrain, perfSettings().frostedOverlays !== false);

  const skipMinimap = Boolean(options?.skipMinimap);
  if (renderRafId !== null) {
    cancelAnimationFrame(renderRafId);
    renderRafId = null;
    pendingRenderHud = false;
    pendingRenderMinimap = false;
  }

  const richGrain = fidelity.richGrain;
  const surfaceTone = activeSurfaceTone();
  const strokes = activeStrokes();
  const lastStrokeId = strokes.length > 0 ? (strokes[strokes.length - 1]?.id || "") : "";
  const isLiveMarquee = Boolean(
    state.selectionBox &&
      (Math.abs(state.selectionBox.x1 - state.selectionBox.x0) > 6 ||
        Math.abs(state.selectionBox.y1 - state.selectionBox.y0) > 6)
  );
  const highlightSig = isLiveMarquee
    ? "live-marquee"
    : state.selectedArea?.strokeIds?.size
      ? `area:${state.selectedArea.strokeIds.size}:${state.selectedArea.minX.toFixed(0)},${state.selectedArea.minY.toFixed(0)}`
      : state.inspectedStroke?.id
        ? `insp:${state.inspectedStroke.id}:${strokes.length}`
        : "";

  const canUseStaticCache =
    Boolean(staticWallCtx) &&
    !isLiveMarquee &&
    staticWallCanvas.width > 0 &&
    staticWallCanvas.height > 0;

  const cacheHit =
    canUseStaticCache &&
    staticWallCache.valid &&
    staticWallCache.dpr === viewDpr &&
    staticWallCache.w === viewW &&
    staticWallCache.h === viewH &&
    staticWallCache.cx === state.camera.centerX &&
    staticWallCache.cy === state.camera.centerY &&
    staticWallCache.zoom === state.camera.zoom &&
    staticWallCache.richGrain === richGrain &&
    staticWallCache.gridStyle === state.gridStyle &&
    staticWallCache.surfaceTone === surfaceTone &&
    staticWallCache.strokesRef === strokes &&
    staticWallCache.strokesLen === strokes.length &&
    staticWallCache.lastStrokeId === lastStrokeId &&
    staticWallCache.highlightSig === highlightSig;

  if (cacheHit) {
    ctx.drawImage(staticWallCanvas, 0, 0, viewW, viewH);
  } else {
    const targetCtx = canUseStaticCache ? staticWallCtx : ctx;
    if (canUseStaticCache) {
      staticWallCtx.setTransform(viewDpr, 0, 0, viewDpr, 0, 0);
    }
    drawInfiniteWallSurface(targetCtx, viewW, viewH, state.camera, richGrain, state.gridStyle, true, surfaceTone);
    const spatialIndex = getSpatialIndex(strokes);
    const highlightedIds = getHighlightedStrokeIds(strokes, spatialIndex);

    const renderedViaTiles = wallTileCache.renderVisibleSectors(
      targetCtx,
      spatialIndex,
      viewW,
      viewH,
      state.camera,
      viewDpr,
      richGrain,
      highlightedIds,
      { bakeBudgetMs: fidelity.tileBakeBudgetMs, maxTilePx: fidelity.maxTilePx }
    );

    if (!renderedViaTiles) {
      const halfWorldW = (viewW * 0.5) / state.camera.zoom;
      const halfWorldH = (viewH * 0.5) / state.camera.zoom;
      const worldPad = Math.max(48, 36 / state.camera.zoom);
      const visibleStrokes = spatialIndex.queryVisible(
        state.camera.centerX - halfWorldW - worldPad,
        state.camera.centerY - halfWorldH - worldPad,
        state.camera.centerX + halfWorldW + worldPad,
        state.camera.centerY + halfWorldH + worldPad
      );
      lastSpatialVisibleCount = visibleStrokes.length;

      if (highlightedIds && highlightedIds.size > 0) {
        drawHighlightHalo(targetCtx, visibleStrokes, highlightedIds, viewW, viewH, state.camera);
      }

      for (const s of visibleStrokes) {
        drawStrokeTactile(targetCtx, s, viewW, viewH, state.camera, 1.2, richGrain);
      }
    } else {
      lastSpatialVisibleCount = wallTileCache.lastVisibleStrokes;
    }

    if (canUseStaticCache) {
      staticWallCache = {
        valid: true,
        dpr: viewDpr,
        w: viewW,
        h: viewH,
        cx: state.camera.centerX,
        cy: state.camera.centerY,
        zoom: state.camera.zoom,
        richGrain,
        gridStyle: state.gridStyle,
        surfaceTone,
        strokesRef: strokes,
        strokesLen: strokes.length,
        lastStrokeId,
        highlightSig
      };
      ctx.drawImage(staticWallCanvas, 0, 0, viewW, viewH);
    }
  }

  const draftCount = state.draftPoints.length;
  if (draftCount > 0) {
    const toolId = state.selectedTool.id;
    const isSprayDraft = toolId === "spray_fine" || toolId === "spray_mist" || toolId === "spray_fat";
    const draftHasPressure = state.draftPoints.some((pt) => typeof pt.p === "number" && pt.p >= 0);
    const isOpaqueIncremental =
      !isSprayDraft &&
      !draftHasPressure &&
      (toolId === "gouache_paint" || toolId === "stone_scratch") &&
      state.strokeOpacity >= 0.88 &&
      state.selectedBlendMode === "normal" &&
      draftCount >= 3;
    const activeSt = state.wallGazer ? null : state.activeStencil;
    const stencilSig = activeSt
      ? `${activeSt.shape}:${activeSt.cx.toFixed(1)},${activeSt.cy.toFixed(1)},${activeSt.size.toFixed(1)},${activeSt.rotation.toFixed(1)},${activeSt.invert ? 1 : 0}`
      : "";
    const canUseDraftBuffer = Boolean(draftBufferCtx) && draftBufferCanvas.width > 0 && draftBufferCanvas.height > 0;

    const draftCtxMatches =
      canUseDraftBuffer &&
      draftBufferState.dpr === viewDpr &&
      draftBufferState.w === viewW &&
      draftBufferState.h === viewH &&
      draftBufferState.seed === state.draftSeed &&
      draftBufferState.toolId === toolId &&
      draftBufferState.colorArgb === state.selectedColor &&
      draftBufferState.strokeWidth === state.strokeWidth &&
      draftBufferState.opacity === state.strokeOpacity &&
      draftBufferState.blendMode === state.selectedBlendMode &&
      draftBufferState.cx === state.camera.centerX &&
      draftBufferState.cy === state.camera.centerY &&
      draftBufferState.zoom === state.camera.zoom &&
      draftBufferState.richGrain === richGrain &&
      draftBufferState.stencilSig === stencilSig &&
      draftCount >= draftBufferState.bakedCount;

    const draftStyle = {
      toolId,
      colorArgb: state.selectedColor,
      strokeWidth: state.strokeWidth,
      opacity: state.strokeOpacity,
      blendMode: state.selectedBlendMode,
      stencil: activeSt,
      seed: state.draftSeed
    };

    if (canUseDraftBuffer && isSprayDraft) {
      const clearFirst = !draftCtxMatches || draftBufferState.bakedCount === 0;
      const startIdx = clearFirst ? 0 : Math.max(0, draftBufferState.bakedCount - 1);
      if (clearFirst || draftCount > draftBufferState.bakedCount) {
        draftBufferCtx.setTransform(viewDpr, 0, 0, viewDpr, 0, 0);
        if (clearFirst) {
          draftBufferCtx.clearRect(0, 0, viewW, viewH);
        }
        drawDraftSpraySlice(
          draftBufferCtx,
          state.draftPoints,
          startIdx,
          draftCount - 1,
          draftStyle,
          viewW,
          viewH,
          state.camera,
          richGrain
        );
        draftBufferState = {
          dpr: viewDpr,
          w: viewW,
          h: viewH,
          seed: state.draftSeed,
          toolId,
          colorArgb: state.selectedColor,
          strokeWidth: state.strokeWidth,
          opacity: state.strokeOpacity,
          blendMode: state.selectedBlendMode,
          cx: state.camera.centerX,
          cy: state.camera.centerY,
          zoom: state.camera.zoom,
          richGrain,
          stencilSig,
          bakedCount: draftCount
        };
      }
      ctx.save();
      if (state.selectedBlendMode && state.selectedBlendMode !== "normal") {
        ctx.globalCompositeOperation = state.selectedBlendMode;
      }
      ctx.drawImage(draftBufferCanvas, 0, 0, viewW, viewH);
      ctx.restore();
    } else if (canUseDraftBuffer && isOpaqueIncremental) {
      const clearFirst = !draftCtxMatches || draftBufferState.bakedCount === 0;
      const fromVertex = clearFirst ? 0 : draftBufferState.bakedCount;
      const toVertex = draftCount - 2;
      if (clearFirst || toVertex >= fromVertex) {
        draftBufferCtx.setTransform(viewDpr, 0, 0, viewDpr, 0, 0);
        if (clearFirst) {
          draftBufferCtx.clearRect(0, 0, viewW, viewH);
        }
        drawDraftOpaqueSegments(
          draftBufferCtx,
          state.draftPoints,
          fromVertex,
          toVertex,
          false,
          draftStyle,
          viewW,
          viewH,
          state.camera,
          richGrain
        );
        draftBufferState = {
          dpr: viewDpr,
          w: viewW,
          h: viewH,
          seed: state.draftSeed,
          toolId,
          colorArgb: state.selectedColor,
          strokeWidth: state.strokeWidth,
          opacity: state.strokeOpacity,
          blendMode: state.selectedBlendMode,
          cx: state.camera.centerX,
          cy: state.camera.centerY,
          zoom: state.camera.zoom,
          richGrain,
          stencilSig,
          bakedCount: Math.max(1, toVertex + 1)
        };
      }
      ctx.drawImage(draftBufferCanvas, 0, 0, viewW, viewH);
      drawDraftOpaqueSegments(
        ctx,
        state.draftPoints,
        draftCount,
        draftCount - 2,
        true,
        draftStyle,
        viewW,
        viewH,
        state.camera,
        richGrain
      );
    } else {
      resetDraftBuffer();
      const xs = state.draftPoints.map((p) => p.x);
      const ys = state.draftPoints.map((p) => p.y);
      const ps = draftHasPressure
        ? state.draftPoints.map((p) => (typeof p.p === "number" && p.p >= 0 ? p.p : 0.5))
        : undefined;
      drawStrokeTactile(
        ctx,
        {
          toolId,
          colorArgb: state.selectedColor,
          strokeWidth: state.strokeWidth,
          opacity: state.strokeOpacity,
          blendMode: state.selectedBlendMode,
          stencil: activeSt,
          seed: state.draftSeed,
          pointsX: xs,
          pointsY: ys,
          ...(ps ? { pointsP: ps } : {}),
          minX: Math.min(...xs),
          maxX: Math.max(...xs),
          minY: Math.min(...ys),
          maxY: Math.max(...ys)
        },
        viewW,
        viewH,
        state.camera,
        1.2,
        richGrain
      );
    }
  } else if (draftBufferState.bakedCount !== 0) {
    resetDraftBuffer();
  }

  const overlayBlurOpts = {
    frostedBlur: perfSettings().frostedOverlays !== false,
    fastBlur: Boolean(fidelity.fastBackdropBlur)
  };
  if (!state.wallGazer && state.activeStencil) {
    drawActiveStencilOverlay(ctx, state.activeStencil, viewW, viewH, state.camera, overlayBlurOpts);
  }
  if (!state.wallGazer && state.activeGuide) {
    drawActiveDraftingGuideOverlay(ctx, state.activeGuide, viewW, viewH, state.camera, activeGuideSnap, overlayBlurOpts);
  }

  if (state.selectedArea && !state.selectionBox) {
    const halfW = viewW * 0.5;
    const halfH = viewH * 0.5;
    const sx0 = halfW + (state.selectedArea.minX - state.camera.centerX) * state.camera.zoom;
    const sy0 = halfH + (state.selectedArea.minY - state.camera.centerY) * state.camera.zoom;
    const sx1 = halfW + (state.selectedArea.maxX - state.camera.centerX) * state.camera.zoom;
    const sy1 = halfH + (state.selectedArea.maxY - state.camera.centerY) * state.camera.zoom;
    const rw = sx1 - sx0;
    const rh = sy1 - sy0;
    if (rw > 2 && rh > 2) {
      ctx.save();
      ctx.fillStyle = "rgba(201, 142, 52, 0.08)";
      ctx.strokeStyle = "#C98E34";
      ctx.lineWidth = 1.8;
      ctx.setLineDash([8, 6]);
      ctx.fillRect(sx0, sy0, rw, rh);
      ctx.strokeRect(sx0, sy0, rw, rh);
      ctx.restore();
    }
  }

  if (state.selectionBox) {
    const x = Math.min(state.selectionBox.x0, state.selectionBox.x1);
    const y = Math.min(state.selectionBox.y0, state.selectionBox.y1);
    const w = Math.abs(state.selectionBox.x1 - state.selectionBox.x0);
    const h = Math.abs(state.selectionBox.y1 - state.selectionBox.y0);
    if (w > 4 || h > 4) {
      ctx.save();
      ctx.fillStyle = "rgba(201, 142, 52, 0.14)";
      ctx.strokeStyle = "#C98E34";
      ctx.lineWidth = 2;
      ctx.setLineDash([8, 6]);
      ctx.fillRect(x, y, w, h);
      ctx.strokeRect(x, y, w, h);
      ctx.setLineDash([]);
      ctx.fillStyle = "#C98E34";
      const tick = 5;
      ctx.fillRect(x - 1, y - 1, tick, tick);
      ctx.fillRect(x + w - tick + 1, y - 1, tick, tick);
      ctx.fillRect(x - 1, y + h - tick + 1, tick, tick);
      ctx.fillRect(x + w - tick + 1, y + h - tick + 1, tick, tick);
      ctx.restore();
    }
  }

  if (state.zoomBox) {
    const x = Math.min(state.zoomBox.x0, state.zoomBox.x1);
    const y = Math.min(state.zoomBox.y0, state.zoomBox.y1);
    const w = Math.abs(state.zoomBox.x1 - state.zoomBox.x0);
    const h = Math.abs(state.zoomBox.y1 - state.zoomBox.y0);
    if (w > 4 || h > 4) {
      ctx.save();
      ctx.fillStyle = "rgba(184, 74, 50, 0.14)";
      ctx.strokeStyle = "#B84A32";
      ctx.lineWidth = 2.2;
      ctx.setLineDash([10, 7]);
      ctx.fillRect(x, y, w, h);
      ctx.strokeRect(x, y, w, h);
      ctx.restore();
    }
  }

  const activeStudio = activePrivateStudio();
  if (emptyWhisper) {
    const isEmpty = strokes.length === 0 && state.draftPoints.length === 0;
    emptyWhisper.classList.toggle("hidden", !isEmpty);
    if (isEmpty) {
      const h2 = emptyWhisper.querySelector("h2");
      const p = emptyWhisper.querySelector("p");
      if (activeStudio) {
        if (h2) h2.textContent = activeStudio.name;
        if (p) {
          p.textContent = isCurrentSpaceReadOnly()
            ? "This private studio is currently read-only. You can still pan, zoom, and export PNG postcards."
            : "Your private studio is ready — all brushes, spray cans, stencils, and Master Pigments are unlocked with unlimited ink.";
        }
      } else {
        if (h2) h2.textContent = "Blank Limestone Wall";
        if (p) p.textContent = "Sketch with touch, mouse, or stylus. Pinch or switch to Pan to explore infinitely—your strokes save automatically in this browser.";
      }
    }
  }

  if (state.showMinimap && !skipMinimap) {
    const pulses = perfSettings().animationsEnabled && perfSettings().liveWallStream ? state.freshPulses : [];
    const bounds = getActiveMinimapBounds();
    const interaction = {
      hoveringViewport: minimapView.hoverViewport,
      draggingViewport: minimapDrag.active && (minimapDrag.mode === "drag-viewport" || minimapDrag.mode === "scrub-viewport"),
      panningMap: minimapDrag.active && (minimapDrag.mode === "pan-map" || minimapDrag.mode === "pinch")
    };
    const minimapSig = [
      state.camera.centerX.toFixed(1),
      state.camera.centerY.toFixed(1),
      state.camera.zoom.toFixed(3),
      strokes.length,
      lastStrokeId,
      minimapView.custom ? `c:${minimapView.zoom.toFixed(2)}` : "fit",
      minimapView.expanded ? 1 : 0,
      interaction.hoveringViewport ? 1 : 0,
      interaction.draggingViewport ? 1 : 0,
      interaction.panningMap ? 1 : 0,
      bounds ? `${bounds.minX.toFixed(0)},${bounds.minY.toFixed(0)},${bounds.maxX.toFixed(0)},${bounds.maxY.toFixed(0)}` : "auto",
      viewW,
      viewH
    ].join("|");
    if (minimapSig !== lastMinimapRenderSig || pulses.length > 0) {
      lastMinimapRenderSig = minimapSig;
      const miniSpatial = getSpatialIndex(strokes);
      state.minimapTransform = drawMinimap(minimapCanvas, strokes, state.camera, viewW, viewH, pulses, bounds, interaction, miniSpatial, MAX_FRONTIER_SECTORS);
      updateMinimapZoomBadge();
    }
  }

  if (
    presenceOverlay.hasActiveNibs() ||
    presenceOverlay.hasDrawnAnything ||
    courtyardDelights.hasActiveVisuals() ||
    courtyardDelights.hasDrawnAnything
  ) {
    renderPresenceOverlay();
  }

  if (draftCount === 0 && strokes.length >= 48) {
    scheduleIdleTilePrewarm();
  }

  const frameEndMs = performance.now();
  adaptiveFidelity.recordFrame(frameEndMs - frameStartMs, frameEndMs);
  if (pendingInputLatencyStartMs > 0) {
    adaptiveFidelity.recordInputLatency(frameEndMs - pendingInputLatencyStartMs);
    pendingInputLatencyStartMs = 0;
  }
}

const CLOUD_PREF_SYNC_DEBOUNCE_MS = 8000;
const BG_TAB_LISTENER_SLEEP_MS = 300000; // 5 minutes hidden before detaching live listeners

function flushPendingCloudPrefs() {
  if (state.cloudPrefSyncTimer) {
    clearTimeout(state.cloudPrefSyncTimer);
    state.cloudPrefSyncTimer = null;
  }
  const patch = state.pendingCloudPrefs;
  state.pendingCloudPrefs = null;
  if (!patch || !state.user || !state.cloudProfile || isInPrivateStudio()) return;

  const out = { ...patch };
  if ("lastViewportX" in out && "lastViewportY" in out && "lastViewportZoom" in out) {
    const prev = state.lastSyncedCloudViewport;
    const movedEnough =
      !prev ||
      Math.hypot(out.lastViewportX - prev.x, out.lastViewportY - prev.y) >= 24 ||
      Math.abs(out.lastViewportZoom - prev.zoom) >= 0.04;
    if (!movedEnough) {
      delete out.lastViewportX;
      delete out.lastViewportY;
      delete out.lastViewportZoom;
    } else {
      state.lastSyncedCloudViewport = {
        x: out.lastViewportX,
        y: out.lastViewportY,
        zoom: out.lastViewportZoom
      };
    }
  }
  if (Object.keys(out).length === 0) return;
  cloud.syncPreferences(state.user.uid, out).catch(() => {});
}

function scheduleCloudPreferencePatch(patch) {
  if (!state.user || !state.cloudProfile || isInPrivateStudio()) return;
  state.pendingCloudPrefs = { ...(state.pendingCloudPrefs || {}), ...patch };
  if (state.cloudPrefSyncTimer) clearTimeout(state.cloudPrefSyncTimer);
  state.cloudPrefSyncTimer = setTimeout(flushPendingCloudPrefs, CLOUD_PREF_SYNC_DEBOUNCE_MS);
}

function scheduleViewportSave() {
  if (isInPrivateStudio()) {
    state.savedStudioCameras.set(state.activeSpace, { ...state.camera });
    return;
  }
  scheduleViewportSectorLoad();
  scheduleSeedChunkLoad();
  if (courtyardLandmarkTimer) clearTimeout(courtyardLandmarkTimer);
  courtyardLandmarkTimer = setTimeout(() => {
    courtyardLandmarkTimer = null;
    courtyardDelights.onCameraSettled(state.camera, viewW, viewH, {
      inPrivateStudio: isInPrivateStudio(),
      hasModal: Boolean(state.activeModal)
    });
  }, 480);
  if (state.user && state.cloudProfile) {
    scheduleCloudPreferencePatch({
      lastViewportX: state.camera.centerX,
      lastViewportY: state.camera.centerY,
      lastViewportZoom: state.camera.zoom
    });
    return;
  }
  if (state.viewportSaveTimer) clearTimeout(state.viewportSaveTimer);
  state.viewportSaveTimer = setTimeout(() => {
    localStore.hasSavedViewport = true;
    localStore.profile.lastViewportX = state.camera.centerX;
    localStore.profile.lastViewportY = state.camera.centerY;
    localStore.profile.lastViewportZoom = state.camera.zoom;
    saveLocalStore(localStore);
  }, 650);
}

let panInertiaRaf = null;
let wheelZoomRaf = null;
let wheelZoomTarget = null;

function cancelPanInertia() {
  if (panInertiaRaf !== null) {
    cancelAnimationFrame(panInertiaRaf);
    panInertiaRaf = null;
  }
}

function cancelWheelZoom() {
  if (wheelZoomRaf !== null) {
    cancelAnimationFrame(wheelZoomRaf);
    wheelZoomRaf = null;
  }
  wheelZoomTarget = null;
}

const STROLL_HUD_IDLE_MS = 4500;
let lastStrollHudActivityMs = 0;
let lastStrollPointerPos = null;

function clearStrollHudIdleTimer() {
  if (state.strollHudIdleTimer != null) {
    clearTimeout(state.strollHudIdleTimer);
    state.strollHudIdleTimer = null;
  }
}

function scheduleStrollHudIdleFade() {
  clearStrollHudIdleTimer();
  if (!state.wallGazer || !state.galleryStroll || state.activeModal) return;
  state.strollHudIdleTimer = setTimeout(() => {
    state.strollHudIdleTimer = null;
    if (!state.wallGazer || !state.galleryStroll || state.activeModal) return;
    if (!state.strollHudAutoHidden) {
      state.strollHudAutoHidden = true;
      renderHUD();
    }
  }, STROLL_HUD_IDLE_MS);
}

function noteStrollUserActivity(forceWake = true) {
  if (!state.wallGazer || !state.galleryStroll || state.activeModal) return;
  const now = performance.now();
  const wasAutoHidden = Boolean(state.strollHudAutoHidden);
  if (wasAutoHidden && forceWake) {
    state.strollHudAutoHidden = false;
    renderHUD();
  }
  if (!wasAutoHidden && now - lastStrollHudActivityMs < 200 && state.strollHudIdleTimer != null) {
    return;
  }
  lastStrollHudActivityMs = now;
  scheduleStrollHudIdleFade();
}

function stopGalleryStroll(announce = false) {
  if (state.galleryStrollTimer != null) {
    clearTimeout(state.galleryStrollTimer);
    state.galleryStrollTimer = null;
  }
  clearStrollHudIdleTimer();
  const wasStrolling = state.galleryStroll;
  const wasAutoHidden = Boolean(state.strollHudAutoHidden);
  state.galleryStroll = false;
  state.strollHudAutoHidden = false;
  if (wasStrolling || wasAutoHidden) {
    if (announce && wasStrolling) showNotice("Gallery Stroll paused.", 1800);
    renderHUD();
  }
}

function buildGalleryStrollStops() {
  return buildGalleryStrollStopPool({
    strokes: activeStrokes(),
    seedIndex: state.wallSeedIndex,
    useSeedIndex: !isInPrivateStudio(),
    sectorSize: WALL_SECTOR_SIZE
  });
}

function scheduleNextGalleryStrollStep(delayMs = 5400) {
  if (!state.galleryStroll || !state.wallGazer) return;
  if (state.galleryStrollTimer != null) clearTimeout(state.galleryStrollTimer);
  state.galleryStrollTimer = setTimeout(() => {
    state.galleryStrollTimer = null;
    stepGalleryStroll(0);
  }, delayMs);
}

function stepGalleryStroll(stallRetryCount = 0) {
  if (!state.galleryStroll || !state.wallGazer || state.activeModal) {
    stopGalleryStroll(false);
    return;
  }
  const stops = buildGalleryStrollStops();
  if (!stops.length) {
    stopGalleryStroll(false);
    showNotice("No drawings loaded yet to stroll through.", 2200);
    return;
  }
  const selection = selectNextGalleryStrollStop({
    stops,
    visitedSectors: state.galleryStrollVisited,
    currentX: state.camera.centerX,
    currentY: state.camera.centerY,
    zoom: state.camera.zoom,
    viewW: viewW || window.innerWidth || 1280,
    sectorSize: WALL_SECTOR_SIZE,
    cooldownSize: 10
  });
  const target = selection.target;
  if (!target) {
    stopGalleryStroll(false);
    return;
  }
  state.galleryStrollVisited = selection.nextVisited;
  const spanW = Math.max(260, (target.maxX - target.minX) + 180);
  const spanH = Math.max(260, (target.maxY - target.minY) + 180);
  const fitZ = Math.min((viewW * 0.72) / spanW, (viewH * 0.72) / spanH);
  const targetZ = Math.max(0.54, Math.min(1.32, Number.isFinite(fitZ) ? fitZ : 0.92));

  prefetchSeedChunksForCamera({ centerX: target.cx, centerY: target.cy, zoom: targetZ });

  glideCameraTo(
    target.cx,
    target.cy,
    targetZ,
    2300,
    () => {
      if (state.galleryStroll && state.wallGazer) {
        scheduleNextGalleryStrollStep(5400);
      }
    },
    true,
    () => {
      if (!state.galleryStroll || !state.wallGazer) return;
      state.galleryStrollVisited = pushVisitedSectorCooldown(
        state.galleryStrollVisited,
        target.sectorKey || resolveSectorKeyForWorldPoint(target.cx, target.cy, WALL_SECTOR_SIZE),
        10
      );
      if (stallRetryCount < 3) {
        stepGalleryStroll(stallRetryCount + 1);
      } else {
        scheduleNextGalleryStrollStep(900);
      }
    }
  );
}

function toggleGalleryStroll() {
  if (!state.wallGazer) return;
  if (state.galleryStroll) {
    stopGalleryStroll(true);
    return;
  }
  const stops = buildGalleryStrollStops();
  if (!stops.length) {
    showNotice("No drawings loaded yet to stroll through.", 2200);
    return;
  }
  state.galleryStroll = true;
  state.strollHudAutoHidden = false;
  lastStrollHudActivityMs = performance.now();
  if (!Array.isArray(state.galleryStrollVisited) || state.galleryStrollVisited.length === 0) {
    state.galleryStrollVisited = [resolveSectorKeyForWorldPoint(state.camera.centerX, state.camera.centerY, WALL_SECTOR_SIZE)];
  }
  renderHUD();
  scheduleStrollHudIdleFade();
  showNotice("Gallery Stroll started — touch or scroll anytime to pause.", 2600);
  stepGalleryStroll(0);
}

function cancelCameraGlide(fromStroll = false) {
  if (!fromStroll && state.galleryStroll) {
    stopGalleryStroll(false);
  }
  if (state.cameraGlideRaf != null) {
    cancelAnimationFrame(state.cameraGlideRaf);
    state.cameraGlideRaf = null;
  }
  cancelPanInertia();
  cancelWheelZoom();
}

function startPanInertia(vxPxPerSec, vyPxPerSec) {
  if (!perfSettings().animationsEnabled) return;
  const speed = Math.hypot(vxPxPerSec, vyPxPerSec);
  if (speed < 130) return;
  cancelCameraGlide();
  const maxSpeed = 4200;
  const clampScale = speed > maxSpeed ? maxSpeed / speed : 1;
  let vx = vxPxPerSec * clampScale;
  let vy = vyPxPerSec * clampScale;
  let lastTs = performance.now();

  let lastHudSyncMs = 0;
  const step = (now) => {
    const dt = Math.min(0.05, Math.max(0.004, (now - lastTs) / 1000));
    lastTs = now;
    const decay = Math.exp(-dt * 6.5);
    const dx = vx * dt;
    const dy = vy * dt;
    state.camera.centerX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, state.camera.centerX - dx / state.camera.zoom));
    state.camera.centerY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, state.camera.centerY - dy / state.camera.zoom));
    vx *= decay;
    vy *= decay;
    renderCanvas({ skipMinimap: now - lastHudSyncMs < 48 });
    if (now - lastHudSyncMs >= 48) {
      lastHudSyncMs = now;
      renderHUD();
    }
    if (Math.hypot(vx, vy) > 14) {
      panInertiaRaf = requestAnimationFrame(step);
    } else {
      panInertiaRaf = null;
      renderHUD();
      scheduleViewportSave();
      if (state.activeGuide || state.activeStencil) renderCanvas();
    }
  };
  panInertiaRaf = requestAnimationFrame(step);
}

function queueSmoothWheelZoom(factor, focalOffsetX = 0, focalOffsetY = 0) {
  if (state.galleryStroll) {
    stopGalleryStroll(false);
  }
  if (!perfSettings().animationsEnabled) {
    zoomAround(factor, focalOffsetX, focalOffsetY);
    return;
  }
  state.hasUserMovedCamera = true;
  if (state.cameraGlideRaf != null) {
    cancelAnimationFrame(state.cameraGlideRaf);
    state.cameraGlideRaf = null;
  }
  cancelPanInertia();

  const baseZ = wheelZoomTarget ? wheelZoomTarget.targetZoom : state.camera.zoom;
  const nextTargetZ = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, baseZ * factor));
  wheelZoomTarget = {
    targetZoom: nextTargetZ,
    focalX: focalOffsetX,
    focalY: focalOffsetY
  };
  if (wheelZoomRaf !== null) return;

  let lastTs = performance.now();
  const step = (now) => {
    const t = wheelZoomTarget;
    if (!t) {
      wheelZoomRaf = null;
      return;
    }
    const dt = Math.min(0.05, Math.max(0.004, (now - lastTs) / 1000));
    lastTs = now;
    const oldZ = state.camera.zoom;
    const alpha = 1 - Math.exp(-dt * 18);
    const nextZ = Math.abs(t.targetZoom - oldZ) / Math.max(0.05, oldZ) < 0.002
      ? t.targetZoom
      : oldZ + (t.targetZoom - oldZ) * alpha;
    const clampedZ = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, nextZ));

    if (clampedZ !== oldZ) {
      const wx = state.camera.centerX + t.focalX / oldZ;
      const wy = state.camera.centerY + t.focalY / oldZ;
      state.camera.centerX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, wx - t.focalX / clampedZ));
      state.camera.centerY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, wy - t.focalY / clampedZ));
      state.camera.zoom = clampedZ;
      renderCanvas();
      renderHUD();
      syncBrushCursorRing();
    }

    if (Math.abs(t.targetZoom - state.camera.zoom) / Math.max(0.05, state.camera.zoom) >= 0.002) {
      wheelZoomRaf = requestAnimationFrame(step);
    } else {
      wheelZoomRaf = null;
      wheelZoomTarget = null;
      scheduleViewportSave();
      if (state.activeGuide || state.activeStencil) renderCanvas();
    }
  };
  wheelZoomRaf = requestAnimationFrame(step);
}

function glideCameraTo(targetX, targetY, targetZoom = 1, durationMs = 360, onDone = null, fromStroll = false, onStall = null) {
  state.hasUserMovedCamera = true;
  const tx = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, targetX));
  const ty = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, targetY));
  const tz = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, targetZoom));
  cancelCameraGlide(fromStroll);

  const startX = state.camera.centerX;
  const startY = state.camera.centerY;
  const startZ = state.camera.zoom;
  prefetchSeedChunksForCamera({ centerX: tx, centerY: ty, zoom: tz });
  if (!perfSettings().animationsEnabled || (Math.hypot(tx - startX, ty - startY) < 2 && Math.abs(tz - startZ) < 0.01)) {
    state.camera = { centerX: tx, centerY: ty, zoom: tz };
    if (!fromStroll) {
      scheduleViewportSave();
    }
    renderCanvas();
    renderHUD();
    if (typeof onDone === "function") onDone();
    return;
  }

  const stallMonitor = fromStroll && typeof onStall === "function"
    ? createStrollStallMonitor({
        startX,
        startY,
        startZoom: startZ,
        targetX: tx,
        targetY: ty,
        graceMs: 160,
        maxStallFrames: 6
      })
    : null;

  const startTime = performance.now();
  const step = (now) => {
    const t = Math.min(1, Math.max(0, (now - startTime) / durationMs));
    const eased = 1 - Math.pow(1 - t, 3);
    state.camera = {
      centerX: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, startX + (tx - startX) * eased)),
      centerY: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, startY + (ty - startY) * eased)),
      zoom: Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, startZ + (tz - startZ) * eased))
    };
    renderCanvas();
    renderHUD();
    if (stallMonitor && stallMonitor.sample(state.camera.centerX, state.camera.centerY, state.camera.zoom, now - startTime, t)) {
      state.cameraGlideRaf = null;
      onStall();
      return;
    }
    if (t < 1) {
      state.cameraGlideRaf = requestAnimationFrame(step);
    } else {
      state.cameraGlideRaf = null;
      if (!fromStroll) {
        scheduleViewportSave();
      }
      if (typeof onDone === "function") onDone();
    }
  };
  state.cameraGlideRaf = requestAnimationFrame(step);
}

function panBy(dx, dy) {
  state.hasUserMovedCamera = true;
  cancelCameraGlide();
  state.camera.centerX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, state.camera.centerX - dx / state.camera.zoom));
  state.camera.centerY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, state.camera.centerY - dy / state.camera.zoom));
  scheduleViewportSave();
  scheduleRender({ hud: true, minimap: true });
}

function zoomAround(factor, focalOffsetX = 0, focalOffsetY = 0) {
  state.hasUserMovedCamera = true;
  cancelCameraGlide();
  const oldZ = state.camera.zoom;
  const newZ = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, oldZ * factor));
  if (newZ === oldZ) return;
  const wx = state.camera.centerX + focalOffsetX / oldZ;
  const wy = state.camera.centerY + focalOffsetY / oldZ;
  state.camera.centerX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, wx - focalOffsetX / newZ));
  state.camera.centerY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, wy - focalOffsetY / newZ));
  state.camera.zoom = newZ;
  scheduleViewportSave();
  scheduleRender({ hud: true, minimap: true });
  syncBrushCursorRing();
}

function zoomToWorldRect(minX, minY, maxX, maxY) {
  const rw = Math.max(40, maxX - minX);
  const rh = Math.max(40, maxY - minY);
  const targetZ = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Math.min((viewW * 0.85) / rw, (viewH * 0.85) / rh)));
  state.mode = state.wallGazer ? "pan" : "draw";
  glideCameraTo((minX + maxX) * 0.5, (minY + maxY) * 0.5, targetZ);
}

function fitActiveWall() {
  const strokes = activeStrokes();
  if (!strokes.length) {
    glideCameraTo(0, 0, 1);
    return;
  }
  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
  for (const s of strokes) {
    if (s.minX < minX) minX = s.minX;
    if (s.minY < minY) minY = s.minY;
    if (s.maxX > maxX) maxX = s.maxX;
    if (s.maxY > maxY) maxY = s.maxY;
  }
  zoomToWorldRect(minX - 80, minY - 80, maxX + 80, maxY + 80);
}

function centerOnArtwork() {
  const strokes = activeStrokes();
  if (!strokes.length) {
    glideCameraTo(0, 0, 1);
    return;
  }
  let minX = Infinity, minY = Infinity, maxX = -Infinity, maxY = -Infinity;
  for (const s of strokes) {
    if (s.minX < minX) minX = s.minX;
    if (s.minY < minY) minY = s.minY;
    if (s.maxX > maxX) maxX = s.maxX;
    if (s.maxY > maxY) maxY = s.maxY;
  }
  glideCameraTo((minX + maxX) * 0.5, (minY + maxY) * 0.5, 1);
}

function jumpToRandomArtwork() {
  const strokes = activeStrokes();
  if (!strokes.length) {
    glideCameraTo(0, 0, 1);
    return;
  }
  const curX = state.camera.centerX;
  const curY = state.camera.centerY;
  const currentChunk = chunkIdFor(curX, curY);
  const groups = new Map();
  for (const s of strokes) {
    const cx = (s.minX + s.maxX) * 0.5;
    const cy = (s.minY + s.maxY) * 0.5;
    const key = s.chunkId || chunkIdFor(cx, cy);
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(s);
  }
  let chosen;
  if (groups.size > 1) {
    const entries = [...groups.entries()];
    const farGroups = entries.filter(([key, list]) => {
      if (key === currentChunk) return false;
      let sx = 0, sy = 0;
      for (const s of list) {
        sx += (s.minX + s.maxX) * 0.5;
        sy += (s.minY + s.maxY) * 0.5;
      }
      const dx = sx / list.length - curX;
      const dy = sy / list.length - curY;
      return dx * dx + dy * dy > 350 * 350;
    });
    const pool = farGroups.length
      ? farGroups
      : entries.filter(([key]) => key !== currentChunk);
    const activePool = pool.length ? pool : entries;
    const pickedGroup = activePool[Math.floor(Math.random() * activePool.length)][1];
    chosen = pickedGroup[Math.floor(Math.random() * pickedGroup.length)];
  } else {
    const away = strokes.filter((s) => {
      const dx = (s.minX + s.maxX) * 0.5 - curX;
      const dy = (s.minY + s.maxY) * 0.5 - curY;
      return dx * dx + dy * dy > 180 * 180;
    });
    const pool = away.length ? away : strokes;
    chosen = pool[Math.floor(Math.random() * pool.length)];
  }
  glideCameraTo((chosen.minX + chosen.maxX) * 0.5, (chosen.minY + chosen.maxY) * 0.5, 1);
}

function buildSpotLink() {
  const base = `${window.location.origin}${window.location.pathname}`;
  const x = Math.round(state.camera.centerX);
  const y = Math.round(state.camera.centerY);
  const z = state.camera.zoom.toFixed(2);
  return `${base}?x=${x}&y=${y}&z=${z}`;
}

function parseWarpCoordinateValue(raw) {
  const cleaned = String(raw ?? "")
    .trim()
    .replace(/^([xy])\s*[:=]\s*/i, "")
    .replace(/,/g, "");
  if (!/^[+-]?(?:\d+(?:\.\d+)?|\.\d+)$/.test(cleaned)) return null;
  const num = Number(cleaned);
  if (!Number.isFinite(num)) return null;
  const clamped = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, num));
  return {
    value: Math.round(clamped),
    wasClamped: Math.round(num) !== Math.round(clamped)
  };
}

function parseWarpInputPair(raw) {
  const text = String(raw ?? "").trim();
  if (!text) return null;

  // 1) Spot URL or query/hash params containing x and y (e.g. https://pubwall.art/?x=-420&y=880&z=1.2)
  if (/[?&]x=|[?&]y=|^x=|^https?:\/\//i.test(text)) {
    try {
      let queryStr = "";
      if (/^https?:\/\//i.test(text) || text.startsWith("/")) {
        const parsedUrl = new URL(text, window.location.origin);
        queryStr = parsedUrl.search || (parsedUrl.hash.includes("?") ? parsedUrl.hash.slice(parsedUrl.hash.indexOf("?")) : parsedUrl.hash.replace(/^#/, "?"));
      } else if (text.includes("?")) {
        queryStr = text.slice(text.indexOf("?"));
      } else {
        queryStr = `?${text.replace(/^[#?&]+/, "")}`;
      }
      const params = new URLSearchParams(queryStr);
      if (params.has("x") && params.has("y")) {
        const px = parseWarpCoordinateValue(params.get("x"));
        const py = parseWarpCoordinateValue(params.get("y"));
        if (px && py) {
          return { x: px.value, y: py.value };
        }
      }
    } catch {
      // Fall through to coordinate pair parsing
    }
  }

  // 2) Labeled X/Y strings (including copied readout like "X -420 · Y 880 · 100%")
  const labeledMatch = text.match(/\bx\s*[:=]?\s*([+-]?(?:\d+(?:\.\d+)?|\.\d+))\b.*?\by\s*[:=]?\s*([+-]?(?:\d+(?:\.\d+)?|\.\d+))\b/i);
  if (labeledMatch) {
    const px = parseWarpCoordinateValue(labeledMatch[1]);
    const py = parseWarpCoordinateValue(labeledMatch[2]);
    if (px && py) {
      return { x: px.value, y: py.value };
    }
  }

  // 3) Delimited coordinate pairs like "-420, 880", "(-420, 880)", "-420 880", "-420; 880"
  const unwrapped = text.replace(/^[\s(\[{]+|[\s)\]}]+$/g, "");
  const parts = unwrapped.split(/[\s,;\/|]+/).filter(Boolean);
  if (parts.length === 2) {
    const px = parseWarpCoordinateValue(parts[0]);
    const py = parseWarpCoordinateValue(parts[1]);
    if (px && py) {
      return { x: px.value, y: py.value };
    }
  }

  return null;
}

async function copySpotLink() {
  const url = buildSpotLink();
  try {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      await navigator.clipboard.writeText(url);
    } else {
      const ta = document.createElement("textarea");
      ta.value = url;
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      ta.remove();
    }
    if (!state.user && countUnpublishedLocalStrokes() > 0) {
      showNotice("Spot link copied! Publish your local strokes so others see them here.", {
        actionLabel: "Publish",
        onAction: () => openSignInModal("publish")
      });
    } else {
      showNotice("Spot link copied! Share it to jump right here.");
    }
  } catch {
    showNotice(`Spot link: ${url}`);
  }
}

function ensureFreshPulseLoop() {
  if (state.freshPulseRaf != null) return;
  const tick = () => {
    const now = Date.now();
    state.freshPulses = state.freshPulses.filter((p) => now - p.createdAtMs < 12000);
    if (state.showMinimap && state.freshPulses.length > 0) {
      const bounds = getActiveMinimapBounds();
      const interaction = {
        hoveringViewport: minimapView.hoverViewport,
        draggingViewport: minimapDrag.active && (minimapDrag.mode === "drag-viewport" || minimapDrag.mode === "scrub-viewport"),
        panningMap: minimapDrag.active && (minimapDrag.mode === "pan-map" || minimapDrag.mode === "pinch")
      };
      const curStrokes = activeStrokes();
      state.minimapTransform = drawMinimap(minimapCanvas, curStrokes, state.camera, viewW, viewH, state.freshPulses, bounds, interaction, getSpatialIndex(curStrokes), MAX_FRONTIER_SECTORS);
    }
    if (state.freshPulses.length > 0) {
      state.freshPulseRaf = requestAnimationFrame(tick);
    } else {
      state.freshPulseRaf = null;
    }
  };
  state.freshPulseRaf = requestAnimationFrame(tick);
}

function clearPresenceOverlay() {
  if (state.presenceRaf != null) {
    cancelAnimationFrame(state.presenceRaf);
    state.presenceRaf = null;
  }
  courtyardDelights.clearVisuals();
  presenceOverlay.clear(presenceCtx, viewW, viewH, presenceEdgeLayer);
}

function renderPresenceOverlay(nowMs = Date.now()) {
  const animOn = perfSettings().animationsEnabled !== false;
  const nibsAllowed = animOn && perfSettings().liveWallStream && perfSettings().floatingNibsEnabled !== false;
  const delightsActive = animOn && courtyardDelights.hasActiveVisuals(nowMs);

  let nibsAlive = false;
  if (nibsAllowed) {
    nibsAlive = presenceOverlay.render(
      presenceCtx,
      presenceEdgeLayer,
      state.camera,
      viewW,
      viewH,
      nowMs,
      (tx, ty) => glideCameraTo(tx, ty, Math.max(state.camera.zoom, 1.05))
    );
  } else if (presenceOverlay.hasActiveNibs() || presenceOverlay.hasDrawnAnything) {
    presenceOverlay.clear(presenceCtx, viewW, viewH, presenceEdgeLayer);
  }

  if (delightsActive && presenceCtx) {
    if (!nibsAlive) {
      presenceCtx.clearRect(0, 0, viewW, viewH);
    }
    courtyardDelights.renderVisuals(presenceCtx, state.camera, viewW, viewH, nowMs);
    return true;
  }

  if (!nibsAlive && courtyardDelights.hasDrawnAnything && presenceCtx) {
    presenceCtx.clearRect(0, 0, viewW, viewH);
    courtyardDelights.hasDrawnAnything = false;
  }
  return nibsAlive;
}

function ensurePresenceLoop() {
  if (state.presenceRaf != null) return;
  const animOn = perfSettings().animationsEnabled !== false;
  if (!animOn) return;
  const nibsAllowed = perfSettings().liveWallStream && perfSettings().floatingNibsEnabled !== false;
  if (!nibsAllowed && !courtyardDelights.hasActiveVisuals()) return;

  const tick = () => {
    const now = Date.now();
    const delightsActive = courtyardDelights.hasActiveVisuals(now);
    const highFps = presenceOverlay.needsHighFps(now) || delightsActive;
    const minInterval = highFps ? 0 : 48; // ~20fps calm float, 60fps active trace/fadeout/firefly
    if (now - state.presenceLastTickMs >= minInterval) {
      state.presenceLastTickMs = now;
      const alive = renderPresenceOverlay(now);
      if (!alive) {
        state.presenceRaf = null;
        return;
      }
    }
    if ((nibsAllowed && presenceOverlay.hasActiveNibs()) || courtyardDelights.hasActiveVisuals(now)) {
      state.presenceRaf = requestAnimationFrame(tick);
    } else {
      state.presenceRaf = null;
    }
  };
  state.presenceLastTickMs = 0;
  state.presenceRaf = requestAnimationFrame(tick);
}

function pickFrontierSpawnPoint(strokes) {
  if (!strokes || !strokes.length) return { x: 0, y: 0 };
  const groups = new Map();
  for (const s of strokes) {
    const cx = (Number(s.minX) + Number(s.maxX)) * 0.5;
    const cy = (Number(s.minY) + Number(s.maxY)) * 0.5;
    const key = s.chunkId || chunkIdFor(cx, cy);
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(s);
  }
  const entries = [...groups.values()];
  const chosenList = entries[Math.floor(Math.random() * entries.length)];
  let sumX = 0;
  let sumY = 0;
  for (const s of chosenList) {
    sumX += (Number(s.minX) + Number(s.maxX)) * 0.5;
    sumY += (Number(s.minY) + Number(s.maxY)) * 0.5;
  }
  const centroidX = sumX / chosenList.length;
  const centroidY = sumY / chosenList.length;

  const anchor = chosenList[Math.floor(Math.random() * chosenList.length)];
  const ax = (Number(anchor.minX) + Number(anchor.maxX)) * 0.5;
  const ay = (Number(anchor.minY) + Number(anchor.maxY)) * 0.5;

  const dx = ax - centroidX;
  const dy = ay - centroidY;
  const dist = Math.hypot(dx, dy);
  let dirX;
  let dirY;
  if (dist > 24) {
    dirX = dx / dist;
    dirY = dy / dist;
  } else {
    const angle = Math.random() * Math.PI * 2;
    dirX = Math.cos(angle);
    dirY = Math.sin(angle);
  }
  const nudge = 160 + Math.random() * 160;
  return {
    x: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, ax + dirX * nudge)),
    y: Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, ay + dirY * nudge))
  };
}

function tryApplyPendingFrontierSpawn(strokes) {
  if (
    !state.pendingFrontierSpawn ||
    state.hasAppliedFrontierSpawn ||
    state.hasUrlSpot ||
    state.hasUserMovedCamera
  ) {
    return;
  }
  if (!strokes || !strokes.length) return;
  const spot = pickFrontierSpawnPoint(strokes);
  state.hasAppliedFrontierSpawn = true;
  state.pendingFrontierSpawn = false;
  state.camera = { centerX: spot.x, centerY: spot.y, zoom: 1 };
  localStore.hasSavedViewport = true;
  scheduleViewportSave();
  const sx = sectorCoord(spot.x);
  const sy = sectorCoord(spot.y);
  showNotice(`Landed on the frontier · Sector (${sx}, ${sy})`);
}

function ingestCloudStrokeDelta({ addedOrModified = [], removedIds = [], isBootstrap = false }) {
  if (state.serverQuotaExceeded) {
    state.serverQuotaExceeded = false;
    state.serverQuotaDismissed = false;
  }

  const prevKnown = state.knownCloudIds;
  const removedSet = new Set(removedIds || []);
  if (removedSet.size > 0) {
    recordDeletedSnapshotStrokesByIds(removedSet);
    for (const id of removedSet) {
      state.deletedCloudStrokeIds.add(id);
    }
  }

  let nextList;
  if (isBootstrap) {
    nextList = addedOrModified.filter((s) => s && s.id && !state.deletedCloudStrokeIds.has(s.id));
    state.wallIsCapped = addedOrModified.length >= WALL_GLOBAL_LIMIT;
  } else {
    const byId = new Map();
    for (const s of state.cloudStrokes) {
      if (s && s.id && !removedSet.has(s.id) && !state.deletedCloudStrokeIds.has(s.id)) {
        byId.set(s.id, s);
      }
    }
    let clearedDeleteRecord = false;
    for (const s of addedOrModified) {
      if (s && s.id && !removedSet.has(s.id)) {
        state.deletedCloudStrokeIds.delete(s.id);
        if (state.deletedSnapshotStrokesById.delete(s.id)) {
          clearedDeleteRecord = true;
        }
        const prev = byId.get(s.id);
        if (prev && prev._seedChunkKey && !s._seedChunkKey) {
          s._seedChunkKey = prev._seedChunkKey;
        }
        byId.set(s.id, s);
      }
    }
    if (clearedDeleteRecord) {
      state.deletedSnapshotRevision += 1;
    }
    nextList = Array.from(byId.values());
  }

  nextList.sort(compareCloudStrokes);
  state.cloudStrokes = nextList;
  state.wallWatermarkMs = computeWatermarkMs(nextList, state.wallWatermarkMs);
  if (state.wallIsCapped) {
    scheduleViewportSectorLoad();
  }
  rebuildMergedCloudStrokes();
  tryApplyPendingFrontierSpawn(nextList);
  if (addedOrModified.length > 0 || removedSet.size > 0 || isBootstrap) {
    if (removedSet.size > 0) invalidateAtlasSectorCache();
    if (isBootstrap) {
      markWallCacheDirty({ fullReplace: true });
    } else {
      const upserts = addedOrModified.filter((s) => s && s.id && !removedSet.has(s.id));
      markWallCacheDirty({ upserts, deletes: Array.from(removedSet) });
    }
    scheduleSaveStrokeCache();
    if (state.activeModal === "atlas") renderModal({ liveUpdate: true });
  }

  const ids = new Set(nextList.map((s) => s.id));
  if (prevKnown === null || isBootstrap || !perfSettings().animationsEnabled || !perfSettings().liveWallStream) {
    state.knownCloudIds = ids;
    return;
  }
  const myId = state.user ? state.user.uid : localStore.deviceId;
  const nowMs = Date.now();
  const newlyArrived = addedOrModified.filter(
    (s) => s && s.id && !prevKnown.has(s.id) && s.userId !== myId && isFreshLiveStroke(s, nowMs)
  );
  state.knownCloudIds = ids;
  if (newlyArrived.length > 0) {
    const now = Date.now();
    const added = newlyArrived.map((s) => ({
      id: s.id,
      worldX: (s.minX + s.maxX) * 0.5,
      worldY: (s.minY + s.maxY) * 0.5,
      authorName: sanitizeCustomArtistName(s.authorName, "Artist"),
      createdAtMs: now
    }));
    state.freshPulses = [...state.freshPulses.filter((p) => now - p.createdAtMs < 12000), ...added].slice(-12);
    ensureFreshPulseLoop();
    if (perfSettings().floatingNibsEnabled !== false && presenceOverlay.ingestStrokes(newlyArrived, now, sanitizeCustomArtistName)) {
      ensurePresenceLoop();
    }
  }
}

// --- Stroke Commit & Undo ---
async function finishDraftStroke() {
  studioAudio.endStroke();
  hudFade.endStroke(false);
  const raw = state.draftPoints;
  const seed = state.draftSeed;
  state.draftPoints = [];
  renderCanvas();
  if (!raw.length) return;

  const prepared = simplifyPoints(raw);
  if (prepared.length < 2) return;
  if (state.redoStack.length > 0) state.redoStack = [];

  const xs = prepared.map((p) => Number(p.x.toFixed(2)));
  const ys = prepared.map((p) => Number(p.y.toFixed(2)));
  const ps = extractPressureArray(prepared);
  const minX = Math.min(...xs), maxX = Math.max(...xs);
  const minY = Math.min(...ys), maxY = Math.max(...ys);
  const markCenterX = (minX + maxX) * 0.5;
  const markCenterY = (minY + maxY) * 0.5;
  const bucket = currentHourBucket();
  const todayUtc = utcDateString();
  const yesterdayUtc = yesterdayUtcDateString();
  const profile = activeProfile();
  const prevUnlocked = new Set(DRAWING_TOOLS.filter((t) => isToolUnlocked(t, profile.totalStrokes, profile.activeDays)).map((t) => t.id));
  const prevMasterUnlocked = isMasterPaletteUnlocked(profile.totalStrokes, profile.activeDays);

  const payload = {
    toolId: state.selectedTool.id,
    colorArgb: state.selectedColor,
    strokeWidth: state.strokeWidth,
    opacity: Math.max(0.15, Math.min(1, Number(state.strokeOpacity) || state.selectedTool.defaultOpacity)),
    blendMode: state.selectedBlendMode || "normal",
    ...(state.activeStencil ? { stencil: sanitizeStencil(state.activeStencil) } : {}),
    seed,
    pointsX: xs,
    pointsY: ys,
    ...(ps ? { pointsP: ps } : {}),
    minX,
    minY,
    maxX,
    maxY
  };

  const strokeUnlockUse = {
    tool: state.selectedTool,
    colorArgb: state.selectedColor,
    stencil: state.activeStencil,
    guide: state.activeGuide
  };

  courtyardDelights.onStrokeFinished({
    xs,
    ys,
    colorArgb: state.selectedColor,
    usedGuide: Boolean(state.activeGuide),
    usedStencil: Boolean(state.activeStencil),
    animationsEnabled: perfSettings().animationsEnabled !== false
  });

  const activeStudio = activePrivateStudio();
  if (activeStudio && state.user) {
    if (isCurrentSpaceReadOnly()) {
      showNotice(
        isStudioGrace(activeStudio)
          ? "This studio is in its 90-day read-only grace period. You can still export PNGs."
          : "You are a read-only visitor in this studio."
      );
      return;
    }
    const studioId = activeStudio.id;
    const authorName = sanitizeCustomArtistName(profile.artistName, "Wall Artist");
    const optId = `ps_${Date.now()}_${Math.floor(10000 + Math.random() * 89999)}`;
    const optStroke = {
      id: optId,
      userId: state.user.uid,
      authorName,
      visibility: "private",
      chunkId: chunkIdFor(xs[0], ys[0]),
      createdAtMs: Date.now(),
      _studioId: studioId,
      ...payload
    };
    optimisticStudioStrokes = [...optimisticStudioStrokes, optStroke];
    clearUnlockCelebrationIfUsed(strokeUnlockUse);
    recordRecentMark(markCenterX, markCenterY, state.camera.zoom, payload.toolId);
    renderCanvas();
    renderHUD();

    optimisticStrokeCommitChain = optimisticStrokeCommitChain.then(async () => {
      try {
        const created = await cloud.commitPrivateStroke(studioId, state.user.uid, authorName, payload, optId);
        optimisticStudioStrokes = optimisticStudioStrokes.filter((s) => s.id !== optId);
        if (state.activeSpace === studioId && !state.studioStrokes.some((s) => s.id === created.id)) {
          state.studioStrokes = [...state.studioStrokes, created];
          state.studioWatermarkMs = computeWatermarkMs(state.studioStrokes, state.studioWatermarkMs);
          saveStudioCache(studioId, state.studioStrokes, state.studioWatermarkMs);
        }
      } catch (err) {
        optimisticStudioStrokes = optimisticStudioStrokes.filter((s) => s.id !== optId);
        if (!handlePotentialServerQuotaError(err)) {
          showNotice(err?.message || "Could not save stroke to private studio.");
        }
        renderCanvas();
        renderHUD();
      }
    });
    return;
  }

  if (state.user && state.cloudProfile) {
    const uid = state.user.uid;
    const authorName = sanitizeCustomArtistName(state.cloudProfile.artistName, "Wall Artist");
    const optId = `w_${Date.now()}_${Math.floor(10000 + Math.random() * 89999)}`;
    const optStroke = {
      id: optId,
      userId: uid,
      authorName,
      visibility: "public",
      chunkId: chunkIdFor(xs[0], ys[0]),
      createdAtMs: Date.now(),
      ...payload
    };
    // Optimistically draw immediately without waiting for Firestore network ACK
    optimisticPublicStrokes = [...optimisticPublicStrokes, optStroke];
    clearUnlockCelebrationIfUsed(strokeUnlockUse);
    recordRecentMark(markCenterX, markCenterY, state.camera.zoom, payload.toolId);
    const estNextTotal = Number(state.cloudProfile.totalStrokes || 0) + optimisticPublicStrokes.length;
    const estNextDays = state.cloudProfile.lastActiveDay !== todayUtc
      ? Number(state.cloudProfile.activeDays || 0) + 1
      : Number(state.cloudProfile.activeDays || 0);
    const unlockedNow = DRAWING_TOOLS.find((t) => !prevUnlocked.has(t.id) && isToolUnlocked(t, estNextTotal, estNextDays));
    const unlockedMasterNow = !prevMasterUnlocked && isMasterPaletteUnlocked(estNextTotal, estNextDays);
    if (unlockedNow) state.newlyUnlockedTool = unlockedNow;
    if (unlockedMasterNow) state.newlyUnlockedMasterPigments = true;
    renderCanvas();
    renderHUD();

    // Serialize Firestore writes FIFO so rapid consecutive strokes never collide on profile counters
    optimisticStrokeCommitChain = optimisticStrokeCommitChain.then(async () => {
      try {
        const liveProfile = state.cloudProfile || profile;
        const createdId = await cloud.commitStroke(uid, liveProfile, payload, bucket, todayUtc, yesterdayUtc, optId);
        optimisticPublicStrokes = optimisticPublicStrokes.filter((s) => s.id !== optId);
        if (!perfSettings().liveWallStream) {
          if (!state.cloudStrokes.some((s) => s.id === createdId)) {
            const committedStroke = { ...optStroke, id: createdId };
            state.cloudStrokes = [...state.cloudStrokes, committedStroke];
            rebuildMergedCloudStrokes();
            markWallCacheDirty({ upserts: [committedStroke] });
            scheduleSaveStrokeCache();
          }
        } else if (state.cloudProfile) {
          // Keep optimistic profile counters advancing cleanly before snapshot arrives
          const curUsed = state.cloudProfile.hourBucket === bucket ? Number(state.cloudProfile.strokesThisHour || 0) : 0;
          state.cloudProfile = {
            ...state.cloudProfile,
            totalStrokes: Number(state.cloudProfile.totalStrokes || 0) + 1,
            hourBucket: bucket,
            strokesThisHour: curUsed + 1,
            lastActiveDay: todayUtc
          };
        }
        renderHUD();
      } catch (err) {
        optimisticPublicStrokes = optimisticPublicStrokes.filter((s) => s.id !== optId);
        if (!handlePotentialServerQuotaError(err)) {
          showNotice(err?.message || "Could not sync stroke.");
        }
        renderCanvas();
        renderHUD();
      }
    });
    return;
  }
    const used = effectiveStrokesThisHour();
    const maxHr = maxStrokesPerHour();
    if (used >= maxHr) {
      showNotice(`Hourly limit reached (${maxHr}/${maxHr}). Resets in ${formatCountdown(secondsUntilNextHour())}.`);
      return;
    }
    const isNewDay = localStore.profile.lastActiveDay !== todayUtc;
    const nextDays = isNewDay ? localStore.profile.activeDays + 1 : localStore.profile.activeDays;
    const nextStreak =
      localStore.profile.lastActiveDay === todayUtc
        ? Math.max(1, localStore.profile.currentStreak)
        : localStore.profile.lastActiveDay === yesterdayUtc
          ? localStore.profile.currentStreak + 1
          : 1;
    localStore.profile.totalStrokes += 1;
    localStore.profile.activeDays = nextDays;
    localStore.profile.currentStreak = nextStreak;
    localStore.profile.longestStreak = Math.max(localStore.profile.longestStreak, nextStreak);
    localStore.profile.lastActiveDay = todayUtc;
    localStore.profile.hourBucket = bucket;
    localStore.profile.strokesThisHour = used + 1;

    const stroke = {
      id: `loc_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`,
      userId: localStore.deviceId,
      authorName: sanitizeCustomArtistName(localStore.profile.artistName, "Local Artist"),
      visibility: "public",
      chunkId: chunkIdFor(xs[0], ys[0]),
      ...payload
    };
    localStore.strokes.push(stroke);
    if (localStore.strokes.length > MAX_LOCAL_STROKES) {
      localStore.strokes = localStore.strokes.slice(-MAX_LOCAL_STROKES);
    }
    saveLocalStore(localStore);
    clearUnlockCelebrationIfUsed(strokeUnlockUse);
    recordRecentMark(markCenterX, markCenterY, state.camera.zoom, payload.toolId);

    state.sessionLocalStrokes += 1;
    const nowMs = Date.now();
    const nudgeCooldownElapsed =
      state.signInNudgeDismissedAtMs <= 0 ||
      (nowMs - state.signInNudgeDismissedAtMs) >= SIGNIN_NUDGE_COOLDOWN_MS;
    const shouldShowNudgePopup =
      state.sessionLocalStrokes >= 3 &&
      countUnpublishedLocalStrokes() > 0 &&
      nudgeCooldownElapsed &&
      !state.wallGazer &&
      !state.activeModal;

    const unlockedNow = DRAWING_TOOLS.find(
      (t) => !prevUnlocked.has(t.id) && isToolUnlocked(t, localStore.profile.totalStrokes, localStore.profile.activeDays)
    );
    const unlockedMasterNow = !prevMasterUnlocked && isMasterPaletteUnlocked(localStore.profile.totalStrokes, localStore.profile.activeDays);
    if (unlockedNow) state.newlyUnlockedTool = unlockedNow;
    if (unlockedMasterNow) state.newlyUnlockedMasterPigments = true;

    if (shouldShowNudgePopup) {
      dismissLocalSignInNudge(nowMs);
      openModal("local_signin_nudge");
    }

  renderCanvas();
  renderHUD();
}

let undoInFlight = false;
let redoInFlight = false;

function pushRedoSnapshot(stroke) {
  if (!stroke || !Array.isArray(stroke.pointsX) || stroke.pointsX.length < 2) return;
  state.redoStack = [...state.redoStack, { ...stroke }].slice(-MAX_REDO_STACK);
}

async function undoLastStroke() {
  if (undoInFlight || redoInFlight) return;
  undoInFlight = true;
  try {
    const activeStudio = activePrivateStudio();
    if (activeStudio && state.user) {
      if (isCurrentSpaceReadOnly()) {
        showNotice("This studio is currently read-only.");
        return;
      }
      const myLatest = [...state.studioStrokes].reverse().find((s) => s.userId === state.user.uid);
      if (!myLatest) return;
      try {
        await cloud.deletePrivateStroke(activeStudio.id, myLatest.id);
        state.studioStrokes = state.studioStrokes.filter((s) => s.id !== myLatest.id);
        saveStudioCache(activeStudio.id, state.studioStrokes, state.studioWatermarkMs);
        pushRedoSnapshot(myLatest);
        showNotice("Undid last studio stroke.");
      } catch (err) {
        showNotice(err?.message || "Could not undo studio stroke.");
      }
      renderCanvas();
      renderHUD();
      return;
    }
    const bucket = currentHourBucket();
    if (state.user && state.cloudProfile) {
      const myLatest = [...state.mergedCloudStrokes].reverse().find((s) => s.userId === state.user.uid);
      if (!myLatest) return;
      try {
        await cloud.undoStroke(state.user.uid, state.cloudProfile, myLatest.id, bucket);
        recordDeletedSnapshotStrokesByIds([myLatest.id], [myLatest]);
        state.deletedCloudStrokeIds.add(myLatest.id);
        for (const [k, list] of state.sectorCache.entries()) {
          if (list.some((s) => s.id === myLatest.id)) {
            state.sectorCache.set(k, list.filter((s) => s.id !== myLatest.id));
          }
        }
        state.activeSectorStrokes = state.activeSectorStrokes.filter((s) => s.id !== myLatest.id);
        state.cloudStrokes = state.cloudStrokes.filter((s) => s.id !== myLatest.id);
        rebuildMergedCloudStrokes();
        invalidateAtlasSectorCache();
        markWallCacheDirty({ deletes: [myLatest.id] });
        scheduleSaveStrokeCache();
        pushRedoSnapshot(myLatest);
        showNotice("Undid last stroke and refunded quota.");
      } catch (err) {
        showNotice(err?.message || "Could not undo stroke.");
      }
    } else {
      if (!localStore.strokes.length) return;
      const removed = localStore.strokes.pop();
      localStore.profile.totalStrokes = Math.max(0, localStore.profile.totalStrokes - 1);
      if (localStore.profile.hourBucket === bucket) {
        localStore.profile.strokesThisHour = Math.max(0, localStore.profile.strokesThisHour - 1);
      }
      localStore.publishedIds = localStore.publishedIds.filter((id) => id !== removed.id);
      saveLocalStore(localStore);
      pushRedoSnapshot(removed);
      showNotice("Undid last stroke and refunded quota.");
    }
    renderCanvas();
    renderHUD();
  } finally {
    undoInFlight = false;
    renderHUD();
  }
}

async function redoLastStroke() {
  if (redoInFlight || undoInFlight || !state.redoStack.length) return;
  const activeStudio = activePrivateStudio();
  if (activeStudio && isCurrentSpaceReadOnly()) {
    showNotice("This studio is currently read-only.");
    return;
  }
  const strokeToRestore = state.redoStack[state.redoStack.length - 1];
  state.redoStack = state.redoStack.slice(0, -1);
  redoInFlight = true;
  renderHUD();

  const xs = Array.isArray(strokeToRestore.pointsX) ? strokeToRestore.pointsX : [];
  const ys = Array.isArray(strokeToRestore.pointsY) ? strokeToRestore.pointsY : [];
  const ps = Array.isArray(strokeToRestore.pointsP) && strokeToRestore.pointsP.length === xs.length
    ? strokeToRestore.pointsP
    : null;
  if (xs.length < 2 || ys.length < 2) {
    redoInFlight = false;
    renderHUD();
    return;
  }
  const minX = Number.isFinite(Number(strokeToRestore.minX)) ? Number(strokeToRestore.minX) : Math.min(...xs);
  const maxX = Number.isFinite(Number(strokeToRestore.maxX)) ? Number(strokeToRestore.maxX) : Math.max(...xs);
  const minY = Number.isFinite(Number(strokeToRestore.minY)) ? Number(strokeToRestore.minY) : Math.min(...ys);
  const maxY = Number.isFinite(Number(strokeToRestore.maxY)) ? Number(strokeToRestore.maxY) : Math.max(...ys);
  const toolMeta = toolById(strokeToRestore.toolId);
  const payload = {
    toolId: toolMeta.id,
    colorArgb: Number.isFinite(Number(strokeToRestore.colorArgb)) ? Number(strokeToRestore.colorArgb) : state.selectedColor,
    strokeWidth: Number.isFinite(Number(strokeToRestore.strokeWidth)) ? Number(strokeToRestore.strokeWidth) : toolMeta.defaultWidth,
    opacity: Math.max(0.15, Math.min(1, Number(strokeToRestore.opacity) || toolMeta.defaultOpacity)),
    blendMode: BLEND_MODES.some((m) => m.id === strokeToRestore.blendMode) ? strokeToRestore.blendMode : "normal",
    ...(strokeToRestore.stencil ? { stencil: sanitizeStencil(strokeToRestore.stencil) } : {}),
    seed: Number.isFinite(Number(strokeToRestore.seed)) ? Number(strokeToRestore.seed) : 1,
    pointsX: xs,
    pointsY: ys,
    ...(ps ? { pointsP: ps } : {}),
    minX,
    minY,
    maxX,
    maxY
  };

  try {
    const profile = activeProfile();
    const bucket = currentHourBucket();
    const todayUtc = utcDateString();
    const yesterdayUtc = yesterdayUtcDateString();

    if (activeStudio && state.user) {
      const authorName = sanitizeCustomArtistName(profile.artistName, "Wall Artist");
      const created = await cloud.commitPrivateStroke(activeStudio.id, state.user.uid, authorName, payload);
      if (!state.studioStrokes.some((s) => s.id === created.id)) {
        state.studioStrokes = [...state.studioStrokes, created];
        state.studioWatermarkMs = computeWatermarkMs(state.studioStrokes, state.studioWatermarkMs);
        saveStudioCache(activeStudio.id, state.studioStrokes, state.studioWatermarkMs);
      }
      showNotice("Redid studio stroke.");
    } else if (state.user && state.cloudProfile) {
      const used = effectiveStrokesThisHour();
      const maxHr = maxStrokesPerHour(state.cloudProfile);
      if (used >= maxHr) {
        pushRedoSnapshot(strokeToRestore);
        showNotice(`Hourly limit reached (${maxHr}/${maxHr}). Resets in ${formatCountdown(secondsUntilNextHour())}.`);
        return;
      }
      const createdId = await cloud.commitStroke(state.user.uid, state.cloudProfile, payload, bucket, todayUtc, yesterdayUtc);
      if (!perfSettings().liveWallStream) {
        const restoredCloudStroke = {
          id: createdId,
          userId: state.user.uid,
          authorName: sanitizeCustomArtistName(state.cloudProfile.artistName, "Wall Artist"),
          visibility: "public",
          chunkId: chunkIdFor(xs[0], ys[0]),
          createdAtMs: Date.now(),
          ...payload
        };
        state.cloudStrokes = [...state.cloudStrokes, restoredCloudStroke];
        rebuildMergedCloudStrokes();
        markWallCacheDirty({ upserts: [restoredCloudStroke] });
        scheduleSaveStrokeCache();
      }
      showNotice("Redid stroke.");
    } else {
      const used = effectiveStrokesThisHour();
      const maxHr = maxStrokesPerHour();
      if (used >= maxHr) {
        pushRedoSnapshot(strokeToRestore);
        showNotice(`Hourly limit reached (${maxHr}/${maxHr}). Resets in ${formatCountdown(secondsUntilNextHour())}.`);
        return;
      }
      localStore.profile.totalStrokes += 1;
      localStore.profile.hourBucket = bucket;
      localStore.profile.strokesThisHour = used + 1;
      const restored = {
        id: `loc_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`,
        userId: localStore.deviceId,
        authorName: sanitizeCustomArtistName(localStore.profile.artistName, "Local Artist"),
        visibility: "public",
        chunkId: chunkIdFor(xs[0], ys[0]),
        ...payload
      };
      localStore.strokes.push(restored);
      if (localStore.strokes.length > MAX_LOCAL_STROKES) {
        localStore.strokes = localStore.strokes.slice(-MAX_LOCAL_STROKES);
      }
      saveLocalStore(localStore);
      showNotice("Redid stroke.");
    }
  } catch (err) {
    pushRedoSnapshot(strokeToRestore);
    if (!handlePotentialServerQuotaError(err)) {
      showNotice(err?.message || "Could not redo stroke.");
    }
  } finally {
    redoInFlight = false;
    renderCanvas();
    renderHUD();
  }
}

// --- Pointer / Pen / Multi-Touch / Wheel Canvas Gestures ---
const MULTI_TOUCH_GUARD_MS = 60;
const activePointers = new Map(); // pointerId -> { x, y, type }
let multiTouchActive = false;
let prevPinchDist = 0;
let prevPinchCenter = null;
let singleStartPos = null;
let singleLastPos = null;
let singleDragTotal = 0;
let panVelX = 0;
let panVelY = 0;
let panLastMoveTs = 0;
let drawingActive = false;
let strokePointerDownTs = 0;
let pendingTouchStroke = null; // Holds nascent touch stroke during the 60ms multi-touch guard window
let activeStrokePointerId = null;
let activePenPointerId = null;
let activeStencilHandle = null; // null | "move" | "rotate" | "resize"
let activeGuideHandle = null; // null | "move" | "rotate" | "resize"
let activeGuideSnap = null;
let sprayHoldTimer = null;
let sprayHoldAnchor = null;
let sprayHoldTick = 0;

function stopSprayHoldDwell() {
  if (sprayHoldTimer) {
    clearInterval(sprayHoldTimer);
    sprayHoldTimer = null;
  }
  sprayHoldAnchor = null;
}

function startSprayHoldDwell(worldPt) {
  stopSprayHoldDwell();
  if (!state.selectedTool?.isSprayTool) return;
  sprayHoldAnchor = worldPt;
  sprayHoldTick = 0;
  sprayHoldTimer = setInterval(() => {
    if (!drawingActive || !sprayHoldAnchor || !state.selectedTool?.isSprayTool) {
      stopSprayHoldDwell();
      return;
    }
    if (state.draftPoints.length >= 240) return;
    sprayHoldTick += 1;
    const sign = sprayHoldTick % 2 === 0 ? 1 : -1;
    const alt = Math.floor(sprayHoldTick / 2) % 2 === 0 ? 1 : -1;
    state.draftPoints.push({
      x: sprayHoldAnchor.x + sign * 1.45,
      y: sprayHoldAnchor.y + alt * 1.15
    });
    scheduleRender({ hud: false, minimap: false });
  }, 52);
}

function hitTestActiveStencilHandle(clientX, clientY) {
  if (state.wallGazer || !state.activeStencil) return null;
  const handles = computeStencilScreenHandles(state.activeStencil, viewW, viewH, state.camera);
  const hitR = 26;
  if (Math.hypot(clientX - handles.moveHandle.x, clientY - handles.moveHandle.y) <= hitR) return "move";
  if (Math.hypot(clientX - handles.rotateHandle.x, clientY - handles.rotateHandle.y) <= hitR) return "rotate";
  if (Math.hypot(clientX - handles.resizeHandle.x, clientY - handles.resizeHandle.y) <= hitR) return "resize";
  return null;
}

function hitTestActiveGuideHandle(clientX, clientY) {
  if (state.wallGazer || !state.activeGuide) return null;
  const handles = computeDraftingGuideHandles(state.activeGuide, viewW, viewH, state.camera);
  const hitR = 26;
  if (Math.hypot(clientX - handles.moveHandle.x, clientY - handles.moveHandle.y) <= hitR) return "move";
  if (handles.rotateHandle && Math.hypot(clientX - handles.rotateHandle.x, clientY - handles.rotateHandle.y) <= hitR) return "rotate";
  if (Math.hypot(clientX - handles.resizeHandle.x, clientY - handles.resizeHandle.y) <= hitR) return "resize";
  return null;
}

function releaseCanvasPointerCaptureSafe(pointerId) {
  if (pointerId == null) return;
  try {
    if (canvas.hasPointerCapture?.(pointerId)) {
      canvas.releasePointerCapture(pointerId);
    }
  } catch {
    // Ignore already-released or unsupported pointer captures
  }
}

function cancelNascentStroke() {
  if (pendingTouchStroke?.timer) {
    clearTimeout(pendingTouchStroke.timer);
  }
  pendingTouchStroke = null;
  strokePointerDownTs = 0;
  stopSprayHoldDwell();
  if (drawingActive) {
    drawingActive = false;
    studioAudio.endStroke();
    hudFade.endStroke(true);
  }
  activeStrokePointerId = null;
  activeGuideSnap = null;
  state.draftPoints = [];
}

function promotePendingTouchStroke() {
  if (!pendingTouchStroke || multiTouchActive) {
    if (pendingTouchStroke) cancelNascentStroke();
    return false;
  }
  const pending = pendingTouchStroke;
  if (pending.timer) {
    clearTimeout(pending.timer);
  }
  pendingTouchStroke = null;
  state.inspectedArtist = null;
  state.inspectedStroke = null;
  state.selectedArea = null;
  drawingActive = true;
  state.draftSeed = Math.floor(1 + Math.random() * 99999999);
  state.draftPoints = [pending.startWorld];
  for (const s of pending.samples) {
    appendDraftSample(s.clientX, s.clientY, s.pressure);
  }
  const latestPt = state.draftPoints[state.draftPoints.length - 1] || pending.startWorld;
  startSprayHoldDwell(latestPt);
  hudFade.beginStroke(pending.clientX, pending.clientY);
  studioAudio.beginStroke(state.selectedTool?.id, pending.clientX, pending.clientY, viewW, state.strokeWidth);
  scheduleRender({ hud: true, minimap: false });
  return true;
}

function resetAllCanvasPointers() {
  stopSprayHoldDwell();
  studioAudio.endStroke();
  activeStencilHandle = null;
  activeGuideHandle = null;
  activeGuideSnap = null;
  if (pendingTouchStroke) {
    cancelNascentStroke();
  } else if (drawingActive && state.draftPoints.length > 0) {
    drawingActive = false;
    finishDraftStroke();
  } else {
    drawingActive = false;
    state.draftPoints = [];
    hudFade.endStroke(true);
  }
  strokePointerDownTs = 0;
  for (const id of activePointers.keys()) {
    releaseCanvasPointerCaptureSafe(id);
  }
  releaseCanvasPointerCaptureSafe(activeStrokePointerId);
  releaseCanvasPointerCaptureSafe(activePenPointerId);
  activePointers.clear();
  multiTouchActive = false;
  prevPinchDist = 0;
  prevPinchCenter = null;
  singleStartPos = null;
  singleLastPos = null;
  singleDragTotal = 0;
  panVelX = 0;
  panVelY = 0;
  panLastMoveTs = 0;
  activeStrokePointerId = null;
  activePenPointerId = null;
  state.zoomBox = null;
  state.selectionBox = null;
  canvasCursorHover = "";
  syncCanvasCursorState();
}

function getTouchPointers() {
  const touches = [];
  for (const [id, info] of activePointers.entries()) {
    if (info.type === "touch") touches.push({ id, ...info });
  }
  return touches;
}

function readEventPressure(evt) {
  if (!evt || evt.pointerType !== "pen") return -1;
  const p = Number(evt.pressure);
  if (!Number.isFinite(p) || p <= 0) return -1;
  if (!state.stylusDetected) state.stylusDetected = true;
  return Math.max(0.05, Math.min(1, p));
}

function appendDraftSample(clientX, clientY, pressure = -1) {
  state.hasUserMovedCamera = true;
  const rawPt = screenToWorld(clientX, clientY);
  const snappedPts =
    activeGuideSnap && state.activeGuide
      ? projectDraftingGuidePoints(state.activeGuide, activeGuideSnap, rawPt)
      : [rawPt];
  let added = false;
  for (const pt of snappedPts) {
    if (typeof pressure === "number" && pressure >= 0) pt.p = pressure;
    const prev = state.draftPoints[state.draftPoints.length - 1];
    if (!prev || Math.hypot(pt.x - prev.x, pt.y - prev.y) >= 1.2) {
      state.draftPoints.push(pt);
      added = true;
    }
  }
  return added;
}

// Prevent iOS/iPadOS/Android default scroll, pinch-zoom, and Apple Pencil Scribble from hijacking canvas gestures
for (const evtName of ["touchstart", "touchmove"]) {
  canvas.addEventListener(
    evtName,
    (e) => {
      e.preventDefault();
    },
    { passive: false }
  );
  minimapCanvas.addEventListener(
    evtName,
    (e) => {
      e.preventDefault();
    },
    { passive: false }
  );
}
canvas.addEventListener("contextmenu", (e) => e.preventDefault());

if (window.PointerEvent) {
  canvas.addEventListener("pointerdown", (e) => {
    const pType = e.pointerType || "mouse";
    // Ignore non-primary mouse buttons (right/middle click), while always allowing touch & pen input
    if (pType === "mouse" && e.button !== 0) return;
    e.preventDefault();
    cancelCameraGlide();

    try {
      canvas.setPointerCapture(e.pointerId);
    } catch {
      // Some touch/stylus browsers throw if pointer capture is unsupported for this pointer
    }

    // Palm rejection: if a stylus/pen is actively drawing, ignore incidental palm touches
    if (pType === "touch" && activePenPointerId !== null && drawingActive) {
      releaseCanvasPointerCaptureSafe(e.pointerId);
      return;
    }

    // If a pen lands while accidental touch contacts are resting on the screen, give the pen priority
    if (pType === "pen") {
      for (const [id, info] of activePointers.entries()) {
        if (info.type === "touch") {
          releaseCanvasPointerCaptureSafe(id);
          activePointers.delete(id);
        }
      }
      activePenPointerId = e.pointerId;
      multiTouchActive = false;
    }

    // Clean up any stale mouse pointer before tracking a fresh primary pointer
    if (pType === "mouse") {
      for (const id of activePointers.keys()) {
        releaseCanvasPointerCaptureSafe(id);
      }
      activePointers.clear();
    }

    activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY, type: pType });

    const touchPts = getTouchPointers();
    const withinMultiTouchGuard =
      activePointers.size >= 2 &&
      (Boolean(pendingTouchStroke) || (drawingActive && performance.now() - strokePointerDownTs <= MULTI_TOUCH_GUARD_MS));
    if (activePenPointerId === null && (touchPts.length >= 2 || withinMultiTouchGuard)) {
      multiTouchActive = true;
      cancelNascentStroke();
      state.zoomBox = null;
      state.selectionBox = null;
      const pinchPts = touchPts.length >= 2 ? touchPts : Array.from(activePointers.values());
      if (pinchPts.length >= 2) {
        prevPinchDist = Math.hypot(pinchPts[1].x - pinchPts[0].x, pinchPts[1].y - pinchPts[0].y);
        prevPinchCenter = {
          x: (pinchPts[0].x + pinchPts[1].x) * 0.5,
          y: (pinchPts[0].y + pinchPts[1].y) * 0.5
        };
      }
      renderCanvas();
      return;
    }

    multiTouchActive = false;
    singleStartPos = { x: e.clientX, y: e.clientY };
    singleLastPos = { x: e.clientX, y: e.clientY };
    singleDragTotal = 0;
    panVelX = 0;
    panVelY = 0;
    panLastMoveTs = performance.now();

    // Check direct-manipulation stencil & drafting guide handles before starting draw or pan
    const hitHandle = hitTestActiveStencilHandle(e.clientX, e.clientY);
    if (hitHandle) {
      activeStencilHandle = hitHandle;
      activeStrokePointerId = e.pointerId;
      canvasCursorHover = "";
      syncCanvasCursorState();
      syncBrushCursorRing();
      return;
    }
    const hitGuideHandle = hitTestActiveGuideHandle(e.clientX, e.clientY);
    if (hitGuideHandle) {
      activeGuideHandle = hitGuideHandle;
      activeStrokePointerId = e.pointerId;
      canvasCursorHover = "";
      syncCanvasCursorState();
      syncBrushCursorRing();
      return;
    }

    const effectiveMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
    if (effectiveMode === "draw") {
      if (isRestoringSession()) {
        activePointers.delete(e.pointerId);
        if (activePenPointerId === e.pointerId) activePenPointerId = null;
        releaseCanvasPointerCaptureSafe(e.pointerId);
        showNotice("Restoring your studio — ready in a moment…");
        return;
      }
      if (state.user && state.cloudProfile && !state.cloudProfile.guidelinesAccepted) {
        activePointers.delete(e.pointerId);
        if (activePenPointerId === e.pointerId) activePenPointerId = null;
        releaseCanvasPointerCaptureSafe(e.pointerId);
        openModal("guidelines");
        return;
      }
      if (!isInPrivateStudio() && strokesRemaining() <= 0) {
        activePointers.delete(e.pointerId);
        if (activePenPointerId === e.pointerId) activePenPointerId = null;
        releaseCanvasPointerCaptureSafe(e.pointerId);
        const maxHr = maxStrokesPerHour();
        showNotice(`Hourly limit reached (${maxHr}/${maxHr}). Resets in ${formatCountdown(secondsUntilNextHour())}.`);
        return;
      }
      const rawStart = screenToWorld(e.clientX, e.clientY);
      const frontier = checkStrokeFrontier(rawStart.x, rawStart.y);
      if (!frontier.allowed) {
        activePointers.delete(e.pointerId);
        if (activePenPointerId === e.pointerId) activePenPointerId = null;
        releaseCanvasPointerCaptureSafe(e.pointerId);
        showFrontierBlockedToast(frontier.nearest);
        return;
      }
      strokePointerDownTs = performance.now();
      activeStrokePointerId = e.pointerId;
      activeGuideSnap = !state.wallGazer && state.activeGuide
        ? beginDraftingGuideSnap(state.activeGuide, rawStart, state.camera)
        : null;
      const startWorld = activeGuideSnap ? { x: activeGuideSnap.point.x, y: activeGuideSnap.point.y } : rawStart;
      const startP = readEventPressure(e);
      if (startP >= 0) startWorld.p = startP;

      if (pType === "touch") {
        // 60ms multi-touch gesture guard: buffer nascent touch stroke so two-finger pan/pinch cancels cleanly
        if (pendingTouchStroke?.timer) clearTimeout(pendingTouchStroke.timer);
        const pending = {
          pointerId: e.pointerId,
          startTs: strokePointerDownTs,
          clientX: e.clientX,
          clientY: e.clientY,
          startWorld,
          samples: [],
          timer: null
        };
        pending.timer = setTimeout(() => {
          if (pendingTouchStroke === pending && !multiTouchActive && activePointers.size < 2) {
            promotePendingTouchStroke();
          }
        }, MULTI_TOUCH_GUARD_MS);
        pendingTouchStroke = pending;
      } else {
        state.inspectedArtist = null;
        state.inspectedStroke = null;
        state.selectedArea = null;
        drawingActive = true;
        state.draftSeed = Math.floor(1 + Math.random() * 99999999);
        state.draftPoints = [startWorld];
        startSprayHoldDwell(startWorld);
        hudFade.beginStroke(e.clientX, e.clientY);
        studioAudio.beginStroke(state.selectedTool?.id, e.clientX, e.clientY, viewW, state.strokeWidth);
        syncCanvasCursorState();
        scheduleRender({ hud: true, minimap: false });
      }
    } else if (effectiveMode === "zoom") {
      activeStrokePointerId = e.pointerId;
      state.zoomBox = { x0: e.clientX, y0: e.clientY, x1: e.clientX, y1: e.clientY };
      syncCanvasCursorState();
    } else if (effectiveMode === "select") {
      activeStrokePointerId = e.pointerId;
      state.selectionBox = { x0: e.clientX, y0: e.clientY, x1: e.clientX, y1: e.clientY };
      syncCanvasCursorState();
    } else {
      activeStrokePointerId = e.pointerId;
      canvasCursorHover = "";
      syncCanvasCursorState();
    }
  });

  canvas.addEventListener("pointerenter", (e) => {
    updateCanvasHoverOnMove(e);
    updateBrushCursorHover(e);
  });

  canvas.addEventListener("pointerleave", () => {
    clearCanvasCursorHover();
    hideBrushCursor();
  });

  canvas.addEventListener("pointermove", (e) => {
    if (!activePointers.has(e.pointerId)) {
      updateCanvasHoverOnMove(e);
      updateBrushCursorHover(e);
      if (!e.pointerType || e.pointerType === "mouse" || e.pointerType === "pen") {
        courtyardDelights.onPointerHover(e.clientX, e.clientY, {
          isSprayTool: Boolean(state.selectedTool?.isSprayTool && state.mode === "draw" && !state.wallGazer),
          isDrawing: drawingActive,
          isPanning: false,
          hasModal: Boolean(state.activeModal),
          animationsEnabled: perfSettings().animationsEnabled !== false
        });
      }
      return;
    }
    updateBrushCursorHover(e);
    e.preventDefault();
    const prevInfo = activePointers.get(e.pointerId);
    activePointers.set(e.pointerId, { x: e.clientX, y: e.clientY, type: prevInfo?.type || e.pointerType || "mouse" });

    const touchPts = getTouchPointers();
    if (activePenPointerId === null && touchPts.length >= 2) {
      stopSprayHoldDwell();
      activeStencilHandle = null;
      activeGuideHandle = null;
      activeGuideSnap = null;
      const dist = Math.hypot(touchPts[1].x - touchPts[0].x, touchPts[1].y - touchPts[0].y);
      const center = {
        x: (touchPts[0].x + touchPts[1].x) * 0.5,
        y: (touchPts[0].y + touchPts[1].y) * 0.5
      };
      if (prevPinchDist > 5 && dist > 5) {
        zoomAround(dist / prevPinchDist, center.x - viewW * 0.5, center.y - viewH * 0.5);
      }
      if (prevPinchCenter) {
        panBy(center.x - prevPinchCenter.x, center.y - prevPinchCenter.y);
      }
      prevPinchDist = dist;
      prevPinchCenter = center;
      return;
    }

    if (multiTouchActive || !singleLastPos) return;
    if (activeStrokePointerId !== null && e.pointerId !== activeStrokePointerId) return;

    const dx = e.clientX - singleLastPos.x;
    const dy = e.clientY - singleLastPos.y;
    singleLastPos = { x: e.clientX, y: e.clientY };
    singleDragTotal += Math.hypot(dx, dy);

    if (activeStencilHandle && state.activeStencil) {
      const st = state.activeStencil;
      const scx = viewW * 0.5 + (st.cx - state.camera.centerX) * state.camera.zoom;
      const scy = viewH * 0.5 + (st.cy - state.camera.centerY) * state.camera.zoom;
      if (activeStencilHandle === "move") {
        state.activeStencil = sanitizeStencil({
          ...st,
          cx: st.cx + dx / state.camera.zoom,
          cy: st.cy + dy / state.camera.zoom
        });
      } else if (activeStencilHandle === "rotate") {
        const angleDeg = ((Math.atan2(e.clientY - scy, e.clientX - scx) + Math.PI * 0.5) * 180) / Math.PI;
        state.activeStencil = sanitizeStencil({ ...st, rotation: angleDeg });
      } else if (activeStencilHandle === "resize") {
        const distPx = Math.hypot(e.clientX - scx, e.clientY - scy);
        const nextRadius = Math.max(28, Math.min(560, distPx / (state.camera.zoom * 1.42 * 1.414)));
        state.activeStencil = sanitizeStencil({ ...st, size: nextRadius });
      }
      scheduleRender({ hud: false, minimap: false });
      return;
    }

    if (activeGuideHandle && state.activeGuide) {
      const g = state.activeGuide;
      const scx = viewW * 0.5 + (g.cx - state.camera.centerX) * state.camera.zoom;
      const scy = viewH * 0.5 + (g.cy - state.camera.centerY) * state.camera.zoom;
      if (activeGuideHandle === "move") {
        state.activeGuide = sanitizeDraftingGuide({
          ...g,
          cx: g.cx + dx / state.camera.zoom,
          cy: g.cy + dy / state.camera.zoom
        });
      } else if (activeGuideHandle === "rotate") {
        const rawAngleDeg = ((Math.atan2(e.clientY - scy, e.clientX - scx) + Math.PI * 0.5) * 180) / Math.PI;
        const nextAngle = snapAngleWithMagnet(rawAngleDeg);
        state.activeGuide = sanitizeDraftingGuide({ ...g, rotation: nextAngle });
        courtyardDelights.onGuideRotate(nextAngle, e.clientX, viewW);
      } else if (activeGuideHandle === "resize") {
        const distWorld = Math.hypot(e.clientX - scx, e.clientY - scy) / Math.max(0.05, state.camera.zoom);
        if (g.type === "compass") {
          const armDeg = (Math.atan2(e.clientY - scy, e.clientX - scx) * 180) / Math.PI;
          state.activeGuide = sanitizeDraftingGuide({ ...g, size: distWorld, rotation: armDeg });
          courtyardDelights.onGuideRotate(armDeg, e.clientX, viewW);
        } else {
          state.activeGuide = sanitizeDraftingGuide({ ...g, size: distWorld });
        }
      }
      scheduleRender({ hud: false, minimap: false });
      return;
    }

    const effectiveMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
    if (effectiveMode === "draw" && pendingTouchStroke && e.pointerId === pendingTouchStroke.pointerId) {
      const events = typeof e.getCoalescedEvents === "function" ? e.getCoalescedEvents() : null;
      if (events && events.length > 0) {
        for (const ce of events) {
          if (Number.isFinite(ce.clientX) && Number.isFinite(ce.clientY)) {
            pendingTouchStroke.samples.push({ clientX: ce.clientX, clientY: ce.clientY, pressure: readEventPressure(ce) });
          }
        }
      }
      pendingTouchStroke.samples.push({ clientX: e.clientX, clientY: e.clientY, pressure: readEventPressure(e) });
      if (performance.now() - pendingTouchStroke.startTs >= MULTI_TOUCH_GUARD_MS) {
        promotePendingTouchStroke();
      }
      return;
    }
    if (effectiveMode === "draw" && drawingActive) {
      const events = typeof e.getCoalescedEvents === "function" ? e.getCoalescedEvents() : null;
      let added = false;
      if (events && events.length > 0) {
        for (const ce of events) {
          if (Number.isFinite(ce.clientX) && Number.isFinite(ce.clientY)) {
            const cp = readEventPressure(ce);
            if (appendDraftSample(ce.clientX, ce.clientY, cp)) added = true;
          }
        }
      }
      if (appendDraftSample(e.clientX, e.clientY, readEventPressure(e))) added = true;
      hudFade.updatePointer(e.clientX, e.clientY);
      studioAudio.updateStroke(e.clientX, e.clientY, viewW);
      if (state.selectedTool?.isSprayTool) {
        sprayHoldAnchor = screenToWorld(e.clientX, e.clientY);
      }
      if (added) {
        if (pendingInputLatencyStartMs === 0) pendingInputLatencyStartMs = performance.now();
        scheduleRender({ hud: false, minimap: false });
      }
    } else if (effectiveMode === "pan") {
      const nowTs = performance.now();
      const dt = Math.max(0.004, (nowTs - panLastMoveTs) / 1000);
      if (dt < 0.12) {
        const instVx = dx / dt;
        const instVy = dy / dt;
        panVelX = panVelX * 0.45 + instVx * 0.55;
        panVelY = panVelY * 0.45 + instVy * 0.55;
      } else {
        panVelX = 0;
        panVelY = 0;
      }
      panLastMoveTs = nowTs;
      panBy(dx, dy);
    } else if (effectiveMode === "select" && state.selectionBox) {
      state.selectionBox.x1 = e.clientX;
      state.selectionBox.y1 = e.clientY;
      syncCanvasCursorState();
      scheduleRender({ hud: false, minimap: false });
    } else if (effectiveMode === "zoom" && state.zoomBox) {
      state.zoomBox.x1 = e.clientX;
      state.zoomBox.y1 = e.clientY;
      syncCanvasCursorState();
      scheduleRender({ hud: false, minimap: false });
    }
  });

  function handlePointerUp(e) {
    releaseCanvasPointerCaptureSafe(e.pointerId);
    if (!activePointers.has(e.pointerId)) return;
    activePointers.delete(e.pointerId);

    const wasStrokePointer = e.pointerId === activeStrokePointerId;
    if (e.pointerId === activePenPointerId) {
      activePenPointerId = null;
    }

    if (activePointers.size > 0 && !wasStrokePointer) {
      const remainingTouches = getTouchPointers();
      if (remainingTouches.length === 1) {
        prevPinchDist = 0;
        prevPinchCenter = null;
      }
      return;
    }

    stopSprayHoldDwell();
    if (activeStencilHandle && wasStrokePointer) {
      activeStencilHandle = null;
      activeStrokePointerId = null;
      syncCanvasCursorState();
      updateCanvasHoverOnMove(e);
      syncBrushCursorRing();
      renderCanvas();
      return;
    }
    if (activeGuideHandle && wasStrokePointer) {
      activeGuideHandle = null;
      activeStrokePointerId = null;
      courtyardDelights.resetGuideRatchet();
      syncCanvasCursorState();
      updateCanvasHoverOnMove(e);
      syncBrushCursorRing();
      renderCanvas();
      renderHUD();
      return;
    }

    const effectiveMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
    const isCanceledPointer = e.type === "pointercancel";
    if (isCanceledPointer && wasStrokePointer && (drawingActive || pendingTouchStroke)) {
      cancelNascentStroke();
    } else if (!multiTouchActive) {
      if (effectiveMode === "draw" && pendingTouchStroke && wasStrokePointer) {
        if (e.type === "pointerup" && activePointers.size === 0 && promotePendingTouchStroke()) {
          drawingActive = false;
          activeStrokePointerId = null;
          activeGuideSnap = null;
          strokePointerDownTs = 0;
          finishDraftStroke();
        } else {
          cancelNascentStroke();
        }
      } else if (effectiveMode === "draw" && drawingActive && wasStrokePointer) {
        drawingActive = false;
        activeStrokePointerId = null;
        activeGuideSnap = null;
        strokePointerDownTs = 0;
        finishDraftStroke();
      } else if (effectiveMode === "zoom" && state.zoomBox && wasStrokePointer) {
        const box = state.zoomBox;
        state.zoomBox = null;
        activeStrokePointerId = null;
        if (Math.abs(box.x1 - box.x0) < 18 && Math.abs(box.y1 - box.y0) < 18) {
          zoomAround(1.75, box.x0 - viewW * 0.5, box.y0 - viewH * 0.5);
        } else {
          const a = screenToWorld(Math.min(box.x0, box.x1), Math.min(box.y0, box.y1));
          const b = screenToWorld(Math.max(box.x0, box.x1), Math.max(box.y0, box.y1));
          zoomToWorldRect(a.x, a.y, b.x, b.y);
        }
      } else if (effectiveMode === "select" && state.selectionBox && wasStrokePointer) {
        const box = state.selectionBox;
        state.selectionBox = null;
        activeStrokePointerId = null;
        if (Math.abs(box.x1 - box.x0) < 14 && Math.abs(box.y1 - box.y0) < 14) {
          inspectCanvasAt(box.x0, box.y0);
        } else {
          const a = screenToWorld(Math.min(box.x0, box.x1), Math.min(box.y0, box.y1));
          const b = screenToWorld(Math.max(box.x0, box.x1), Math.max(box.y0, box.y1));
          selectAreaRect(a.x, a.y, b.x, b.y);
        }
      } else if (effectiveMode === "pan" && wasStrokePointer) {
        if (state.wallGazer && singleDragTotal < 12 && singleStartPos) {
          if (state.gazerHudHidden) {
            handleGazerHiddenTap(singleStartPos.x, singleStartPos.y);
          } else {
            // Tap-to-inspect drawing artist in Wall Gazer mode
            inspectCanvasAt(singleStartPos.x, singleStartPos.y);
          }
        } else if (
          e.type === "pointerup" &&
          singleDragTotal >= 12 &&
          performance.now() - panLastMoveTs < 90
        ) {
          startPanInertia(panVelX, panVelY);
        }
      }
    }

    if (activePointers.size === 0) {
      multiTouchActive = false;
      prevPinchDist = 0;
      prevPinchCenter = null;
      singleStartPos = null;
      singleLastPos = null;
      activeStrokePointerId = null;
      syncCanvasCursorState();
      if (!isCanceledPointer) {
        updateCanvasHoverOnMove(e);
      } else {
        clearCanvasCursorHover();
      }
      if ((state.activeGuide || state.activeStencil) && panInertiaRaf === null) {
        scheduleRender({ hud: false, minimap: false });
      }
    }
  }

  canvas.addEventListener("pointerup", handlePointerUp);
  canvas.addEventListener("pointercancel", handlePointerUp);
  canvas.addEventListener("lostpointercapture", handlePointerUp);
  window.addEventListener("pointerup", handlePointerUp);
  window.addEventListener("pointercancel", handlePointerUp);
  window.addEventListener("blur", resetAllCanvasPointers);
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) resetAllCanvasPointers();
  });
} else {
  // Fallback Touch Events for legacy browsers/webviews without PointerEvent support
  canvas.addEventListener(
    "touchstart",
    (e) => {
      cancelCameraGlide();
      if (e.touches.length >= 2) {
        multiTouchActive = true;
        cancelNascentStroke();
        state.zoomBox = null;
        state.selectionBox = null;
        const t0 = e.touches[0], t1 = e.touches[1];
        prevPinchDist = Math.hypot(t1.clientX - t0.clientX, t1.clientY - t0.clientY);
        prevPinchCenter = { x: (t0.clientX + t1.clientX) * 0.5, y: (t0.clientY + t1.clientY) * 0.5 };
        renderCanvas();
        return;
      }
      const t = e.touches[0];
      if (!t) return;
      multiTouchActive = false;
      singleStartPos = { x: t.clientX, y: t.clientY };
      singleLastPos = { x: t.clientX, y: t.clientY };
      singleDragTotal = 0;
      panVelX = 0;
      panVelY = 0;
      panLastMoveTs = performance.now();
      const effectiveMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
      if (effectiveMode === "draw") {
        if (isRestoringSession()) {
          showNotice("Restoring your studio — ready in a moment…");
          return;
        }
        if (state.user && state.cloudProfile && !state.cloudProfile.guidelinesAccepted) {
          openModal("guidelines");
          return;
        }
        if (!isInPrivateStudio() && strokesRemaining() <= 0) {
          const maxHr = maxStrokesPerHour();
          showNotice(`Hourly limit reached (${maxHr}/${maxHr}). Resets in ${formatCountdown(secondsUntilNextHour())}.`);
          return;
        }
        const touchWorld = screenToWorld(t.clientX, t.clientY);
        const frontier = checkStrokeFrontier(touchWorld.x, touchWorld.y);
        if (!frontier.allowed) {
          showFrontierBlockedToast(frontier.nearest);
          return;
        }
        strokePointerDownTs = performance.now();
        if (pendingTouchStroke?.timer) clearTimeout(pendingTouchStroke.timer);
        const pending = {
          pointerId: t.identifier ?? 0,
          startTs: strokePointerDownTs,
          clientX: t.clientX,
          clientY: t.clientY,
          startWorld: touchWorld,
          samples: [],
          timer: null
        };
        pending.timer = setTimeout(() => {
          if (pendingTouchStroke === pending && !multiTouchActive) {
            promotePendingTouchStroke();
          }
        }, MULTI_TOUCH_GUARD_MS);
        pendingTouchStroke = pending;
      } else if (effectiveMode === "zoom") {
        state.zoomBox = { x0: t.clientX, y0: t.clientY, x1: t.clientX, y1: t.clientY };
      } else if (effectiveMode === "select") {
        state.selectionBox = { x0: t.clientX, y0: t.clientY, x1: t.clientX, y1: t.clientY };
      }
    },
    { passive: false }
  );

  canvas.addEventListener(
    "touchmove",
    (e) => {
      if (e.touches.length >= 2) {
        const t0 = e.touches[0], t1 = e.touches[1];
        const dist = Math.hypot(t1.clientX - t0.clientX, t1.clientY - t0.clientY);
        const center = { x: (t0.clientX + t1.clientX) * 0.5, y: (t0.clientY + t1.clientY) * 0.5 };
        if (prevPinchDist > 5 && dist > 5) {
          zoomAround(dist / prevPinchDist, center.x - viewW * 0.5, center.y - viewH * 0.5);
        }
        if (prevPinchCenter) {
          panBy(center.x - prevPinchCenter.x, center.y - prevPinchCenter.y);
        }
        prevPinchDist = dist;
        prevPinchCenter = center;
        return;
      }
      const t = e.touches[0];
      if (!t || multiTouchActive || !singleLastPos) return;
      const dx = t.clientX - singleLastPos.x;
      const dy = t.clientY - singleLastPos.y;
      singleLastPos = { x: t.clientX, y: t.clientY };
      singleDragTotal += Math.hypot(dx, dy);
      const effectiveMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
      if (effectiveMode === "draw" && pendingTouchStroke) {
        pendingTouchStroke.samples.push({ clientX: t.clientX, clientY: t.clientY, pressure: -1 });
        if (performance.now() - pendingTouchStroke.startTs >= MULTI_TOUCH_GUARD_MS) {
          promotePendingTouchStroke();
        }
      } else if (effectiveMode === "draw" && drawingActive) {
        hudFade.updatePointer(t.clientX, t.clientY);
        studioAudio.updateStroke(t.clientX, t.clientY, viewW);
        if (appendDraftSample(t.clientX, t.clientY)) scheduleRender({ hud: false, minimap: false });
      } else if (effectiveMode === "pan") {
        const nowTs = performance.now();
        const dt = Math.max(0.004, (nowTs - panLastMoveTs) / 1000);
        if (dt < 0.12) {
          panVelX = panVelX * 0.45 + (dx / dt) * 0.55;
          panVelY = panVelY * 0.45 + (dy / dt) * 0.55;
        } else {
          panVelX = 0;
          panVelY = 0;
        }
        panLastMoveTs = nowTs;
        panBy(dx, dy);
      } else if (effectiveMode === "select" && state.selectionBox) {
        state.selectionBox.x1 = t.clientX;
        state.selectionBox.y1 = t.clientY;
        scheduleRender({ hud: false, minimap: false });
      } else if (effectiveMode === "zoom" && state.zoomBox) {
        state.zoomBox.x1 = t.clientX;
        state.zoomBox.y1 = t.clientY;
        scheduleRender({ hud: false, minimap: false });
      }
    },
    { passive: false }
  );

  const handleTouchEnd = (e) => {
    if (e.touches.length > 0) return;
    const effectiveMode = (state.wallGazer || isCurrentSpaceReadOnly()) && state.mode === "draw" ? "pan" : state.mode;
    if (e.type === "touchcancel" && (drawingActive || pendingTouchStroke)) {
      cancelNascentStroke();
    } else if (!multiTouchActive) {
      if (effectiveMode === "draw" && pendingTouchStroke) {
        if (e.type === "touchend" && promotePendingTouchStroke()) {
          drawingActive = false;
          strokePointerDownTs = 0;
          finishDraftStroke();
        } else {
          cancelNascentStroke();
        }
      } else if (effectiveMode === "draw" && drawingActive) {
        drawingActive = false;
        strokePointerDownTs = 0;
        finishDraftStroke();
      } else if (effectiveMode === "zoom" && state.zoomBox) {
        const box = state.zoomBox;
        state.zoomBox = null;
        if (Math.abs(box.x1 - box.x0) < 18 && Math.abs(box.y1 - box.y0) < 18) {
          zoomAround(1.75, box.x0 - viewW * 0.5, box.y0 - viewH * 0.5);
        } else {
          const a = screenToWorld(Math.min(box.x0, box.x1), Math.min(box.y0, box.y1));
          const b = screenToWorld(Math.max(box.x0, box.x1), Math.max(box.y0, box.y1));
          zoomToWorldRect(a.x, a.y, b.x, b.y);
        }
      } else if (effectiveMode === "select" && state.selectionBox) {
        const box = state.selectionBox;
        state.selectionBox = null;
        if (Math.abs(box.x1 - box.x0) < 14 && Math.abs(box.y1 - box.y0) < 14) {
          inspectCanvasAt(box.x0, box.y0);
        } else {
          const a = screenToWorld(Math.min(box.x0, box.x1), Math.min(box.y0, box.y1));
          const b = screenToWorld(Math.max(box.x0, box.x1), Math.max(box.y0, box.y1));
          selectAreaRect(a.x, a.y, b.x, b.y);
        }
      } else if (effectiveMode === "pan") {
        if (state.wallGazer && singleDragTotal < 12 && singleStartPos) {
          if (state.gazerHudHidden) {
            handleGazerHiddenTap(singleStartPos.x, singleStartPos.y);
          } else {
            inspectCanvasAt(singleStartPos.x, singleStartPos.y);
          }
        } else if (
          e.type === "touchend" &&
          singleDragTotal >= 12 &&
          performance.now() - panLastMoveTs < 90
        ) {
          startPanInertia(panVelX, panVelY);
        }
      }
    }
    multiTouchActive = false;
    prevPinchDist = 0;
    prevPinchCenter = null;
    singleStartPos = null;
    singleLastPos = null;
  };
  canvas.addEventListener("touchend", handleTouchEnd);
  canvas.addEventListener("touchcancel", handleTouchEnd);
}

function clearCanvasSelection() {
  state.selectionBox = null;
  state.selectedArea = null;
  state.inspectedArtist = null;
  state.inspectedStroke = null;
}

function applySelectedStrokesArea(minX, minY, maxX, maxY, hits) {
  if (!hits || hits.length === 0) {
    clearCanvasSelection();
    showNotice("No drawings in selected area.");
    renderCanvas();
    renderHUD();
    return;
  }

  const byUser = new Map();
  for (const s of hits) {
    const uid = s.userId || "unknown";
    if (!byUser.has(uid)) {
      byUser.set(uid, {
        userId: uid,
        authorName: sanitizeCustomArtistName(s.authorName, "Wall Artist"),
        strokes: []
      });
    }
    byUser.get(uid).strokes.push(s);
  }
  const artists = Array.from(byUser.values()).sort((a, b) => b.strokes.length - a.strokes.length);
  const strokeIds = new Set(hits.map((s) => s.id));
  state.selectedArea = {
    minX: Math.min(minX, maxX),
    minY: Math.min(minY, maxY),
    maxX: Math.max(minX, maxX),
    maxY: Math.max(minY, maxY),
    strokes: hits,
    strokeIds,
    artists
  };

  if (artists.length === 1) {
    const only = artists[0];
    const latest = only.strokes[only.strokes.length - 1];
    const myId = state.user ? state.user.uid : localStore.deviceId;
    state.inspectedIsSelf = only.userId === myId;
    state.inspectedToolName = toolById(latest.toolId).displayName;
    state.inspectedStroke = latest;
    state.inspectedArtist = {
      userId: only.userId,
      authorName: only.authorName,
      latestStrokeId: latest.id,
      latestChunkId: latest.chunkId,
      strokeCount: only.strokes.length,
      previewStrokes: only.strokes.slice(-80),
      focusCenterX: (minX + maxX) * 0.5,
      focusCenterY: (minY + maxY) * 0.5
    };
    if (!isInPrivateStudio() && !state.inspectedIsSelf) {
      ensureStrokeAdmireLoaded(latest);
    }
  } else {
    state.inspectedArtist = null;
    state.inspectedStroke = null;
    state.inspectedIsSelf = false;
    state.inspectedToolName = "";
  }
  renderCanvas();
  renderHUD();
}

function selectAreaRect(minX, minY, maxX, maxY) {
  const strokes = activeStrokes();
  const hits = findStrokesInRect(strokes, minX, minY, maxX, maxY, getSpatialIndex(strokes));
  applySelectedStrokesArea(minX, minY, maxX, maxY, hits);
}

function inspectCanvasAt(screenX, screenY) {
  state.selectedArea = null;
  const wPt = screenToWorld(screenX, screenY);
  const strokes = activeStrokes();
  const hit = findNearestStroke(
    strokes,
    wPt.x,
    wPt.y,
    Math.max(8, Math.min(85, 26 / state.camera.zoom)),
    getSpatialIndex(strokes)
  );
  if (!hit) {
    state.inspectedArtist = null;
    state.inspectedStroke = null;
  } else {
    const artistStrokes = strokes.filter((s) => s.userId === hit.userId);
    const myId = state.user ? state.user.uid : localStore.deviceId;
    state.inspectedIsSelf = hit.userId === myId;
    state.inspectedToolName = toolById(hit.toolId).displayName;
    state.inspectedStroke = hit;
    state.inspectedArtist = {
      userId: hit.userId,
      authorName: sanitizeCustomArtistName(hit.authorName, "Wall Artist"),
      latestStrokeId: hit.id,
      latestChunkId: hit.chunkId,
      strokeCount: artistStrokes.length,
      previewStrokes: artistStrokes.slice(-80),
      focusCenterX: (hit.minX + hit.maxX) * 0.5,
      focusCenterY: (hit.minY + hit.maxY) * 0.5
    };
    if (!isInPrivateStudio() && !state.inspectedIsSelf) {
      ensureStrokeAdmireLoaded(hit);
    }
  }
  renderCanvas();
  renderHUD();
}

canvas.addEventListener(
  "wheel",
  (e) => {
    // Safeguard: apply wheel controls only when pointer is directly over the canvas and no modal is open
    if (e.target !== canvas || state.activeModal) return;
    e.preventDefault();

    // Safeguard: never mutate brush settings or camera mid-stroke or while dragging a guide/stencil
    if (drawingActive || pendingTouchStroke || activeStencilHandle || activeGuideHandle) return;

    updateBrushCursorHover(e);

    const isSpaceTempPan = spaceReturnMode !== null;
    const isReadOnly = isCurrentSpaceReadOnly();
    const effectiveMode = state.wallGazer
      ? "gazer"
      : isReadOnly && state.mode === "draw"
        ? "pan"
        : state.mode;

    const action = wheelGestureController.resolve(e, {
      effectiveMode,
      isSpaceTempPan,
      viewportHeight: viewH || window.innerHeight
    });

    if (action.action === "brushSize") {
      const nextW = stepBrushSizeByNotches(
        state.strokeWidth,
        action.steps,
        state.selectedTool.minWidth,
        state.selectedTool.maxWidth
      );
      applyBrushWidth(nextW);
      pulseBrushCursorAdjustState();
      showBrushWheelHud(formatBrushSizeValue(state.strokeWidth), e.clientX, e.clientY, true);
    } else if (action.action === "brushOpacity") {
      const nextOp = computeOpacityStep(state.strokeOpacity, action.steps);
      applyBrushOpacity(nextOp);
      pulseBrushCursorAdjustState();
      showBrushWheelHud(formatOpacityValue(state.strokeOpacity), e.clientX, e.clientY, true);
    } else if (action.action === "zoom") {
      const rect = canvas.getBoundingClientRect();
      const focalX = (e.clientX - rect.left) - rect.width * 0.5;
      const focalY = (e.clientY - rect.top) - rect.height * 0.5;
      queueSmoothWheelZoom(action.factor, focalX, focalY);
    } else if (action.action === "pan") {
      cancelPanInertia();
      panBy(action.panDx, action.panDy);
    }
  },
  { passive: false }
);

// --- Interactive Zoomable & Pannable Minimap Navigation ---
const elMinimapZoomOut = document.getElementById("minimap-zoom-out");
const elMinimapZoomIn = document.getElementById("minimap-zoom-in");
const elMinimapZoomReset = document.getElementById("minimap-zoom-reset");
const elMinimapExpand = document.getElementById("minimap-expand");

function getCustomMinimapBounds() {
  const hw = minimapView.baseHalfW / Math.max(MINIMAP_ZOOM_MIN, minimapView.zoom);
  const hh = minimapView.baseHalfH / Math.max(MINIMAP_ZOOM_MIN, minimapView.zoom);
  // Always stay centered on the current viewport unless actively dragging inside the minimap
  const cx = minimapDrag.active ? minimapView.centerX : state.camera.centerX;
  const cy = minimapDrag.active ? minimapView.centerY : state.camera.centerY;
  if (!minimapDrag.active) {
    minimapView.centerX = cx;
    minimapView.centerY = cy;
  }
  return {
    minX: cx - hw,
    maxX: cx + hw,
    minY: cy - hh,
    maxY: cy + hh
  };
}

function getActiveMinimapBounds() {
  if (minimapDrag.active && minimapDrag.bounds) {
    return minimapDrag.bounds;
  }
  if (minimapView.custom) {
    return getCustomMinimapBounds();
  }
  return null;
}

function updateMinimapZoomBadge() {
  if (!elMinimapZoomReset) return;
  const isCustom = minimapView.custom;
  const z = minimapView.zoom;
  if (!isCustom) {
    elMinimapZoomReset.textContent = "Fit";
    elMinimapZoomReset.classList.remove("is-zoomed");
    elMinimapZoomReset.title = "Auto-fit entire wall (scroll or pinch to zoom)";
  } else {
    const label = Math.abs(z - 1) < 0.04 ? "1×" : z >= 10 ? `${Math.round(z)}×` : `${z.toFixed(1)}×`;
    elMinimapZoomReset.textContent = label;
    elMinimapZoomReset.classList.add("is-zoomed");
    elMinimapZoomReset.title = "Click to reset minimap to Fit";
  }
}

function initializeDefaultMinimapView(targetX = state.camera.centerX, targetY = state.camera.centerY) {
  const fit = computeMinimapFitBounds(activeStrokes(), state.camera, viewW, viewH);
  minimapView.baseHalfW = Math.max(300, fit.halfW);
  minimapView.baseHalfH = Math.max(200, fit.halfH);
  minimapView.centerX = Number.isFinite(targetX) ? targetX : state.camera.centerX;
  minimapView.centerY = Number.isFinite(targetY) ? targetY : state.camera.centerY;
  minimapView.zoom = MINIMAP_DEFAULT_ZOOM;
  minimapView.custom = true;
  minimapView.initialized = true;
}

function ensureCustomMinimapView() {
  if (minimapView.custom) return;
  const tf = state.minimapTransform;
  if (tf && Number.isFinite(tf.minX) && Number.isFinite(tf.maxX)) {
    minimapView.centerX = (tf.minX + tf.maxX) * 0.5;
    minimapView.centerY = (tf.minY + tf.maxY) * 0.5;
    minimapView.baseHalfW = Math.max(300, (tf.maxX - tf.minX) * 0.5);
    minimapView.baseHalfH = Math.max(200, (tf.maxY - tf.minY) * 0.5);
  } else {
    const fit = computeMinimapFitBounds(activeStrokes(), state.camera, viewW, viewH);
    minimapView.centerX = fit.centerX;
    minimapView.centerY = fit.centerY;
    minimapView.baseHalfW = fit.halfW;
    minimapView.baseHalfH = fit.halfH;
  }
  minimapView.zoom = 1;
  minimapView.custom = true;
  minimapView.initialized = true;
}

function resetMinimapView() {
  if (minimapView.custom) {
    // Switch from zoomed map back to full-wall Fit overview
    minimapView.custom = false;
    minimapView.zoom = 1;
  } else {
    // Switch from Fit back to default 14x centered on the active viewport
    initializeDefaultMinimapView(state.camera.centerX, state.camera.centerY);
  }
  updateMinimapZoomBadge();
  renderCanvas();
}

function minimapLocalToWorld(mx, my, tf = state.minimapTransform) {
  if (!tf || !tf.scale) return { wx: state.camera.centerX, wy: state.camera.centerY };
  return {
    wx: tf.minX + (mx - tf.offX) / tf.scale,
    wy: tf.minY + (my - tf.offY) / tf.scale
  };
}

function zoomMinimapAround(factor, localX, localY) {
  if (!state.showMinimap) return;
  ensureCustomMinimapView();
  const oldZoom = minimapView.zoom;
  const nextZoom = Math.max(MINIMAP_ZOOM_MIN, Math.min(MINIMAP_ZOOM_MAX, oldZoom * factor));
  if (Math.abs(nextZoom - oldZoom) < 0.0005) return;

  minimapView.zoom = nextZoom;
  // Always keep the minimap centered on the current viewport as you zoom in/out
  minimapView.centerX = state.camera.centerX;
  minimapView.centerY = state.camera.centerY;

  if (minimapDrag.active && minimapDrag.bounds) {
    minimapDrag.bounds = getCustomMinimapBounds();
  }
  updateMinimapZoomBadge();
  scheduleRender({ hud: false, minimap: true });
}

function hitTestMinimapViewport(mx, my, tf = state.minimapTransform) {
  if (!tf || !tf.vpRect) return false;
  const vp = tf.vpRect;
  const hitW = Math.max(vp.w + 10, 32);
  const hitH = Math.max(vp.h + 10, 32);
  return Math.abs(mx - vp.cx) <= hitW * 0.5 && Math.abs(my - vp.cy) <= hitH * 0.5;
}

function updateCameraFromMinimapPointer(mx, my) {
  const tf = minimapDrag.transform || state.minimapTransform;
  if (!tf || !tf.scale) return;
  const clampedX = Math.max(0, Math.min(tf.width || minimapCanvas.clientWidth || 200, mx));
  const clampedY = Math.max(0, Math.min(tf.height || minimapCanvas.clientHeight || 128, my));
  const { wx, wy } = minimapLocalToWorld(clampedX, clampedY, tf);
  state.camera.centerX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, wx + minimapDrag.grabOffsetWorldX));
  state.camera.centerY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, wy + minimapDrag.grabOffsetWorldY));
  renderCanvas();
  renderHUD();
}

function stopMinimapEdgePanLoop() {
  if (minimapDrag.edgePanRaf !== null) {
    cancelAnimationFrame(minimapDrag.edgePanRaf);
    minimapDrag.edgePanRaf = null;
  }
  minimapDrag.edgePanLastTs = 0;
}

function startMinimapEdgePanLoop() {
  if (minimapDrag.edgePanRaf !== null) return;
  minimapDrag.edgePanLastTs = performance.now();
  const step = (now) => {
    if (!minimapDrag.active || (minimapDrag.mode !== "drag-viewport" && minimapDrag.mode !== "scrub-viewport")) {
      stopMinimapEdgePanLoop();
      return;
    }
    const dt = Math.min(0.05, Math.max(0.008, (now - minimapDrag.edgePanLastTs) / 1000));
    minimapDrag.edgePanLastTs = now;

    const rect = minimapCanvas.getBoundingClientRect();
    const w = Math.max(120, rect.width || 200);
    const h = Math.max(90, rect.height || 128);
    const edgeMargin = 16;
    const mx = minimapDrag.lastMx;
    const my = minimapDrag.lastMy;

    let edgeX = 0;
    let edgeY = 0;
    if (mx < edgeMargin) edgeX = -Math.min(1.8, (edgeMargin - mx) / edgeMargin);
    else if (mx > w - edgeMargin) edgeX = Math.min(1.8, (mx - (w - edgeMargin)) / edgeMargin);
    if (my < edgeMargin) edgeY = -Math.min(1.8, (edgeMargin - my) / edgeMargin);
    else if (my > h - edgeMargin) edgeY = Math.min(1.8, (my - (h - edgeMargin)) / edgeMargin);

    if (edgeX !== 0 || edgeY !== 0) {
      ensureCustomMinimapView();
      const tf = state.minimapTransform || minimapDrag.transform;
      const scale = tf?.scale || 0.05;
      const pxPerSec = 125;
      const dWorldX = (edgeX * pxPerSec * dt) / Math.max(1e-5, scale);
      const dWorldY = (edgeY * pxPerSec * dt) / Math.max(1e-5, scale);

      minimapView.centerX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, minimapView.centerX + dWorldX));
      minimapView.centerY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, minimapView.centerY + dWorldY));
      minimapDrag.bounds = getCustomMinimapBounds();

      // Re-draw minimap first to obtain fresh transform, then sync camera to pointer
      renderCanvas();
      minimapDrag.transform = state.minimapTransform;
      updateCameraFromMinimapPointer(mx, my);
    }

    minimapDrag.edgePanRaf = requestAnimationFrame(step);
  };
  minimapDrag.edgePanRaf = requestAnimationFrame(step);
}

function endMinimapDrag(e) {
  if (e && minimapDrag.pointers.has(e.pointerId)) {
    minimapDrag.pointers.delete(e.pointerId);
  }
  if (!minimapDrag.active) return;

  // If finishing a 2-finger pinch with 1 finger left, cleanly finish the pinch without snapping camera
  if (minimapDrag.mode === "pinch") {
    if (minimapDrag.pointers.size >= 2) return;
    minimapDrag.active = false;
    minimapDrag.mode = null;
    minimapDrag.pointerId = null;
    minimapDrag.bounds = null;
    minimapDrag.transform = null;
    stopMinimapEdgePanLoop();
    minimapCanvas.classList.remove("dragging", "panning-map");
    renderCanvas();
    return;
  }

  if (e && minimapDrag.pointerId !== null && e.pointerId !== minimapDrag.pointerId) return;

  const finishedMode = minimapDrag.mode;
  const tapWx = minimapDrag.startWx;
  const tapWy = minimapDrag.startWy;
  const capturedId = minimapDrag.pointerId;

  minimapDrag.active = false;
  minimapDrag.mode = null;
  minimapDrag.pointerId = null;
  minimapDrag.bounds = null;
  minimapDrag.transform = null;
  minimapDrag.grabOffsetWorldX = 0;
  minimapDrag.grabOffsetWorldY = 0;
  stopMinimapEdgePanLoop();
  minimapCanvas.classList.remove("dragging", "panning-map");

  if (capturedId !== null && minimapCanvas.hasPointerCapture?.(capturedId)) {
    try { minimapCanvas.releasePointerCapture(capturedId); } catch {}
  }

  if (finishedMode === "pending-outside" && e && e.type !== "pointercancel") {
    // Crisp click/tap outside viewport -> smooth camera glide!
    glideCameraTo(
      Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, tapWx)),
      Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, tapWy)),
      state.camera.zoom,
      280
    );
    return;
  }

  if (finishedMode === "drag-viewport" || finishedMode === "scrub-viewport") {
    minimapView.centerX = state.camera.centerX;
    minimapView.centerY = state.camera.centerY;
    scheduleViewportSave();
  }
  renderCanvas();
  renderHUD();
}

minimapCanvas.addEventListener("contextmenu", (e) => {
  e.preventDefault();
});

minimapCanvas.addEventListener(
  "wheel",
  (e) => {
    if (!state.showMinimap) return;
    e.preventDefault();
    e.stopPropagation();
    const rect = minimapCanvas.getBoundingClientRect();
    const localX = e.clientX - rect.left;
    const localY = e.clientY - rect.top;
    const clamped = Math.max(-180, Math.min(180, e.deltaY));
    // Trackpad pinch sets ctrlKey=true with smaller deltaY; mouse wheel uses standard notches
    const sensitivity = e.ctrlKey ? 0.0095 : 0.0028;
    const factor = Math.exp(-clamped * sensitivity);
    zoomMinimapAround(factor, localX, localY);
  },
  { passive: false }
);

minimapCanvas.addEventListener("pointerdown", (e) => {
  if (!state.minimapTransform) return;
  const rect = minimapCanvas.getBoundingClientRect();
  const mx = e.clientX - rect.left;
  const my = e.clientY - rect.top;

  minimapDrag.pointers.set(e.pointerId, { x: mx, y: my });
  e.preventDefault();
  e.stopPropagation();

  // Transition cleanly into two-finger pinch-zoom + pan when a 2nd touch pointer lands
  if (minimapDrag.pointers.size >= 2) {
    stopMinimapEdgePanLoop();
    const pts = [...minimapDrag.pointers.values()];
    const midX = (pts[0].x + pts[1].x) * 0.5;
    const midY = (pts[0].y + pts[1].y) * 0.5;
    const dist = Math.max(10, Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y));
    ensureCustomMinimapView();
    minimapDrag.active = true;
    minimapDrag.mode = "pinch";
    minimapDrag.pointerId = null;
    minimapDrag.bounds = getCustomMinimapBounds();
    minimapDrag.pinchPrevMidX = midX;
    minimapDrag.pinchPrevMidY = midY;
    minimapDrag.pinchPrevDist = dist;
    minimapCanvas.classList.remove("dragging");
    minimapCanvas.classList.add("panning-map");
    try { minimapCanvas.setPointerCapture(e.pointerId); } catch {}
    renderCanvas();
    return;
  }

  const tf = state.minimapTransform;
  const { wx, wy } = minimapLocalToWorld(mx, my, tf);

  // Right-click, middle-click, or Shift/Alt+drag pans the minimap view independently
  const isMapPanTrigger =
    (e.pointerType === "mouse" && (e.button === 1 || e.button === 2)) ||
    (e.pointerType === "mouse" && e.button === 0 && (e.shiftKey || e.altKey));

  if (isMapPanTrigger) {
    ensureCustomMinimapView();
    minimapDrag.active = true;
    minimapDrag.mode = "pan-map";
    minimapDrag.pointerId = e.pointerId;
    minimapDrag.startMx = mx;
    minimapDrag.startMy = my;
    minimapDrag.lastMx = mx;
    minimapDrag.lastMy = my;
    minimapDrag.panStartCenterX = minimapView.centerX;
    minimapDrag.panStartCenterY = minimapView.centerY;
    minimapDrag.bounds = getCustomMinimapBounds();
    minimapDrag.transform = tf;
    minimapCanvas.classList.add("panning-map");
    try { minimapCanvas.setPointerCapture(e.pointerId); } catch {}
    renderCanvas();
    return;
  }

  if (e.pointerType === "mouse" && e.button !== 0) return;

  cancelCameraGlide();
  minimapDrag.active = true;
  minimapDrag.pointerId = e.pointerId;
  minimapDrag.bounds = { minX: tf.minX, maxX: tf.maxX, minY: tf.minY, maxY: tf.maxY };
  minimapDrag.transform = tf;
  minimapDrag.startMx = mx;
  minimapDrag.startMy = my;
  minimapDrag.lastMx = mx;
  minimapDrag.lastMy = my;
  minimapDrag.startWx = wx;
  minimapDrag.startWy = wy;

  if (hitTestMinimapViewport(mx, my, tf)) {
    // Zero-jump grab on the viewport frame!
    minimapDrag.mode = "drag-viewport";
    minimapDrag.grabOffsetWorldX = state.camera.centerX - wx;
    minimapDrag.grabOffsetWorldY = state.camera.centerY - wy;
    minimapCanvas.classList.add("dragging");
    startMinimapEdgePanLoop();
  } else {
    // Wait briefly for click vs drag (and allow seamless 2-finger pinch handoff)
    minimapDrag.mode = "pending-outside";
    minimapDrag.grabOffsetWorldX = 0;
    minimapDrag.grabOffsetWorldY = 0;
  }

  try { minimapCanvas.setPointerCapture(e.pointerId); } catch {}
  renderCanvas();
});

minimapCanvas.addEventListener("pointermove", (e) => {
  const rect = minimapCanvas.getBoundingClientRect();
  const mx = e.clientX - rect.left;
  const my = e.clientY - rect.top;

  if (minimapDrag.pointers.has(e.pointerId)) {
    minimapDrag.pointers.set(e.pointerId, { x: mx, y: my });
  }

  // Hover cursor feedback when idle over minimap
  if (!minimapDrag.active) {
    if (e.pointerType === "mouse" && state.minimapTransform) {
      const overVp = hitTestMinimapViewport(mx, my, state.minimapTransform);
      if (overVp !== minimapView.hoverViewport) {
        minimapView.hoverViewport = overVp;
        minimapCanvas.classList.toggle("hover-viewport", overVp);
        renderCanvas();
      }
    }
    return;
  }

  if (minimapDrag.mode === "pinch" && minimapDrag.pointers.size >= 2) {
    e.preventDefault();
    e.stopPropagation();
    const pts = [...minimapDrag.pointers.values()];
    const midX = (pts[0].x + pts[1].x) * 0.5;
    const midY = (pts[0].y + pts[1].y) * 0.5;
    const dist = Math.max(10, Math.hypot(pts[1].x - pts[0].x, pts[1].y - pts[0].y));

    const tf = state.minimapTransform;
    if (tf && tf.scale) {
      const dx = midX - minimapDrag.pinchPrevMidX;
      const dy = midY - minimapDrag.pinchPrevMidY;
      if (Math.abs(dx) > 0.1 || Math.abs(dy) > 0.1) {
        const nextX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, state.camera.centerX - dx / tf.scale));
        const nextY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, state.camera.centerY - dy / tf.scale));
        state.camera.centerX = nextX;
        state.camera.centerY = nextY;
        minimapView.centerX = nextX;
        minimapView.centerY = nextY;
        minimapDrag.bounds = getCustomMinimapBounds();
      }
    }
    const ratio = dist / Math.max(10, minimapDrag.pinchPrevDist);
    minimapDrag.pinchPrevMidX = midX;
    minimapDrag.pinchPrevMidY = midY;
    minimapDrag.pinchPrevDist = dist;
    if (Math.abs(ratio - 1) > 0.002) {
      zoomMinimapAround(ratio, midX, midY);
    } else {
      scheduleRender({ hud: false, minimap: true });
    }
    return;
  }

  if (e.pointerId !== minimapDrag.pointerId) return;
  e.preventDefault();
  e.stopPropagation();
  minimapDrag.lastMx = mx;
  minimapDrag.lastMy = my;

  if (minimapDrag.mode === "pan-map") {
    const tf = minimapDrag.transform || state.minimapTransform;
    if (!tf || !tf.scale) return;
    const dx = mx - minimapDrag.startMx;
    const dy = my - minimapDrag.startMy;
    const nextX = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, minimapDrag.panStartCenterX - dx / tf.scale));
    const nextY = Math.max(-WORLD_LIMIT, Math.min(WORLD_LIMIT, minimapDrag.panStartCenterY - dy / tf.scale));
    state.camera.centerX = nextX;
    state.camera.centerY = nextY;
    minimapView.centerX = nextX;
    minimapView.centerY = nextY;
    minimapDrag.bounds = getCustomMinimapBounds();
    scheduleRender({ hud: false, minimap: true });
    return;
  }

  if (minimapDrag.mode === "pending-outside") {
    const dist = Math.hypot(mx - minimapDrag.startMx, my - minimapDrag.startMy);
    if (dist < 5) return;
    minimapDrag.mode = "scrub-viewport";
    minimapCanvas.classList.add("dragging");
    startMinimapEdgePanLoop();
  }

  if (minimapDrag.mode === "drag-viewport" || minimapDrag.mode === "scrub-viewport") {
    updateCameraFromMinimapPointer(mx, my);
  }
});

minimapCanvas.addEventListener("pointerleave", () => {
  if (minimapView.hoverViewport && !minimapDrag.active) {
    minimapView.hoverViewport = false;
    minimapCanvas.classList.remove("hover-viewport");
    renderCanvas();
  }
});

minimapCanvas.addEventListener("pointerup", endMinimapDrag);
minimapCanvas.addEventListener("pointercancel", endMinimapDrag);
minimapCanvas.addEventListener("lostpointercapture", endMinimapDrag);
window.addEventListener("pointerup", endMinimapDrag);
window.addEventListener("pointercancel", endMinimapDrag);

if (elMinimapZoomIn) {
  elMinimapZoomIn.addEventListener("click", (e) => {
    e.stopPropagation();
    const rect = minimapCanvas.getBoundingClientRect();
    zoomMinimapAround(1.5, rect.width * 0.5, rect.height * 0.5);
  });
}
if (elMinimapZoomOut) {
  elMinimapZoomOut.addEventListener("click", (e) => {
    e.stopPropagation();
    const rect = minimapCanvas.getBoundingClientRect();
    zoomMinimapAround(1 / 1.5, rect.width * 0.5, rect.height * 0.5);
  });
}
if (elMinimapZoomReset) {
  elMinimapZoomReset.addEventListener("click", (e) => {
    e.stopPropagation();
    resetMinimapView();
  });
}
if (elMinimapExpand) {
  elMinimapExpand.addEventListener("click", (e) => {
    e.stopPropagation();
    minimapView.expanded = !minimapView.expanded;
    minimapCard.classList.toggle("expanded", minimapView.expanded);
    elMinimapExpand.textContent = minimapView.expanded ? "⤡" : "⤢";
    elMinimapExpand.title = minimapView.expanded ? "Shrink minimap" : "Expand minimap";
    elMinimapExpand.setAttribute("aria-label", elMinimapExpand.title);
    setTimeout(() => {
      clampActiveMinimapPosition();
      renderCanvas();
    }, 200);
    renderCanvas();
  });
}

// --- Draggable Minimap Card Repositioning (via header bar) ---
const minimapCardMove = {
  active: false,
  pointerId: null,
  startClientX: 0,
  startClientY: 0,
  startLeft: 0,
  startTop: 0,
  cardWidth: 214,
  cardHeight: 196
};

function clampMinimapCoords(left, top, cardWidth, cardHeight) {
  const margin = 12;
  const minTop = 12;
  const maxLeft = Math.max(margin, window.innerWidth - cardWidth - margin);
  const maxTop = Math.max(minTop, window.innerHeight - cardHeight - 16);
  return {
    left: Math.round(Math.max(margin, Math.min(maxLeft, left))),
    top: Math.round(Math.max(minTop, Math.min(maxTop, top)))
  };
}

function applyMinimapCardPosition(left, top) {
  const rect = minimapCard.getBoundingClientRect();
  const w = rect.width || minimapCardMove.cardWidth || 214;
  const h = rect.height || minimapCardMove.cardHeight || 196;
  const clamped = clampMinimapCoords(left, top, w, h);
  minimapCard.style.left = `${clamped.left}px`;
  minimapCard.style.top = `${clamped.top}px`;
  minimapCard.style.right = "auto";
  return clamped;
}

function restoreMinimapCardPosition() {
  try {
    const raw = localStorage.getItem(MINIMAP_POS_KEY);
    if (!raw) return;
    const parsed = JSON.parse(raw);
    if (Number.isFinite(parsed?.left) && Number.isFinite(parsed?.top)) {
      applyMinimapCardPosition(parsed.left, parsed.top);
    }
  } catch {
    // Use default top-right CSS position
  }
}

function clampActiveMinimapPosition() {
  if (!minimapCard || minimapCard.classList.contains("hidden")) return;
  if (!minimapCard.style.left) return;
  const left = parseFloat(minimapCard.style.left);
  const top = parseFloat(minimapCard.style.top);
  if (Number.isFinite(left) && Number.isFinite(top)) {
    applyMinimapCardPosition(left, top);
  }
}

function resetMinimapCardPosition() {
  minimapCard.style.left = "";
  minimapCard.style.top = "";
  minimapCard.style.right = "";
  try { localStorage.removeItem(MINIMAP_POS_KEY); } catch {}
}

function endMinimapCardMove(e) {
  if (!minimapCardMove.active) return;
  if (e && minimapCardMove.pointerId !== null && e.pointerId !== minimapCardMove.pointerId) return;
  const capturedId = minimapCardMove.pointerId;
  minimapCardMove.active = false;
  minimapCardMove.pointerId = null;
  minimapCard.classList.remove("card-dragging");
  if (minimapHeader && capturedId !== null && minimapHeader.hasPointerCapture?.(capturedId)) {
    try { minimapHeader.releasePointerCapture(capturedId); } catch {}
  }
  const left = parseFloat(minimapCard.style.left);
  const top = parseFloat(minimapCard.style.top);
  if (Number.isFinite(left) && Number.isFinite(top)) {
    try { localStorage.setItem(MINIMAP_POS_KEY, JSON.stringify({ left, top })); } catch {}
  }
}

if (minimapHeader) {
  minimapHeader.addEventListener("pointerdown", (e) => {
    if (e.target && e.target.closest(".minimap-header-actions, button")) return;
    if (e.pointerType === "mouse" && e.button !== 0) return;
    e.preventDefault();
    e.stopPropagation();
    const rect = minimapCard.getBoundingClientRect();
    minimapCardMove.active = true;
    minimapCardMove.pointerId = e.pointerId;
    minimapCardMove.startClientX = e.clientX;
    minimapCardMove.startClientY = e.clientY;
    minimapCardMove.startLeft = rect.left;
    minimapCardMove.startTop = rect.top;
    minimapCardMove.cardWidth = rect.width || 224;
    minimapCardMove.cardHeight = rect.height || 196;
    minimapCard.classList.add("card-dragging");
    try { minimapHeader.setPointerCapture(e.pointerId); } catch {}
  });

  minimapHeader.addEventListener("pointermove", (e) => {
    if (!minimapCardMove.active || e.pointerId !== minimapCardMove.pointerId) return;
    e.preventDefault();
    e.stopPropagation();
    const dx = e.clientX - minimapCardMove.startClientX;
    const dy = e.clientY - minimapCardMove.startClientY;
    const clamped = clampMinimapCoords(
      minimapCardMove.startLeft + dx,
      minimapCardMove.startTop + dy,
      minimapCardMove.cardWidth,
      minimapCardMove.cardHeight
    );
    minimapCard.style.left = `${clamped.left}px`;
    minimapCard.style.top = `${clamped.top}px`;
    minimapCard.style.right = "auto";
  });

  minimapHeader.addEventListener("pointerup", endMinimapCardMove);
  minimapHeader.addEventListener("pointercancel", endMinimapCardMove);
  minimapHeader.addEventListener("lostpointercapture", endMinimapCardMove);
  minimapHeader.addEventListener("dblclick", (e) => {
    if (e.target && e.target.closest(".minimap-header-actions, button")) return;
    resetMinimapCardPosition();
    showNotice("Minimap reset to top-right corner");
  });
}
window.addEventListener("pointerup", endMinimapCardMove);
window.addEventListener("pointercancel", endMinimapCardMove);

// --- UI Rendering ---
function renderHUD() {
  const profile = activeProfile();
  const activeStudio = activePrivateStudio();
  const inPrivate = Boolean(activeStudio);
  const readOnlySpace = isCurrentSpaceReadOnly();
  const rem = strokesRemaining();
  const zoomPct = Math.round(state.camera.zoom * 100);
  const sx = sectorCoord(state.camera.centerX);
  const sy = sectorCoord(state.camera.centerY);

  if (elSpaceSwitcherBtn && elSpaceSwitcherLabel && elSpaceToneDot) {
    const inTv = tvPainters.isOpen();
    elSpaceSwitcherBtn.classList.toggle("is-private", inPrivate);
    elSpaceSwitcherBtn.setAttribute("aria-expanded", state.activeModal === "private_studios" ? "true" : "false");
    elSpaceSwitcherLabel.textContent = inTv ? "TV Painters" : (inPrivate ? activeStudio.name : "Public Wall");
    const toneMeta = studioSurfaceToneById(activeSurfaceTone());
    elSpaceToneDot.style.background = inTv ? "#466B2F" : toneMeta.bgHex;
    courtyardDelights.syncCourtyardLight(toneMeta.id);
  }
  if (elAtlasBtn) {
    elAtlasBtn.setAttribute("aria-expanded", state.activeModal === "atlas" ? "true" : "false");
  }

  if (elStudioReadonlyBanner && elStudioReadonlyText) {
    if (inPrivate && readOnlySpace) {
      elStudioReadonlyBanner.classList.remove("hidden");
      elStudioReadonlyText.textContent = isStudioGrace(activeStudio)
        ? `Grace period (${formatGraceDaysRemaining(activeStudio)}d left) · Read-only & PNG exportable`
        : "Visitor view · Read-only studio";
    } else {
      elStudioReadonlyBanner.classList.add("hidden");
    }
  }

  elAtlasLabel.textContent = `S(${sx},${sy})`;
  elSyncDot.classList.toggle(
    "live",
    Boolean(perfSettings().liveWallStream && (state.user || state.cloudStrokes.length > 0))
  );
  if (elRefreshWallBtn) {
    elRefreshWallBtn.classList.toggle("hidden", !cloud.configured || perfSettings().liveWallStream);
    elRefreshWallBtn.classList.toggle("spinning", state.isRefreshingWall);
    elRefreshWallBtn.disabled = state.isRefreshingWall;
    setHudTooltip(elRefreshWallBtn, "Refresh wall manually (Live Wall Sync is off)");
  }
  elZoomReadout.textContent = `${zoomPct}%`;

  const restoring = isRestoringSession();
  const maxHr = maxStrokesPerHour(profile);
  const exhausted = !inPrivate && !restoring && rem <= 0;
  elQuotaBtn.classList.toggle("quota-empty", exhausted);
  elQuotaBtn.classList.toggle("restoring", restoring);
  elQuotaBtn.disabled = restoring;
  const quotaTooltip = restoring
    ? "Restoring your studio…"
    : "Strokes remaining · Open Artist's Studio";
  setHudTooltip(elQuotaBtn, quotaTooltip);
  elQuotaBtn.setAttribute("aria-label", quotaTooltip);
  const quotaText = restoring
    ? "…"
    : inPrivate
      ? (readOnlySpace ? "Read-Only" : "∞ Ink")
      : exhausted
        ? `0/${maxHr} · ${formatCountdown(secondsUntilNextHour())}`
        : `${rem}/${maxHr}`;
  if (elQuotaLabel) {
    elQuotaLabel.textContent = quotaText;
  } else {
    elQuotaBtn.textContent = quotaText;
  }
  if (elAdminTopBtn) {
    const showAdmin = canModerate() && !restoring;
    elAdminTopBtn.classList.toggle("hidden", !showAdmin);
    elAdminTopBtn.classList.toggle("has-reports", showAdmin && state.adminReports.length > 0);
    elAdminTopBtn.setAttribute("aria-expanded", state.activeModal === "admin" ? "true" : "false");
    setHudTooltip(
      elAdminTopBtn,
      state.adminReports.length > 0
        ? `Admin & Mod Console (${state.adminReports.length} open report${state.adminReports.length === 1 ? "" : "s"})`
        : "Admin & Mod Console"
    );
  }

  const myId = state.user ? state.user.uid : localStore.deviceId;
  const curStrokes = activeStrokes();
  const curLastId = curStrokes.length > 0 ? curStrokes[curStrokes.length - 1]?.id || "" : "";
  if (
    hasMyStrokeCache.ref !== curStrokes ||
    hasMyStrokeCache.len !== curStrokes.length ||
    hasMyStrokeCache.lastId !== curLastId ||
    hasMyStrokeCache.myId !== myId
  ) {
    let found = false;
    for (let i = curStrokes.length - 1; i >= 0; i--) {
      if (curStrokes[i]?.userId === myId) {
        found = true;
        break;
      }
    }
    hasMyStrokeCache = { ref: curStrokes, len: curStrokes.length, lastId: curLastId, myId, value: found };
  }
  const hasMyStroke = hasMyStrokeCache.value;
  elUndoBtn.classList.toggle("hidden", state.wallGazer);
  elUndoBtn.disabled = !hasMyStroke || readOnlySpace || restoring || undoInFlight || redoInFlight;
  if (elRedoBtn) {
    elRedoBtn.classList.toggle("hidden", state.wallGazer);
    elRedoBtn.disabled = state.redoStack.length === 0 || readOnlySpace || restoring || undoInFlight || redoInFlight;
  }

  elGazerBtn.classList.toggle("gazer-active", state.wallGazer);
  elGazerBtn.setAttribute("aria-pressed", state.wallGazer ? "true" : "false");
  setHudTooltip(elGazerBtn, state.wallGazer ? "Exit Wall Gazer · G" : "Wall Gazer (read-only) · G");
  const unsyncedLocalCount = (state.user || restoring) ? 0 : countUnpublishedLocalStrokes();
  elSignInBtn.classList.toggle("hidden", Boolean(state.user && !restoring));
  elSignInBtn.classList.toggle("restoring-session", restoring);
  elSignInBtn.classList.toggle("has-local-drafts", !restoring && unsyncedLocalCount > 0);
  elSignInBtn.disabled = restoring;
  if (restoring) {
    if (elSignInLabel) {
      elSignInLabel.textContent = "Restoring your studio…";
    } else {
      elSignInBtn.textContent = "Restoring your studio…";
    }
    if (elSignInPrefix) {
      elSignInPrefix.textContent = "";
    }
    setHudTooltip(elSignInBtn, "Restoring your signed-in PubWall studio…");
  } else if (!state.user) {
    if (elSignInLabel) {
      elSignInLabel.textContent = unsyncedLocalCount > 0 ? `Publish ${unsyncedLocalCount}` : "Sign In";
    } else {
      elSignInBtn.textContent = unsyncedLocalCount > 0 ? `Publish ${unsyncedLocalCount}` : "Sign In";
    }
    if (elSignInPrefix) {
      elSignInPrefix.textContent = "Local ·";
    }
    setHudTooltip(
      elSignInBtn,
      unsyncedLocalCount > 0
        ? `${unsyncedLocalCount} local stroke${unsyncedLocalCount === 1 ? "" : "s"} only visible on this device — click to publish to the live wall`
        : "Local mode — sign in with Google or a PubWall account to draw live"
    );
  }

  // State-driven canvas cursor attributes
  const effectiveMode = (state.wallGazer || readOnlySpace) && state.mode === "draw" ? "pan" : state.mode;
  syncCanvasCursorState();

  if (elFrontierPill) {
    const canDrawHere = effectiveMode === "draw" && !state.showPigments && !state.activeModal;
    if (canDrawHere) {
      const frontier = checkStrokeFrontier(state.camera.centerX, state.camera.centerY);
      elFrontierPill.classList.toggle("hidden", frontier.allowed);
    } else {
      elFrontierPill.classList.add("hidden");
    }
  }

  // Minimap visibility
  minimapCard.classList.toggle("hidden", !state.showMinimap);
  minimapCard.classList.toggle("below-signin", !state.user);
  elMinimapToggle.classList.toggle("map-active", state.showMinimap);
  elMinimapToggle.setAttribute("aria-pressed", state.showMinimap ? "true" : "false");
  setHudTooltip(elMinimapToggle, state.showMinimap ? "Hide Minimap" : "Show Minimap");

  // Background grid switcher icon & label
  if (elGridToggle) {
    const gridMeta = GRID_STYLES.find((g) => g.id === state.gridStyle) || GRID_STYLES[0];
    setHudTooltip(elGridToggle, `Background grid: ${gridMeta.label}`);
    elGridToggle.setAttribute("aria-label", `Switch background grid (${gridMeta.label})`);
    elGridToggle.classList.toggle("grid-off", gridMeta.id === "none");
    if (elGridToggle.dataset.gridIcon !== gridMeta.id) {
      elGridToggle.dataset.gridIcon = gridMeta.id;
      elGridToggle.innerHTML = gridStyleSvg(gridMeta.id);
    }
  }

  // Tactile Stereo ASMR Studio Sound toggle
  if (elSoundToggle) {
    const soundOn = Boolean(perfSettings().studioSoundEnabled);
    setHudTooltip(elSoundToggle, soundOn ? "Studio Sound (Stereo ASMR): On" : "Studio Sound (Stereo ASMR): Off");
    elSoundToggle.setAttribute("aria-label", soundOn ? "Mute Studio Sound" : "Enable Studio Sound (Stereo ASMR)");
    elSoundToggle.setAttribute("aria-pressed", soundOn ? "true" : "false");
    elSoundToggle.classList.toggle("sound-active", soundOn);
    elSoundToggle.classList.toggle("sound-off", !soundOn);
    const iconState = soundOn ? "on" : "off";
    if (elSoundToggle.dataset.soundIcon !== iconState) {
      elSoundToggle.dataset.soundIcon = iconState;
      elSoundToggle.innerHTML = soundOn
        ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.95" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.54 8.46a5 5 0 0 1 0 7.07"/><path d="M19.07 4.93a10 10 0 0 1 0 14.14"/></svg>`
        : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><line x1="22" y1="9" x2="16" y2="15"/><line x1="16" y1="9" x2="22" y2="15"/></svg>`;
    }
  }

  // Unlock celebration banner
  if (state.newlyUnlockedTool || state.newlyUnlockedMasterPigments) {
    const unlocked = state.newlyUnlockedTool;
    const isSurpriseKit = Boolean(unlocked?.isSecretKit);
    const isDraftingUnlock = Boolean(unlocked?.isDraftingKit);
    const includesMasterPigments = Boolean(state.newlyUnlockedMasterPigments || unlocked?.id === "gouache_paint");
    const unlockKey = `${unlocked?.id || ""}|${isSurpriseKit ? 1 : 0}|${isDraftingUnlock ? 1 : 0}|${includesMasterPigments ? 1 : 0}`;
    elUnlockBanner.classList.remove("hidden");
    if (elUnlockBanner.dataset.renderKey !== unlockKey) {
      elUnlockBanner.dataset.renderKey = unlockKey;
      const masterDotsHtml = includesMasterPigments
        ? `<span class="unlock-pigment-strip" aria-label="8 newly unlocked Master Pigments">${MASTER_PIGMENTS.map(
            (p) => `<span class="unlock-pigment-dot" style="background:${p.hex}" title="${escapeHtml(p.name)}"></span>`
          ).join("")}</span>`
        : "";
      elUnlockBanner.innerHTML = isSurpriseKit
        ? `
          <span><strong>Surprise Unlocked: Street Kit!</strong> 1,000 strokes — 3 spray cans &amp; 6 hold-and-spray stencils are now in your brush drawer.</span>
          <button class="banner-action" id="btn-equip-unlocked">Equip Spray</button>
          <button class="banner-action" style="color:rgba(251,248,242,0.65)" id="btn-dismiss-unlocked">Dismiss</button>
        `
        : isDraftingUnlock
          ? `
          <span><strong>Unlocked: Technical Drawings Kit!</strong> 300 strokes — Ruler, Protractor, Compass &amp; 2 drafting nibs are now in your brush drawer.</span>
          <button class="banner-action" id="btn-equip-unlocked">Open Drafting</button>
          <button class="banner-action" style="color:rgba(251,248,242,0.65)" id="btn-dismiss-unlocked">Dismiss</button>
        `
          : includesMasterPigments
            ? `
          <div class="unlock-banner-body">
            <span>${
              unlocked
                ? `<strong>Unlocked ${escapeHtml(unlocked.displayName)} &amp; 8 new pigments!</strong> All 6 Atelier mediums complete — Master Pigments are now ready in your palette.`
                : `<strong>8 new Master Pigments unlocked!</strong> Rare mineral colors are now ready in your palette.`
            }</span>
            ${masterDotsHtml}
          </div>
          <div class="unlock-banner-actions">
            <button class="banner-action" id="btn-equip-unlocked">${unlocked ? "Equip &amp; Explore" : "Open Palette"}</button>
            <button class="banner-action" style="color:rgba(251,248,242,0.65)" id="btn-dismiss-unlocked">Dismiss</button>
          </div>
        `
            : `
          <span>Unlocked <strong>${escapeHtml(unlocked.displayName)}</strong>!</span>
          <button class="banner-action" id="btn-equip-unlocked">Equip</button>
          <button class="banner-action" style="color:rgba(251,248,242,0.65)" id="btn-dismiss-unlocked">Dismiss</button>
        `;
      document.getElementById("btn-equip-unlocked").onclick = () => {
        if (isSurpriseKit) {
          state.activeKitTab = "street";
          state.showPigments = true;
        } else if (isDraftingUnlock) {
          state.activeKitTab = "drafting";
          state.showPigments = true;
        } else if (includesMasterPigments) {
          state.activeKitTab = "atelier";
          state.showPigments = true;
        }
        if (unlocked) {
          selectTool(unlocked);
        }
        state.newlyUnlockedTool = null;
        state.newlyUnlockedMasterPigments = false;
        elUnlockBanner.dataset.renderKey = "";
        renderHUD();
        if (includesMasterPigments) {
          requestAnimationFrame(() => {
            elMasterSwatchRow?.scrollIntoView({ behavior: "smooth", block: "nearest" });
          });
        }
      };
      document.getElementById("btn-dismiss-unlocked").onclick = () => {
        state.newlyUnlockedTool = null;
        state.newlyUnlockedMasterPigments = false;
        elUnlockBanner.dataset.renderKey = "";
        renderHUD();
      };
    }
  } else {
    elUnlockBanner.dataset.renderKey = "";
    elUnlockBanner.classList.add("hidden");
  }

  // Prominent top server quota bar
  if (elServerQuotaBar) {
    elServerQuotaBar.classList.toggle("hidden", !state.serverQuotaExceeded || state.serverQuotaDismissed);
  }

  // Contextual status banner
  const activeNotice = state.notice
    ? (typeof state.notice === "string" ? { id: state.notice, text: state.notice, actionLabel: "", onAction: null, tone: "" } : state.notice)
    : null;
  const fallbackBannerText = state.wallGazer
    ? (state.user
        ? "Wall Gazer active · Tap any drawing to inspect its artist"
        : "Live Wall Gazer (read-only) · Tap any drawing to inspect · Sign in to draw")
    : exhausted
      ? `Hourly limit reached (${maxHr}/${maxHr}). Explore freely while strokes recharge in ${formatCountdown(secondsUntilNextHour())}.`
      : null;
  const bannerConfig = activeNotice && activeNotice.text
    ? activeNotice
    : (fallbackBannerText ? { id: fallbackBannerText, text: fallbackBannerText, actionLabel: "", onAction: null, tone: exhausted ? "gold" : "" } : null);
  if (bannerConfig) {
    const renderKey = `${bannerConfig.id}::${bannerConfig.text}::${bannerConfig.actionLabel || ""}`;
    if (elBanner.dataset.renderKey !== renderKey) {
      elBanner.dataset.renderKey = renderKey;
      if (bannerConfig.actionLabel && typeof bannerConfig.onAction === "function") {
        elBanner.innerHTML = `<span class="banner-text">${escapeHtml(bannerConfig.text)}</span><button type="button" class="banner-action banner-action-pill" id="btn-banner-action">${escapeHtml(bannerConfig.actionLabel)}</button>`;
        const actionBtn = document.getElementById("btn-banner-action");
        if (actionBtn) {
          actionBtn.onclick = () => {
            const fn = bannerConfig.onAction;
            if (state.noticeTimer) {
              clearTimeout(state.noticeTimer);
              state.noticeTimer = null;
            }
            state.notice = null;
            elBanner.dataset.renderKey = "";
            renderHUD();
            fn();
          };
        }
      } else {
        elBanner.textContent = bannerConfig.text;
      }
    }
    elBanner.classList.remove("hidden");
    elBanner.classList.toggle("gold", Boolean(exhausted || bannerConfig.tone === "gold"));
  } else {
    elBanner.dataset.renderKey = "";
    elBanner.classList.add("hidden");
  }

  // First-time navigation tip (Draw vs. Pan / Wall Gazer)
  const shouldShowTip =
    state.showNavTip &&
    !state.inspectedArtist &&
    !state.selectedArea &&
    !state.showPigments &&
    !state.wallGazer &&
    state.activeModal !== "guidelines";
  elNavTipCard.classList.toggle("hidden", !shouldShowTip);

  // On-Canvas Stroke / Rectangular Area Inspector
  const myIdForSelect = state.user ? state.user.uid : localStore.deviceId;
  if (state.inspectedArtist) {
    const t = state.inspectedArtist;
    const hitStroke = state.inspectedStroke;
    const area = state.selectedArea;
    const sec = parseSector(t.latestChunkId);
    const secLabel = sec ? `S(${sec[0]},${sec[1]})` : t.latestChunkId;
    const title = state.inspectedIsSelf ? `Your Drawing (${t.authorName})` : `Artist: ${t.authorName}`;
    const countLabel = area
      ? `${area.strokes.length} selected stroke${area.strokes.length === 1 ? "" : "s"}`
      : `${t.strokeCount} stroke${t.strokeCount === 1 ? "" : "s"}`;
    const sub = [area && area.strokes.length > 1 ? null : state.inspectedToolName, countLabel, secLabel]
      .filter(Boolean)
      .join(" · ");
    const strokeId = hitStroke ? hitStroke.id : t.latestStrokeId;
    const admireCount = state.admireCountByStroke.get(strokeId) || 0;
    const isAdmired = state.admiredStrokeIds.has(strokeId);
    const canPickColor = !state.wallGazer && !readOnlySpace && hitStroke && Number.isFinite(Number(hitStroke.colorArgb));
    const sampledColorCss = canPickColor ? argbToRgba(hitStroke.colorArgb, 1) : "#231F1C";
    const canDeleteStrokeInSpace = (s) => {
      if (inPrivate) {
        if (isAdminUser()) return true;
        if (readOnlySpace) return false;
        return isStudioOwner(activeStudio) || s.userId === myIdForSelect;
      }
      return canModerate() || s.userId === myIdForSelect;
    };
    const deletableStrokes = area
      ? area.strokes.filter(canDeleteStrokeInSpace)
      : (hitStroke && canDeleteStrokeInSpace(hitStroke) ? [hitStroke] : []);

    const exportableStrokes = area && area.strokes.length > 0
      ? area.strokes
      : (hitStroke ? [hitStroke] : (Array.isArray(t.previewStrokes) ? t.previewStrokes : []));
    const showAdmireAction = !inPrivate && !state.inspectedIsSelf;
    const showSafetyActions = !inPrivate && !state.inspectedIsSelf && Boolean(state.user);
    const showFooterRow = showSafetyActions || deletableStrokes.length > 0 || exportableStrokes.length > 0;
    elInspector.classList.remove("hidden");
    elInspector.innerHTML = `
      <div class="inspector-head">
        <div>
          <div class="inspector-title">${escapeHtml(title)}</div>
          <div class="inspector-sub">${escapeHtml(sub)}</div>
        </div>
        <button type="button" class="minimap-close" id="btn-close-inspector" aria-label="Close inspector">✕</button>
      </div>
      ${(showAdmireAction || canPickColor || area) ? `
        <div class="inspector-actions">
          ${showAdmireAction ? `
            <button type="button" class="btn admire-btn ${isAdmired ? "active" : ""}" id="btn-inspector-admire" aria-pressed="${isAdmired ? "true" : "false"}" style="flex:1;">
              <span aria-hidden="true">${isAdmired ? "♥" : "♡"}</span>
              <span>${isAdmired ? "Admired" : "Admire"}${admireCount > 0 ? ` (${admireCount})` : ""}</span>
            </button>
          ` : ""}
          ${canPickColor ? `
            <button type="button" class="btn" id="btn-inspector-pick-color" style="flex:1;">
              <span class="pigment-swatch-mini" style="background:${sampledColorCss}" aria-hidden="true"></span>
              <span>Pick Color</span>
            </button>
          ` : ""}
          ${area ? `
            <button type="button" class="btn" id="btn-inspector-zoom-area" style="flex:1;">Zoom In</button>
          ` : ""}
        </div>
      ` : ""}
      ${showFooterRow ? `
        <div class="inspector-footer-row">
          <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap;">
            ${exportableStrokes.length > 0 ? `<button type="button" class="quiet-action-link" id="btn-inspector-export-svg" title="Download selected strokes as clean vector SVG">Export SVG</button>` : ""}
            ${deletableStrokes.length > 0 ? `<button type="button" class="quiet-action-link danger" id="btn-inspector-mod-delete">${deletableStrokes.length > 1 ? `Delete ${deletableStrokes.length} Strokes` : "Delete Stroke"}</button>` : ""}
          </div>
          ${showSafetyActions ? `
            <div class="quiet-moderation-row" style="margin:0;padding:0;border:none;">
              <button type="button" class="quiet-action-link" id="btn-inspector-report">Report</button>
              <span class="quiet-action-sep" aria-hidden="true">·</span>
              <button type="button" class="quiet-action-link" id="btn-inspector-block">Hide</button>
            </div>
          ` : ""}
        </div>
      ` : ""}
    `;
    document.getElementById("btn-close-inspector").onclick = () => {
      clearCanvasSelection();
      renderCanvas();
      renderHUD();
    };
    const admireBtn = document.getElementById("btn-inspector-admire");
    if (admireBtn) {
      admireBtn.onclick = () => handleToggleAdmire(hitStroke || { id: t.latestStrokeId, userId: t.userId });
    }
    const pickBtn = document.getElementById("btn-inspector-pick-color");
    if (pickBtn && hitStroke) {
      pickBtn.onclick = () => {
        const argb = Number(hitStroke.colorArgb);
        if (!selectColor(argb)) return;
        clearCanvasSelection();
        const matched = ALL_PIGMENTS.find((p) => p.argb === argb);
        showNotice(matched ? `Picked ${matched.name} pigment` : "Picked color from wall");
        renderCanvas();
      };
    }
    const zoomAreaBtn = document.getElementById("btn-inspector-zoom-area");
    if (zoomAreaBtn && area) {
      zoomAreaBtn.onclick = () => {
        zoomToWorldRect(area.minX, area.minY, area.maxX, area.maxY);
      };
    }
    const exportSingleSvgBtn = document.getElementById("btn-inspector-export-svg");
    if (exportSingleSvgBtn && exportableStrokes.length > 0) {
      exportSingleSvgBtn.onclick = () => {
        openSvgExportModal(exportableStrokes, {
          title: `PubWall — ${t.authorName}`,
          sectorLabel: secLabel,
          slug: `pubwall-${t.authorName}-${secLabel}`
        });
      };
    }
    const modDeleteBtn = document.getElementById("btn-inspector-mod-delete");
    if (modDeleteBtn && deletableStrokes.length > 0) {
      modDeleteBtn.onclick = () => {
        if (!inPrivate && deletableStrokes.length === 1 && !state.inspectedIsSelf && canModerate()) {
          state.modDeleteStrokeTarget = { id: deletableStrokes[0].id, authorName: t.authorName };
          openModal("mod_delete_stroke");
        } else {
          state.deleteAreaTarget = {
            strokes: deletableStrokes,
            label: state.inspectedIsSelf
              ? `your ${deletableStrokes.length} selected stroke${deletableStrokes.length === 1 ? "" : "s"}`
              : `${deletableStrokes.length} selected stroke${deletableStrokes.length === 1 ? "" : "s"} by ${t.authorName}`
          };
          openModal("delete_selected_area");
        }
      };
    }
    if (showSafetyActions) {
      document.getElementById("btn-inspector-report").onclick = () => {
        state.reportTarget = t;
        openModal("report");
      };
      document.getElementById("btn-inspector-block").onclick = () => {
        state.blockTarget = { userId: t.userId, authorName: t.authorName };
        openModal("block");
      };
    }
  } else if (state.selectedArea) {
    const area = state.selectedArea;
    const cx = (area.minX + area.maxX) * 0.5;
    const cy = (area.minY + area.maxY) * 0.5;
    const secLabel = `S(${sectorCoord(cx)},${sectorCoord(cy)})`;
    const deletableStrokes = area.strokes.filter((s) => {
      if (inPrivate) {
        if (isAdminUser()) return true;
        if (readOnlySpace) return false;
        return isStudioOwner(activeStudio) || s.userId === myIdForSelect;
      }
      return canModerate() || s.userId === myIdForSelect;
    });
    const deleteBtnLabel = (inPrivate ? (isStudioOwner(activeStudio) || isAdminUser()) : canModerate())
      ? `Delete All (${deletableStrokes.length})`
      : `Delete Mine (${deletableStrokes.length})`;

    elInspector.classList.remove("hidden");
    elInspector.innerHTML = `
      <div class="inspector-head">
        <div>
          <div class="inspector-title">Selected Area</div>
          <div class="inspector-sub">${area.strokes.length} stroke${area.strokes.length === 1 ? "" : "s"} · ${area.artists.length} artists · ${secLabel}</div>
        </div>
        <button class="minimap-close" id="btn-close-inspector" aria-label="Close selection">✕</button>
      </div>
      <div class="inspector-artist-chips" role="list" aria-label="Artists in selected area">
        ${area.artists.map((a) => `
          <button type="button" class="inspector-artist-chip" data-area-artist="${escapeHtml(a.userId)}">
            <span>${escapeHtml(a.authorName)}</span>
            <span class="chip-count">${a.strokes.length}</span>
          </button>
        `).join("")}
      </div>
      <div class="inspector-actions">
        <button class="btn" id="btn-inspector-zoom-area" style="flex:1;">Zoom to Area</button>
        <button class="btn" id="btn-inspector-export-svg" style="flex:1;" title="Export selected strokes as clean vector SVG">Export SVG</button>
        ${deletableStrokes.length > 0 ? `<button class="btn terracotta" id="btn-inspector-delete-area" style="flex:1;">${escapeHtml(deleteBtnLabel)}</button>` : ""}
      </div>
    `;
    document.getElementById("btn-close-inspector").onclick = () => {
      clearCanvasSelection();
      renderCanvas();
      renderHUD();
    };
    document.getElementById("btn-inspector-zoom-area").onclick = () => {
      zoomToWorldRect(area.minX, area.minY, area.maxX, area.maxY);
    };
    const exportAreaSvgBtn = document.getElementById("btn-inspector-export-svg");
    if (exportAreaSvgBtn) {
      exportAreaSvgBtn.onclick = () => {
        const spaceTitle = inPrivate && activeStudio?.name ? activeStudio.name : "PubWall Selection";
        openSvgExportModal(area.strokes, {
          title: `${spaceTitle} (${secLabel})`,
          sectorLabel: secLabel,
          slug: `pubwall-area-${secLabel}`
        });
      };
    }
    const delAreaBtn = document.getElementById("btn-inspector-delete-area");
    if (delAreaBtn && deletableStrokes.length > 0) {
      delAreaBtn.onclick = () => {
        state.deleteAreaTarget = {
          strokes: deletableStrokes,
          label: (inPrivate ? (isStudioOwner(activeStudio) || isAdminUser()) : canModerate())
            ? `${deletableStrokes.length} selected stroke${deletableStrokes.length === 1 ? "" : "s"} across ${area.artists.length} artists`
            : `your ${deletableStrokes.length} stroke${deletableStrokes.length === 1 ? "" : "s"} in this area`
        };
        openModal("delete_selected_area");
      };
    }
    elInspector.querySelectorAll("[data-area-artist]").forEach((chip) => {
      chip.onclick = () => {
        const uid = chip.dataset.areaArtist;
        const group = area.artists.find((a) => a.userId === uid);
        if (!group) return;
        applySelectedStrokesArea(area.minX, area.minY, area.maxX, area.maxY, group.strokes);
      };
    });
  } else {
    elInspector.classList.add("hidden");
  }

  // Bottom dock vs Wall Gazer bar + Gazer Hide HUD & Stroll Idle Auto-Fade
  const manualHudHidden = Boolean(state.wallGazer && state.gazerHudHidden && !state.activeModal);
  if (state.gazerHudHidden !== manualHudHidden) {
    state.gazerHudHidden = manualHudHidden;
  }
  const strollHudAutoHidden = Boolean(
    state.wallGazer && state.galleryStroll && state.strollHudAutoHidden && !state.activeModal
  );
  if (state.strollHudAutoHidden !== strollHudAutoHidden) {
    state.strollHudAutoHidden = strollHudAutoHidden;
  }
  const gazerHudHidden = manualHudHidden || strollHudAutoHidden;
  document.body.classList.toggle("gazer-hud-hidden", gazerHudHidden);
  if (!manualHudHidden) {
    hideGazerHudHintToast();
  }
  if (elGazerHideHudBtn) {
    elGazerHideHudBtn.setAttribute("aria-pressed", manualHudHidden ? "true" : "false");
  }
  if (elGazerHudRestoreBtn) {
    elGazerHudRestoreBtn.classList.toggle("hidden", !manualHudHidden);
  }
  elGazerBar.classList.toggle("hidden", !state.wallGazer);
  elDock.classList.toggle("hidden", state.wallGazer);
  if (elGazerStrollBtn) {
    const strolling = Boolean(state.galleryStroll && state.wallGazer);
    elGazerStrollBtn.classList.toggle("strolling", strolling);
    elGazerStrollBtn.setAttribute("aria-pressed", strolling ? "true" : "false");
    elGazerStrollBtn.setAttribute("aria-label", strolling ? "Pause Gallery Stroll" : "Start Gallery Stroll");
    if (elGazerStrollLabel) {
      elGazerStrollLabel.textContent = strolling ? "Pause" : "Stroll";
    }
    if (elGazerStrollIcon) {
      const nextIconState = strolling ? "pause" : "play";
      if (elGazerStrollIcon.dataset.state !== nextIconState) {
        elGazerStrollIcon.dataset.state = nextIconState;
        elGazerStrollIcon.innerHTML = strolling
          ? '<rect x="6" y="4" width="4" height="16"/><rect x="14" y="4" width="4" height="16"/>'
          : '<polygon points="6 4 20 12 6 20 6 4"/>';
      }
    }
  }
  const pigmentDrawerOpen = !state.wallGazer && Boolean(state.showPigments);
  const wasPigmentDrawerOpen = elPigmentDrawer.dataset.open === "1";
  elPigmentDrawer.dataset.open = pigmentDrawerOpen ? "1" : "0";
  elPigmentDrawer.classList.toggle("hidden", !pigmentDrawerOpen);
  if (!pigmentDrawerOpen && wasPigmentDrawerOpen) {
    if (typeof elPigmentDrawer._cleanupSwipeDrag === "function") {
      elPigmentDrawer._cleanupSwipeDrag();
    }
    lastSwatchPadSurfaceKey = "";
    clearSwatchPad({ releaseBacking: true });
  } else if (pigmentDrawerOpen) {
    const nextSwatchSurfaceKey = `${activeSurfaceTone()}|${state.gridStyle}|${perfSettings().richSurfaceGrain ? 1 : 0}`;
    if (!wasPigmentDrawerOpen) {
      lastSwatchPadSurfaceKey = nextSwatchSurfaceKey;
      clearSwatchPad({ releaseBacking: false });
      scheduleSwatchPadRender();
    } else if (lastSwatchPadSurfaceKey !== nextSwatchSurfaceKey) {
      lastSwatchPadSurfaceKey = nextSwatchSurfaceKey;
      scheduleSwatchPadRender();
    }
    requestAnimationFrame(updatePigmentDrawerScrollFade);
  }
  elPigmentToggle.classList.toggle("open", state.showPigments);
  elPigmentToggle.setAttribute("aria-expanded", state.showPigments ? "true" : "false");
  const swatchBgClass = isLightPigmentArgb(state.selectedColor) ? "dark-bg" : "light-bg";
  if (elActiveToolIcon) {
    elActiveToolIcon.classList.toggle("dark-bg", swatchBgClass === "dark-bg");
    elActiveToolIcon.classList.toggle("light-bg", swatchBgClass === "light-bg");
    elActiveToolIcon.innerHTML = toolSwatchSvg(state.selectedTool.id, state.selectedColor, state.strokeOpacity);
  }
  if (elActiveToolLabel) {
    elActiveToolLabel.textContent = state.selectedTool.shortName;
  }
  elPigmentDot.style.background = argbToRgba(state.selectedColor, state.strokeOpacity);

  // Mode buttons
  document.querySelectorAll("[data-mode]").forEach((btn) => {
    const active = btn.dataset.mode === state.mode;
    btn.classList.toggle("selected", active);
    btn.setAttribute("aria-pressed", active ? "true" : "false");
  });

  // Tip & Opacity slider bounds
  elTipSlider.min = String(state.selectedTool.minWidth);
  elTipSlider.max = String(state.selectedTool.maxWidth);
  elTipSlider.step = "0.1";
  elTipSlider.value = String(state.strokeWidth);
  elTipLabel.textContent = `TIP ${formatBrushSizeValue(state.strokeWidth).replace(" ", "")}`;

  if (elOpacitySlider && elOpacityLabel) {
    elOpacitySlider.value = String(state.strokeOpacity);
    elOpacityLabel.textContent = `OPACITY ${formatOpacityValue(state.strokeOpacity)}`;
  }
  updateNibPreview();
  syncBrushCursorRing();

  // Active pigment readout in Studio Pigments header
  if (elActivePigmentName) {
    const activePigment = ALL_PIGMENTS.find((p) => p.argb === state.selectedColor);
    const activeLabel = activePigment ? activePigment.name : "Custom";
    const dotColor = activePigment ? activePigment.hex : argbToRgba(state.selectedColor, 1);
    elActivePigmentName.innerHTML = `<span class="active-pigment-dot" style="background:${dotColor}" aria-hidden="true"></span><span>${escapeHtml(activeLabel)}</span>`;
  }

  // Studio Pigment swatches
  elSwatchRow.innerHTML = ATELIER_PIGMENTS.map((p) => {
    const isSel = p.argb === state.selectedColor;
    return `<button type="button" class="swatch-btn ${isSel ? "selected" : ""}" style="background:${p.hex}" data-color="${p.argb}" title="${p.name}" aria-label="${p.name}" aria-pressed="${isSel ? "true" : "false"}">${isSel ? swatchCheckSvg(p.argb) : ""}</button>`;
  }).join("");
  elSwatchRow.querySelectorAll(".swatch-btn").forEach((btn) => {
    btn.onclick = () => selectColor(Number(btn.dataset.color));
  });

  // Master Pigment swatches (unlocked once all 6 drawing tools are unlocked, or inside Private Studios)
  const studioAllUnlocked = allToolsUnlockedInCurrentSpace();
  const masterUnlocked = studioAllUnlocked || isMasterPaletteUnlocked(profile.totalStrokes, profile.activeDays);
  const masterProgPct = Math.round(masterPaletteProgress(profile.totalStrokes, profile.activeDays) * 100);
  if (elMasterPigmentMeta) {
    elMasterPigmentMeta.textContent = studioAllUnlocked
      ? "Studio Unlocked"
      : masterUnlocked
        ? "Unlocked"
        : `${masterProgPct}% · Unlock all 6 tools`;
    elMasterPigmentMeta.classList.toggle("unlocked", masterUnlocked);
  }
  if (elMasterSwatchRow) {
    elMasterSwatchRow.innerHTML = MASTER_PIGMENTS.map((p) => {
      const isSel = masterUnlocked && p.argb === state.selectedColor;
      return `<button type="button" class="swatch-btn ${isSel ? "selected" : ""} ${masterUnlocked ? "" : "locked"}" style="background:${p.hex}" data-color="${p.argb}" title="${masterUnlocked ? p.name : `${p.name} (Locked — unlock all 6 tools)`}" aria-label="${masterUnlocked ? p.name : `${p.name} locked`}" aria-pressed="${isSel ? "true" : "false"}">${isSel ? swatchCheckSvg(p.argb) : ""}</button>`;
    }).join("");
    elMasterSwatchRow.querySelectorAll(".swatch-btn").forEach((btn) => {
      btn.onclick = () => selectColor(Number(btn.dataset.color));
    });
  }
  updateAllSwatchRowFades();

  // Blend mode chips & per-medium Reset button
  if (elBlendRow) {
    elBlendRow.innerHTML = BLEND_MODES.map(
      (m) => `<button class="blend-chip ${state.selectedBlendMode === m.id ? "selected" : ""}" data-blend="${m.id}" role="radio" aria-checked="${state.selectedBlendMode === m.id ? "true" : "false"}">${m.displayName}</button>`
    ).join("");
    elBlendRow.querySelectorAll(".blend-chip").forEach((btn) => {
      btn.onclick = () => selectBlendMode(btn.dataset.blend);
    });
  }
  updateResetMediumButton();

  // Tool chips, 300-Stroke Drafting Kit & 1,000-Stroke Street Kit (all unlocked inside Private Studios!)
  const draftingUnlocked = studioAllUnlocked || isDraftingKitUnlocked(profile.totalStrokes);
  const streetUnlocked = studioAllUnlocked || isStreetKitUnlocked(profile.totalStrokes);
  if (!streetUnlocked) {
    if (state.activeKitTab === "street") state.activeKitTab = "atelier";
    if (state.activeStencil) {
      state.activeStencil = null;
    }
  }
  if (!draftingUnlocked) {
    if (state.activeKitTab === "drafting") state.activeKitTab = "atelier";
    if (state.activeGuide) {
      state.activeGuide = null;
    }
  }
  const hasExtraKits = draftingUnlocked || streetUnlocked;
  if (elKitTabs) {
    elKitTabs.classList.toggle("hidden", !hasExtraKits);
    if (hasExtraKits) {
      elKitTabDrafting?.classList.toggle("hidden", !draftingUnlocked);
      elKitTabStreet?.classList.toggle("hidden", !streetUnlocked);
      const isAtelierTab = state.activeKitTab !== "street" && state.activeKitTab !== "drafting";
      elKitTabAtelier?.classList.toggle("selected", isAtelierTab);
      elKitTabAtelier?.setAttribute("aria-selected", isAtelierTab ? "true" : "false");
      elKitTabDrafting?.classList.toggle("selected", state.activeKitTab === "drafting");
      elKitTabDrafting?.setAttribute("aria-selected", state.activeKitTab === "drafting" ? "true" : "false");
      elKitTabStreet?.classList.toggle("selected", state.activeKitTab === "street");
      elKitTabStreet?.setAttribute("aria-selected", state.activeKitTab === "street" ? "true" : "false");
      if (elKitTabAtelier) {
        elKitTabAtelier.onclick = () => {
          state.activeKitTab = "atelier";
          renderHUD();
        };
      }
      if (elKitTabDrafting) {
        elKitTabDrafting.onclick = () => {
          state.activeKitTab = "drafting";
          renderHUD();
        };
      }
      if (elKitTabStreet) {
        elKitTabStreet.onclick = () => {
          state.activeKitTab = "street";
          renderHUD();
        };
      }
    }
  }

  const showingDrafting = draftingUnlocked && state.activeKitTab === "drafting";
  const showingStreet = streetUnlocked && state.activeKitTab === "street";
  if (elToolSectionLabel) {
    elToolSectionLabel.textContent = showingStreet
      ? "SPRAY PAINT CANS"
      : showingDrafting
        ? "DRAFTING NIBS"
        : "BRUSHES & MEDIUMS";
    elToolSectionLabel.classList.toggle("kit-drafting", showingDrafting);
    elToolSectionLabel.classList.toggle("kit-street", showingStreet);
  }

  const toolsToShow = showingStreet
    ? STREET_KIT_TOOLS
    : showingDrafting
      ? DRAFTING_KIT_TOOLS
      : ATELIER_TOOLS;
  elToolRow.classList.toggle("two-col", toolsToShow.length === 2);
  elToolRow.innerHTML = toolsToShow.map((tool) => {
    const unlocked = studioAllUnlocked || isToolUnlocked(tool, profile.totalStrokes, profile.activeDays);
    const selected = state.selectedTool.id === tool.id;
    const ariaLabel = unlocked ? tool.displayName : `${tool.displayName} (locked)`;
    return `<button class="tool-chip ${selected ? "selected" : ""} ${unlocked ? "" : "locked"}" data-tool="${tool.id}" aria-label="${escapeHtml(ariaLabel)}" aria-pressed="${selected ? "true" : "false"}" title="${escapeHtml(ariaLabel)}">
      <span class="tool-swatch-card ${swatchBgClass}" aria-hidden="true">
        ${toolSwatchSvg(tool.id, state.selectedColor, state.strokeOpacity)}
        ${unlocked ? "" : `<span class="tool-swatch-lock">${lockIconSvg(10)}</span>`}
      </span>
      <span class="tool-chip-label">${escapeHtml(tool.shortName)}</span>
    </button>`;
  }).join("");
  elToolRow.querySelectorAll(".tool-chip").forEach((btn) => {
    btn.onclick = () => selectTool(toolById(btn.dataset.tool));
  });

  // Drafting Guide picker inside Drafting Kit tab (bespoke icons — works with any active brush)
  if (elGuideSection && elGuideRow) {
    elGuideSection.classList.toggle("hidden", !showingDrafting);
    if (showingDrafting) {
      const currentGuide = state.activeGuide?.type || null;
      elGuideRow.innerHTML = [
        `<button type="button" class="stencil-chip none-chip ${!currentGuide ? "selected" : ""}" data-guide="" title="No drafting guide" aria-label="No drafting guide" aria-pressed="${!currentGuide ? "true" : "false"}">${draftingGuideIconSvg(null, 17)}</button>`,
        ...DRAFTING_GUIDE_TYPES.map(
          (g) => `<button type="button" class="stencil-chip guide-chip ${currentGuide === g.id ? "selected" : ""}" data-guide="${g.id}" title="${escapeHtml(g.displayName)} guide" aria-label="${escapeHtml(g.displayName)} guide" aria-pressed="${currentGuide === g.id ? "true" : "false"}">${draftingGuideIconSvg(g.id, 18)}</button>`
        )
      ].join("");
      elGuideRow.querySelectorAll(".stencil-chip").forEach((btn) => {
        btn.onclick = () => selectDraftingGuide(btn.dataset.guide || null);
      });
    }
  }

  // Stencil picker inside Street Kit tab (bespoke shape icons)
  if (elStencilSection && elStencilRow) {
    elStencilSection.classList.toggle("hidden", !showingStreet);
    if (showingStreet) {
      const currentShape = state.activeStencil?.shape || null;
      elStencilRow.innerHTML = [
        `<button type="button" class="stencil-chip none-chip ${!currentShape ? "selected" : ""}" data-stencil="" title="No stencil" aria-label="No stencil" aria-pressed="${!currentShape ? "true" : "false"}">${stencilShapeIconSvg(null, 17)}</button>`,
        ...STENCIL_SHAPES.map(
          (sh) => `<button type="button" class="stencil-chip ${currentShape === sh.id ? "selected" : ""}" data-stencil="${sh.id}" title="${escapeHtml(sh.displayName)} stencil" aria-label="${escapeHtml(sh.displayName)} stencil" aria-pressed="${currentShape === sh.id ? "true" : "false"}">${stencilShapeIconSvg(sh.id, 18)}</button>`
        )
      ].join("");
      elStencilRow.querySelectorAll(".stencil-chip").forEach((btn) => {
        btn.onclick = () => selectStencilShape(btn.dataset.stencil || null);
      });
    }
  }

  // Floating Active Drafting Guide Quick Bar above bottom dock
  if (elGuideBar) {
    const g = !state.wallGazer && draftingUnlocked ? state.activeGuide : null;
    elGuideBar.classList.toggle("hidden", !g);
    if (g) {
      const guideMeta = DRAFTING_GUIDE_TYPES.find((item) => item.id === g.type) || DRAFTING_GUIDE_TYPES[0];
      const metric = g.type === "compass" ? `R ${Math.round(g.size)}` : `${Math.round(g.rotation)}°`;
      const showRotate = g.type !== "compass";
      elGuideBar.innerHTML = `
        <span class="stencil-bar-label">${draftingGuideIconSvg(guideMeta.id, 15)}<span>${escapeHtml(guideMeta.displayName)} · ${metric}</span></span>
        <button class="stencil-bar-btn" id="btn-guide-smaller" title="Smaller guide">−</button>
        <button class="stencil-bar-btn" id="btn-guide-larger" title="Larger guide">+</button>
        ${showRotate ? `<button class="stencil-bar-btn" id="btn-guide-rot-l" title="Rotate left 15°">↺</button>` : ""}
        ${showRotate ? `<button class="stencil-bar-btn" id="btn-guide-rot-r" title="Rotate right 15°">↻</button>` : ""}
        ${showRotate ? `<button class="stencil-bar-btn guide-accent" id="btn-guide-level" title="Level to 0°">0°</button>` : ""}
        <button class="stencil-bar-btn" id="btn-guide-center" title="Center guide in view">Center</button>
        <button class="stencil-bar-btn danger" id="btn-guide-clear" title="Put away drafting guide">✕</button>
      `;
      document.getElementById("btn-guide-smaller").onclick = () => {
        state.activeGuide = sanitizeDraftingGuide({ ...g, size: g.size * 0.85 });
        renderCanvas();
        renderHUD();
      };
      document.getElementById("btn-guide-larger").onclick = () => {
        state.activeGuide = sanitizeDraftingGuide({ ...g, size: g.size * 1.18 });
        renderCanvas();
        renderHUD();
      };
      if (showRotate) {
        document.getElementById("btn-guide-rot-l").onclick = () => {
          state.activeGuide = sanitizeDraftingGuide({ ...g, rotation: snapAngleWithMagnet(g.rotation - 15) });
          renderCanvas();
          renderHUD();
        };
        document.getElementById("btn-guide-rot-r").onclick = () => {
          state.activeGuide = sanitizeDraftingGuide({ ...g, rotation: snapAngleWithMagnet(g.rotation + 15) });
          renderCanvas();
          renderHUD();
        };
        document.getElementById("btn-guide-level").onclick = () => {
          state.activeGuide = sanitizeDraftingGuide({ ...g, rotation: 0 });
          renderCanvas();
          renderHUD();
        };
      }
      document.getElementById("btn-guide-center").onclick = () => {
        state.activeGuide = sanitizeDraftingGuide({ ...g, cx: state.camera.centerX, cy: state.camera.centerY });
        renderCanvas();
      };
      document.getElementById("btn-guide-clear").onclick = () => {
        state.activeGuide = null;
        activeGuideSnap = null;
        renderCanvas();
        renderHUD();
      };
    }
  }

  // Floating Active Stencil Quick Bar above bottom dock
  if (elStencilBar) {
    const st = !state.wallGazer && streetUnlocked ? state.activeStencil : null;
    elStencilBar.classList.toggle("hidden", !st);
    if (st) {
      const shapeMeta = STENCIL_SHAPES.find((s) => s.id === st.shape) || STENCIL_SHAPES[0];
      elStencilBar.innerHTML = `
        <span class="stencil-bar-label">${stencilShapeIconSvg(shapeMeta.id, 15)}<span>${escapeHtml(shapeMeta.displayName)}</span></span>
        <button class="stencil-bar-btn ${st.invert ? "active" : ""}" id="btn-stencil-invert" title="Invert stencil cutout / shield">${st.invert ? "Shield" : "Invert"}</button>
        <button class="stencil-bar-btn" id="btn-stencil-smaller" title="Smaller stencil">−</button>
        <button class="stencil-bar-btn" id="btn-stencil-larger" title="Larger stencil">+</button>
        <button class="stencil-bar-btn" id="btn-stencil-rot-l" title="Rotate left 15°">↺</button>
        <button class="stencil-bar-btn" id="btn-stencil-rot-r" title="Rotate right 15°">↻</button>
        <button class="stencil-bar-btn" id="btn-stencil-center" title="Center stencil in view">Center</button>
        <button class="stencil-bar-btn danger" id="btn-stencil-clear" title="Lift stencil">✕</button>
      `;
      document.getElementById("btn-stencil-invert").onclick = () => {
        state.activeStencil = sanitizeStencil({ ...st, invert: !st.invert });
        renderCanvas();
        renderHUD();
      };
      document.getElementById("btn-stencil-smaller").onclick = () => {
        state.activeStencil = sanitizeStencil({ ...st, size: st.size * 0.84 });
        renderCanvas();
      };
      document.getElementById("btn-stencil-larger").onclick = () => {
        state.activeStencil = sanitizeStencil({ ...st, size: st.size * 1.19 });
        renderCanvas();
      };
      document.getElementById("btn-stencil-rot-l").onclick = () => {
        state.activeStencil = sanitizeStencil({ ...st, rotation: st.rotation - 15 });
        renderCanvas();
      };
      document.getElementById("btn-stencil-rot-r").onclick = () => {
        state.activeStencil = sanitizeStencil({ ...st, rotation: st.rotation + 15 });
        renderCanvas();
      };
      document.getElementById("btn-stencil-center").onclick = () => {
        state.activeStencil = sanitizeStencil({ ...st, cx: state.camera.centerX, cy: state.camera.centerY });
        renderCanvas();
      };
      document.getElementById("btn-stencil-clear").onclick = () => {
        state.activeStencil = null;
        renderCanvas();
        renderHUD();
      };
    }
  }
}

function clearUnlockCelebrationIfUsed({ tool = null, colorArgb = null, stencil = null, guide = null } = {}) {
  if (!state.newlyUnlockedTool && !state.newlyUnlockedMasterPigments) return false;
  const unlocked = state.newlyUnlockedTool;
  const includesMaster = Boolean(state.newlyUnlockedMasterPigments || unlocked?.id === "gouache_paint");
  let matched = false;
  if (unlocked) {
    if (unlocked.isSecretKit && (tool?.isSecretKit || Boolean(stencil))) {
      matched = true;
    } else if (unlocked.isDraftingKit && (tool?.isDraftingKit || Boolean(guide))) {
      matched = true;
    } else if (tool && tool.id === unlocked.id) {
      matched = true;
    }
  }
  if (includesMaster && colorArgb != null && isMasterPigment(colorArgb)) {
    matched = true;
  }
  if (!matched) return false;
  state.newlyUnlockedTool = null;
  state.newlyUnlockedMasterPigments = false;
  if (elUnlockBanner) elUnlockBanner.dataset.renderKey = "";
  return true;
}

function selectDraftingGuide(typeId) {
  const p = activeProfile();
  if (!typeId) {
    state.activeGuide = null;
    activeGuideSnap = null;
    renderCanvas();
    renderHUD();
    return;
  }
  if (isCurrentSpaceReadOnly()) return;
  if (!allToolsUnlockedInCurrentSpace() && !isDraftingKitUnlocked(p.totalStrokes)) return;
  const clampedZoom = Math.max(0.35, Math.min(3, state.camera.zoom));
  const defaultSize =
    typeId === "ruler"
      ? Math.max(110, Math.min(340, 210 / clampedZoom))
      : typeId === "protractor"
        ? Math.max(84, Math.min(260, 145 / clampedZoom))
        : Math.max(60, Math.min(240, 120 / clampedZoom));
  state.activeStencil = null;
  state.activeGuide = sanitizeDraftingGuide({
    type: typeId,
    cx: state.activeGuide ? state.activeGuide.cx : state.camera.centerX,
    cy: state.activeGuide ? state.activeGuide.cy : state.camera.centerY,
    size: defaultSize,
    rotation: 0
  });
  activeGuideSnap = null;
  state.mode = "draw";
  clearUnlockCelebrationIfUsed({ guide: state.activeGuide });
  studioAudio.playStencilTap();
  renderCanvas();
  renderHUD();
}

function selectStencilShape(shapeId) {
  const p = activeProfile();
  if (!shapeId) {
    state.activeStencil = null;
    renderCanvas();
    renderHUD();
    return;
  }
  if (isCurrentSpaceReadOnly()) return;
  if (!allToolsUnlockedInCurrentSpace() && !isStreetKitUnlocked(p.totalStrokes)) return;
  const defaultRadius = Math.max(48, Math.min(320, 130 / Math.max(0.35, Math.min(3, state.camera.zoom))));
  state.activeGuide = null;
  activeGuideSnap = null;
  state.activeStencil = sanitizeStencil(
    state.activeStencil
      ? { ...state.activeStencil, shape: shapeId }
      : {
          shape: shapeId,
          cx: state.camera.centerX,
          cy: state.camera.centerY,
          size: defaultRadius,
          rotation: 0,
          invert: false
        }
  );
  state.mode = "draw";
  clearUnlockCelebrationIfUsed({ stencil: state.activeStencil });
  if (shapeId) {
    studioAudio.playStencilTap();
  }
  renderCanvas();
  renderHUD();
}

function updateResetMediumButton() {
  if (!elResetMediumBtn) return;
  const customized = isMediumCustomized(
    state.selectedTool,
    state.strokeWidth,
    state.strokeOpacity,
    state.selectedBlendMode
  );
  elResetMediumBtn.disabled = !customized;
  elResetMediumBtn.title = customized
    ? `Reset ${state.selectedTool.displayName} to defaults`
    : `${state.selectedTool.displayName} is already at defaults`;
}

function saveCurrentMediumSettings() {
  saveMediumSettings(
    state.selectedTool,
    state.strokeWidth,
    state.strokeOpacity,
    state.selectedBlendMode
  );
  updateResetMediumButton();
}

function resetCurrentMediumDefaults() {
  const tool = state.selectedTool;
  if (!tool) return;
  if (tool.id in mediumSettingsMap) {
    delete mediumSettingsMap[tool.id];
    persistMediumSettingsMap();
  }
  state.strokeWidth = tool.defaultWidth;
  state.strokeOpacity = tool.defaultOpacity;
  state.selectedBlendMode = "normal";
  showNotice(`Reset ${tool.displayName} to defaults.`);
  renderHUD();
}

function selectTool(tool) {
  const p = activeProfile();
  const unlocked = allToolsUnlockedInCurrentSpace() || isToolUnlocked(tool, p.totalStrokes, p.activeDays);
  if (!unlocked) {
    const reqText = tool.isSecretKit || tool.isDraftingKit || tool.requiredDays <= 0
      ? `${tool.requiredStrokes} saved strokes`
      : `${tool.requiredStrokes} strokes or ${tool.requiredDays} active days`;
    showNotice(`Unlock ${tool.displayName} with ${reqText}.`);
    return;
  }
  const changed = state.selectedTool?.id !== tool.id;
  state.selectedTool = tool;
  if (tool.isSecretKit) {
    state.activeKitTab = "street";
    if (changed) studioAudio.playCanRattle();
  } else if (tool.isDraftingKit) {
    state.activeKitTab = "drafting";
    if (changed) studioAudio.playStudioTick();
  } else if (changed) {
    studioAudio.playStudioTick();
  }
  clearUnlockCelebrationIfUsed({ tool });
  // Restore remembered tip size, opacity, and blend mode for this medium while keeping pigment color persistent
  applyMediumSettings(tool);
  if (!isCurrentSpaceReadOnly()) state.mode = "draw";
  if (!isInPrivateStudio()) {
    if (state.user && state.cloudProfile) {
      scheduleCloudPreferencePatch({ selectedTool: tool.id });
    } else {
      localStore.profile.selectedTool = tool.id;
      saveLocalStore(localStore);
    }
  }
  renderHUD();
}

function selectColor(argb) {
  const p = activeProfile();
  const unlocked = allToolsUnlockedInCurrentSpace() || isMasterPaletteUnlocked(p.totalStrokes, p.activeDays);
  if (isMasterPigment(argb) && !unlocked) {
    showNotice("Unlock all 6 drawing tools (85 strokes or 7 active days) to use Master Pigments.");
    return false;
  }
  state.selectedColor = argb;
  clearUnlockCelebrationIfUsed({ colorArgb: argb });
  if (!isCurrentSpaceReadOnly()) state.mode = "draw";
  if (!isInPrivateStudio()) {
    if (state.user && state.cloudProfile) {
      scheduleCloudPreferencePatch({ selectedColor: argb });
    } else {
      localStore.profile.selectedColor = argb;
      saveLocalStore(localStore);
    }
  }
  renderHUD();
  return true;
}

function selectBlendMode(modeId) {
  const valid = BLEND_MODES.some((m) => m.id === modeId) ? modeId : "normal";
  state.selectedBlendMode = valid;
  saveCurrentMediumSettings();
  if (!isCurrentSpaceReadOnly()) state.mode = "draw";
  renderHUD();
}

async function handleToggleAdmire(stroke) {
  if (!stroke || !stroke.id) return;
  if (!state.user) {
    openSignInModal("admire");
    return;
  }
  if (stroke.userId === state.user.uid) {
    showNotice("You can only admire other artists' strokes.");
    return;
  }
  const currentlyAdmired = state.admiredStrokeIds.has(stroke.id);
  try {
    const nowAdmired = await cloud.toggleAdmire(state.user.uid, stroke, currentlyAdmired);
    const prevCount = state.admireCountByStroke.get(stroke.id) || 0;
    const nextCount = nowAdmired === currentlyAdmired
      ? (nowAdmired ? Math.max(1, prevCount) : prevCount)
      : (nowAdmired ? prevCount + 1 : Math.max(0, prevCount - 1));
    state.admireCountByStroke.set(stroke.id, nextCount);
    if (nowAdmired) {
      state.admiredStrokeIds.add(stroke.id);
    } else {
      state.admiredStrokeIds.delete(stroke.id);
    }
    state.strokeAdmireCache.set(stroke.id, {
      count: nextCount,
      admiredByMe: nowAdmired,
      uid: state.user.uid,
      fetchedAtMs: Date.now()
    });
    if (stroke.userId) {
      state.artistAdmireCache.delete(stroke.userId);
    }
    showNotice(nowAdmired ? "Sent a quiet admire ♥" : "Removed admire");
    renderHUD();
  } catch (err) {
    showNotice(err?.message || "Unable to update admire right now.");
  }
}

async function pinSpotAt(label, x, y, zoom) {
  const sx = sectorCoord(x);
  const sy = sectorCoord(y);
  const cleanLabel = String(label || "").trim().replace(/\s+/g, " ").slice(0, 32) || `Sector (${sx}, ${sy})`;
  const activeStudio = activePrivateStudio();
  if (activeStudio && state.user) {
    if (isCurrentSpaceReadOnly()) {
      showNotice("Cannot pin corners in a read-only studio.");
      return;
    }
    try {
      await cloud.addStudioBookmark(activeStudio.id, state.user.uid, cleanLabel, x, y, zoom);
      state.showPinComposer = false;
      showNotice(`Pinned studio corner "${cleanLabel}"`);
      if (state.activeModal === "atlas") renderModal();
    } catch (err) {
      showNotice(err?.message || "Unable to pin studio corner.");
    }
    return;
  }
  if (state.user) {
    try {
      await cloud.addBookmark(state.user.uid, cleanLabel, x, y, zoom);
      state.showPinComposer = false;
      showNotice(`Pinned corner "${cleanLabel}"`);
      if (state.activeModal === "atlas") renderModal();
    } catch (err) {
      showNotice(err?.message || "Unable to pin corner.");
    }
  } else {
    const corner = {
      id: `bm_${Date.now()}_${Math.floor(1000 + Math.random() * 8999)}`,
      label: cleanLabel,
      x,
      y,
      zoom,
      chunkId: chunkIdFor(x, y)
    };
    localStore.bookmarks = [corner, ...localStore.bookmarks].slice(0, 30);
    saveLocalStore(localStore);
    state.showPinComposer = false;
    showNotice(`Pinned corner "${cleanLabel}"`);
    if (state.activeModal === "atlas") renderModal();
  }
}

async function pinCurrentCorner(label) {
  return pinSpotAt(label, state.camera.centerX, state.camera.centerY, state.camera.zoom);
}

async function renameCornerById(bookmarkId, newLabel) {
  const cleanLabel = String(newLabel || "").trim().replace(/\s+/g, " ").slice(0, 32);
  if (!cleanLabel) {
    if (state.activeModal === "atlas") renderModal();
    return false;
  }
  const activeStudio = activePrivateStudio();
  if (activeStudio && state.user) {
    if (isCurrentSpaceReadOnly()) {
      showNotice("Cannot edit corners in a read-only studio.");
      if (state.activeModal === "atlas") renderModal();
      return false;
    }
    const prevBookmarks = state.studioBookmarks;
    state.studioBookmarks = state.studioBookmarks.map((b) => (b.id === bookmarkId ? { ...b, label: cleanLabel } : b));
    try {
      await cloud.updateStudioBookmarkLabel(activeStudio.id, bookmarkId, cleanLabel);
      showNotice(`Renamed spot to "${cleanLabel}"`);
      return true;
    } catch (err) {
      state.studioBookmarks = prevBookmarks;
      showNotice(err?.message || "Unable to rename studio bookmark.");
      if (state.activeModal === "atlas") renderModal();
      return false;
    }
  }
  if (state.user) {
    const prevBookmarks = state.cloudBookmarks;
    state.cloudBookmarks = state.cloudBookmarks.map((b) => (b.id === bookmarkId ? { ...b, label: cleanLabel } : b));
    try {
      await cloud.updateBookmarkLabel(state.user.uid, bookmarkId, cleanLabel);
      showNotice(`Renamed spot to "${cleanLabel}"`);
      return true;
    } catch (err) {
      state.cloudBookmarks = prevBookmarks;
      showNotice(err?.message || "Unable to rename bookmark.");
      if (state.activeModal === "atlas") renderModal();
      return false;
    }
  }
  let changed = false;
  localStore.bookmarks = localStore.bookmarks.map((b) => {
    if (b.id === bookmarkId) {
      changed = true;
      return { ...b, label: cleanLabel };
    }
    return b;
  });
  if (changed) {
    saveLocalStore(localStore);
    showNotice(`Renamed spot to "${cleanLabel}"`);
    return true;
  }
  return false;
}

async function deleteCornerById(bookmarkId) {
  const activeStudio = activePrivateStudio();
  if (activeStudio && state.user) {
    if (isCurrentSpaceReadOnly()) {
      showNotice("Cannot remove corners in a read-only studio.");
      return;
    }
    try {
      await cloud.deleteStudioBookmark(activeStudio.id, bookmarkId);
      state.studioBookmarks = state.studioBookmarks.filter((b) => b.id !== bookmarkId);
      showNotice("Removed pinned spot");
      if (state.activeModal === "atlas") renderModal();
    } catch (err) {
      showNotice(err?.message || "Unable to remove studio bookmark.");
    }
    return;
  }
  if (state.user) {
    try {
      await cloud.deleteBookmark(state.user.uid, bookmarkId);
      state.cloudBookmarks = state.cloudBookmarks.filter((b) => b.id !== bookmarkId);
      showNotice("Removed pinned spot");
      if (state.activeModal === "atlas") renderModal();
    } catch (err) {
      showNotice(err?.message || "Unable to remove bookmark.");
    }
  } else {
    const prevLen = localStore.bookmarks.length;
    localStore.bookmarks = localStore.bookmarks.filter((b) => b.id !== bookmarkId);
    if (localStore.bookmarks.length !== prevLen) {
      saveLocalStore(localStore);
      showNotice("Removed pinned spot");
      if (state.activeModal === "atlas") renderModal();
    }
  }
}

async function manualRefreshWall() {
  if (!cloud.configured || !cloud.initialized || state.isRefreshingWall) return;
  state.isRefreshingWall = true;
  renderHUD();
  try {
    const activeStudio = activePrivateStudio();
    if (activeStudio) {
      const { strokes, isBootstrap } = await cloud.fetchStudioStrokesDeltaOnce(
        activeStudio.id,
        state.studioWatermarkMs,
        state.user ? state.user.uid : null
      );
      ingestStudioStrokeDelta(activeStudio.id, { addedOrModified: strokes, removedIds: [], isBootstrap });
      showNotice(`${activeStudio.name} up to date · ${state.studioStrokes.length} strokes`);
    } else {
      await fetchCdnWallSeedIfNeeded(true);
      const { strokes, removedIds = [], isBootstrap } = await cloud.fetchPublicWallDeltaOnce(
        state.wallWatermarkMs,
        state.user ? state.user.uid : null
      );
      ingestCloudStrokeDelta({ addedOrModified: strokes, removedIds, isBootstrap });
      showNotice(`Wall up to date · ${state.mergedCloudStrokes.length} strokes`);
    }
  } catch (err) {
    showNotice(formatCloudError(err, "Unable to refresh wall right now."));
  } finally {
    state.isRefreshingWall = false;
    renderCanvas();
    renderHUD();
  }
}

async function blockArtist(targetUid, displayName) {
  if (!state.user || !state.cloudProfile) return;
  const next = Array.from(new Set([...(state.cloudProfile.blockedUserIds || []), targetUid]));
  try {
    await cloud.updateSafety(state.user.uid, { blockedUserIds: next });
    state.inspectedArtist = null;
    state.inspectedStroke = null;
    showNotice(`Hid ${sanitizeCustomArtistName(displayName, "Wall Artist")} — their drawings are hidden from your wall.`);
    if (state.activeModal === "safety") renderModal();
  } catch (err) {
    showNotice(err?.message || "Unable to hide artist.");
  }
}

async function unblockArtist(targetUid) {
  if (!state.user || !state.cloudProfile) return;
  const next = (state.cloudProfile.blockedUserIds || []).filter((id) => id !== targetUid);
  try {
    await cloud.updateSafety(state.user.uid, { blockedUserIds: next });
    showNotice("Artist unhidden — their drawings are visible again.");
    if (state.activeModal === "safety") renderModal();
  } catch (err) {
    showNotice(err?.message || "Unable to unhide artist.");
  }
}

function purgeStrokeIdsFromLocalWallCache(ids) {
  if (!ids || !ids.length) return;
  recordDeletedSnapshotStrokesByIds(ids);
  for (const id of ids) state.deletedCloudStrokeIds.add(id);
  for (const [k, list] of state.sectorCache.entries()) {
    state.sectorCache.set(k, list.filter((s) => !state.deletedCloudStrokeIds.has(s.id)));
  }
  state.cloudStrokes = state.cloudStrokes.filter((s) => !state.deletedCloudStrokeIds.has(s.id));
  state.activeSectorStrokes = state.activeSectorStrokes.filter((s) => !state.deletedCloudStrokeIds.has(s.id));
  rebuildMergedCloudStrokes();
  invalidateAtlasSectorCache();
  markWallCacheDirty({ deletes: Array.from(ids) });
  scheduleSaveStrokeCache();
  renderCanvas();
  renderHUD();
}

async function handleModDeleteStroke(strokeId, authorName) {
  if (!canModerate() || !strokeId) return;
  try {
    await cloud.moderatorDeleteStroke(strokeId);
    purgeStrokeIdsFromLocalWallCache([strokeId]);
    if (state.inspectedStroke?.id === strokeId || state.selectedArea?.strokeIds?.has(strokeId)) {
      clearCanvasSelection();
      renderCanvas();
      renderHUD();
    }
    showNotice(`Deleted stroke by ${sanitizeCustomArtistName(authorName, "Wall Artist")}.`);
  } catch (err) {
    showNotice(err?.message || "Unable to delete stroke.");
  }
}

async function handleDeleteSelectedStrokes(strokesToDelete) {
  if (!strokesToDelete || strokesToDelete.length === 0) return;
  const ids = strokesToDelete.map((s) => s.id).filter(Boolean);
  if (ids.length === 0) return;
  try {
    const activeStudio = activePrivateStudio();
    if (activeStudio && state.user) {
      if (isCurrentSpaceReadOnly() && !isAdminUser()) {
        showNotice("This studio is currently read-only.");
        return;
      }
      await cloud.deletePrivateStrokesByIds(activeStudio.id, ids);
      const idSet = new Set(ids);
      state.studioStrokes = state.studioStrokes.filter((s) => !idSet.has(s.id));
      saveStudioCache(activeStudio.id, state.studioStrokes, state.studioWatermarkMs);
    } else if (state.user) {
      const deleteReason =
        canModerate() && strokesToDelete.some((s) => s.userId && s.userId !== state.user.uid)
          ? "mod_delete"
          : "owner_delete";
      await cloud.deleteStrokesByIds(ids, deleteReason);
      purgeStrokeIdsFromLocalWallCache(ids);
    } else {
      const idSet = new Set(ids);
      localStore.strokes = localStore.strokes.filter((s) => !idSet.has(s.id));
      localStore.publishedIds = localStore.publishedIds.filter((id) => !idSet.has(id));
      saveLocalStore(localStore);
    }
    clearCanvasSelection();
    renderCanvas();
    renderHUD();
    showNotice(`Deleted ${ids.length} selected stroke${ids.length === 1 ? "" : "s"}.`);
  } catch (err) {
    showNotice(err?.message || "Unable to delete selected strokes.");
  }
}

async function handleModResolveReport(report, alsoDeleteStroke) {
  if (!canModerate() || !report?.id) return;
  try {
    if (alsoDeleteStroke && report.strokeId) {
      try {
        await cloud.moderatorDeleteStroke(report.strokeId);
        purgeStrokeIdsFromLocalWallCache([report.strokeId]);
      } catch {
        // Stroke may already have been deleted; continue resolving report
      }
    }
    await cloud.moderatorDismissReport(report.id);
    showNotice(alsoDeleteStroke ? "Stroke removed & report resolved." : "Report dismissed.");
  } catch (err) {
    showNotice(err?.message || "Unable to resolve report.");
  }
}

async function handleModPurgeArtistStrokes(targetUid, artistName) {
  if (!canModerate() || !targetUid) return;
  const safeName = sanitizeCustomArtistName(artistName, "Wall Artist");
  try {
    const deletedIds = await cloud.moderatorDeleteArtistStrokes(targetUid, 50);
    if (!deletedIds.length) {
      showNotice(`No public strokes found for ${safeName}.`);
    } else {
      purgeStrokeIdsFromLocalWallCache(deletedIds);
      showNotice(`Removed ${deletedIds.length} stroke${deletedIds.length === 1 ? "" : "s"} by ${safeName}.`);
    }
  } catch (err) {
    showNotice(err?.message || "Unable to remove artist's strokes.");
  }
}

async function handleAdminAdjustQuota(targetUid, nextExtraQuota, artistName) {
  if (!isAdminUser() || !targetUid) return;
  const clamped = Math.max(0, Math.min(MAX_EXTRA_HOURLY_QUOTA, Math.floor(Number(nextExtraQuota) || 0)));
  const safeName = sanitizeCustomArtistName(artistName, "Wall Artist");
  try {
    await cloud.adminUpdateUserQuota(targetUid, { extraHourlyQuota: clamped, resetCurrentHour: false });
    showNotice(
      clamped > 0
        ? `${safeName} hourly quota set to ${MAX_STROKES_PER_HOUR + clamped}/hr (+${clamped} bonus).`
        : `${safeName} hourly quota reset to base (${MAX_STROKES_PER_HOUR}/hr).`
    );
  } catch (err) {
    showNotice(err?.message || "Unable to update hourly quota.");
  }
}

async function handleAdminRefillHour(targetUid, artistName) {
  if (!isAdminUser() || !targetUid) return;
  const safeName = sanitizeCustomArtistName(artistName, "Wall Artist");
  try {
    await cloud.adminUpdateUserQuota(targetUid, { resetCurrentHour: true });
    showNotice(`Refilled ${safeName}'s hourly stroke counter to 0.`);
  } catch (err) {
    showNotice(err?.message || "Unable to refill hourly strokes.");
  }
}

async function handleAdminSetStaffRole(targetUid, artistName, role) {
  if (!isAdminUser() || !state.user || !targetUid) return;
  const safeName = sanitizeCustomArtistName(artistName, "Wall Artist");
  try {
    await cloud.adminSetStaffRole(state.user.uid, targetUid, safeName, role);
    if (role === "admin") showNotice(`${safeName} promoted to Admin.`);
    else if (role === "moderator") showNotice(`${safeName} appointed as Moderator.`);
    else showNotice(`Removed staff role from ${safeName}.`);
  } catch (err) {
    showNotice(err?.message || "Unable to update staff role.");
  }
}

async function handleAdminUpdateLeaseSlots(targetUid, nextSlots, artistName) {
  if (!isAdminUser() || !targetUid) return;
  const clamped = Math.max(0, Math.min(MAX_STUDIO_LEASE_SLOTS, Math.floor(Number(nextSlots) || 0)));
  const safeName = sanitizeCustomArtistName(artistName, "Wall Artist");
  try {
    await cloud.adminUpdateUserLeaseSlots(targetUid, clamped);
    showNotice(`${safeName} Private Studio lease slots set to ${clamped}.`);
  } catch (err) {
    showNotice(err?.message || "Unable to update studio lease slots.");
  }
}

async function handleAdminSetStudioLeaseStatus(studio, nextStatus) {
  if (!isAdminUser() || !studio?.id) return;
  try {
    await cloud.adminSetStudioLeaseStatus(studio.id, nextStatus, 90);
    showNotice(
      nextStatus === "grace"
        ? `"${studio.name}" moved to 90-day read-only grace period.`
        : `"${studio.name}" reactivated.`
    );
  } catch (err) {
    showNotice(err?.message || "Unable to update studio lease status.");
  }
}

async function refreshArtistAlertStatus() {
  if (!isAdminUser()) return;
  try {
    state.artistAlertStatus = await cloud.fetchArtistAlertStatus();
    if (state.activeModal === "admin") renderModal({ liveUpdate: true });
  } catch {
    // Ignore if doc hasn't been initialized yet
  }
}

function computeOtherArtists() {
  if (!state.user) return [];
  const currentChunk = chunkIdFor(state.camera.centerX, state.camera.centerY);
  const grouped = new Map();
  for (const s of activeStrokes()) {
    if (!s.userId || s.userId === state.user.uid) continue;
    if (!grouped.has(s.userId)) grouped.set(s.userId, []);
    grouped.get(s.userId).push(s);
  }
  return Array.from(grouped.entries())
    .map(([uid, list]) => {
      const latest = list[list.length - 1];
      return {
        userId: uid,
        authorName: sanitizeCustomArtistName(latest.authorName, "Wall Artist"),
        latestStrokeId: latest.id,
        latestChunkId: latest.chunkId,
        strokeCount: list.length,
        isInCurrentSector: list.some((s) => s.chunkId === currentChunk),
        previewStrokes: list.slice(-80),
        focusCenterX: (latest.minX + latest.maxX) * 0.5,
        focusCenterY: (latest.minY + latest.maxY) * 0.5
      };
    })
    .sort((a, b) => Number(b.isInCurrentSector) - Number(a.isInCurrentSector) || b.strokeCount - a.strokeCount);
}

// --- Wall Archive (12-Hour 4K Snapshots + Instant 4K Export) ---
async function fetchWallArchive() {
  state.archiveLoading = true;
  state.archiveError = null;
  if (state.activeModal === "archive") renderModal();
  try {
    const res = await fetch(`./archive/index.json?t=${Date.now()}`, { cache: "no-store" });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    state.archiveManifest = {
      updatedAt: data?.updatedAt || null,
      intervalHours: Number(data?.intervalHours || 12),
      resolution: data?.resolution || "3840x2160",
      snapshots: Array.isArray(data?.snapshots) ? data.snapshots : []
    };
  } catch (err) {
    state.archiveError = err?.message || "Unable to load archive manifest.";
  } finally {
    state.archiveLoading = false;
    if (state.activeModal === "archive") renderModal();
  }
}

function formatArchiveTimestamp(iso) {
  if (!iso) return "Unknown time";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    year: "numeric",
    hour: "numeric",
    minute: "2-digit"
  });
}

function computeArchiveCamera4K(strokes, width, height) {
  if (!strokes.length) {
    return { centerX: 0, centerY: 0, zoom: 1.0 };
  }
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;
  for (const s of strokes) {
    const pad = Math.max(12, Number(s.strokeWidth || 6) * 2.2);
    if (Number.isFinite(s.minX)) minX = Math.min(minX, s.minX - pad);
    if (Number.isFinite(s.minY)) minY = Math.min(minY, s.minY - pad);
    if (Number.isFinite(s.maxX)) maxX = Math.max(maxX, s.maxX + pad);
    if (Number.isFinite(s.maxY)) maxY = Math.max(maxY, s.maxY + pad);
  }
  if (!Number.isFinite(minX) || !Number.isFinite(maxX)) {
    return { centerX: 0, centerY: 0, zoom: 1.0 };
  }
  const spanX = Math.max(360, maxX - minX);
  const spanY = Math.max(202.5, maxY - minY);
  const margin = 0.06;
  const usableW = width * (1 - margin * 2);
  const usableH = height * (1 - margin * 2);
  const zoom = Math.max(0.0002, Math.min(6.0, Math.min(usableW / spanX, usableH / spanY)));
  return {
    centerX: (minX + maxX) * 0.5,
    centerY: (minY + maxY) * 0.5,
    zoom
  };
}

function exportCurrentWall4K() {
  if (state.exporting4k) return;
  state.exporting4k = true;
  if (state.activeModal === "archive") renderModal();

  setTimeout(() => {
    let offscreen = null;
    const releaseOffscreen = () => {
      if (offscreen) {
        offscreen.width = 0;
        offscreen.height = 0;
        offscreen = null;
      }
    };
    try {
      const width = 3840;
      const height = 2160;
      const strokes = activeStrokes();
      offscreen = document.createElement("canvas");
      offscreen.width = width;
      offscreen.height = height;
      const octx = offscreen.getContext("2d");
      if (!octx) {
        releaseOffscreen();
        state.exporting4k = false;
        if (state.activeModal === "archive") renderModal();
        showNotice("Unable to initialize 4K export canvas on this browser.");
        return;
      }
      const camera = computeArchiveCamera4K(strokes, width, height);

      drawInfiniteWallSurface(octx, width, height, camera, true, "none", false, activeSurfaceTone());
      for (const stroke of strokes) {
        drawStrokeTactile(octx, stroke, width, height, camera, 2.6);
      }

      // Subtle archival stamp in bottom-right corner
      const nowIso = new Date().toISOString();
      const stampText = `PubWall 4K Snapshot · ${nowIso.slice(0, 16).replace("T", " ")} UTC · ${strokes.length} stroke${strokes.length === 1 ? "" : "s"}`;
      octx.save();
      octx.font = "600 26px system-ui, -apple-system, sans-serif";
      const textWidth = octx.measureText(stampText).width;
      const padX = 24;
      const pillW = textWidth + padX * 2;
      const pillH = 54;
      const pillX = width - pillW - 44;
      const pillY = height - pillH - 40;
      octx.fillStyle = "rgba(29, 24, 21, 0.78)";
      octx.beginPath();
      if (typeof octx.roundRect === "function") {
        octx.roundRect(pillX, pillY, pillW, pillH, 27);
      } else {
        octx.rect(pillX, pillY, pillW, pillH);
      }
      octx.fill();
      octx.fillStyle = "#FBF8F2";
      octx.textBaseline = "middle";
      octx.fillText(stampText, pillX + padX, pillY + pillH * 0.5);
      octx.restore();

      const fileStamp = nowIso.slice(0, 16).replace(/[-:]/g, "").replace("T", "-");
      const filename = `pubwall-4k-${fileStamp}.png`;

      const finish = () => {
        releaseOffscreen();
        state.exporting4k = false;
        if (state.activeModal === "archive") renderModal();
        showNotice("Saved 4K (3840×2160) wall snapshot!");
      };

      if (typeof offscreen.toBlob === "function") {
        offscreen.toBlob((blob) => {
          releaseOffscreen();
          if (blob) {
            const url = URL.createObjectURL(blob);
            const a = document.createElement("a");
            a.href = url;
            a.download = filename;
            document.body.appendChild(a);
            a.click();
            a.remove();
            setTimeout(() => URL.revokeObjectURL(url), 4000);
          }
          finish();
        }, "image/png");
      } else {
        const a = document.createElement("a");
        a.href = offscreen.toDataURL("image/png");
        releaseOffscreen();
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        finish();
      }
    } catch (err) {
      releaseOffscreen();
      state.exporting4k = false;
      if (state.activeModal === "archive") renderModal();
      showNotice(err?.message || "Unable to export 4K snapshot on this browser.");
    }
  }, 40);
}

function getPostcardOptions() {
  return {
    frame: ["archival", "gallery_dark", "studio_polaroid", "borderless"].includes(state.postcardFrame)
      ? state.postcardFrame
      : "archival",
    showBrand: Boolean(state.postcardShowBrand),
    showCoords: Boolean(state.postcardShowCoords),
    showDate: Boolean(state.postcardShowDate),
    showArtists: Boolean(state.postcardShowArtists)
  };
}

function savePostcardPreferences() {
  try {
    localStorage.setItem(POSTCARD_PREFS_KEY, JSON.stringify(getPostcardOptions()));
  } catch {}
}

function renderPostcardToCanvas(targetCanvas, opts = getPostcardOptions()) {
  const cardW = targetCanvas.width || 1600;
  const cardH = targetCanvas.height || 1200;
  const unit = cardW / 1600;
  const octx = targetCanvas.getContext("2d");
  if (!octx) return false;

  const frame = opts.frame || "archival";
  const hasAnyMeta = Boolean(opts.showBrand || opts.showCoords || opts.showDate || opts.showArtists);

  let outerPad = 54 * unit;
  let bevelPad = 14 * unit;
  let footerH = hasAnyMeta ? 132 * unit : outerPad + bevelPad;
  if (frame === "studio_polaroid") {
    outerPad = 36 * unit;
    bevelPad = 0;
    footerH = hasAnyMeta ? 156 * unit : 36 * unit;
  } else if (frame === "borderless") {
    outerPad = 0;
    bevelPad = 0;
    footerH = 0;
  }
  const pad = outerPad + bevelPad;
  const artW = cardW - pad * 2;
  const artH = cardH - pad - footerH;

  // Frame surround & archival matting
  if (frame === "archival") {
    const matGrad = octx.createLinearGradient(0, 0, cardW, cardH);
    matGrad.addColorStop(0, "#FAF6EE");
    matGrad.addColorStop(1, "#F2EAE0");
    octx.fillStyle = matGrad;
    octx.fillRect(0, 0, cardW, cardH);

    octx.strokeStyle = "rgba(110, 96, 82, 0.22)";
    octx.lineWidth = 2 * unit;
    octx.strokeRect(20 * unit, 20 * unit, cardW - 40 * unit, cardH - 40 * unit);

    octx.fillStyle = "#EFE7DA";
    octx.fillRect(outerPad, outerPad, cardW - outerPad * 2, artH + bevelPad * 2);
    octx.strokeStyle = "rgba(255, 253, 248, 0.85)";
    octx.lineWidth = 2 * unit;
    octx.strokeRect(outerPad + unit, outerPad + unit, cardW - outerPad * 2 - 2 * unit, artH + bevelPad * 2 - 2 * unit);
  } else if (frame === "gallery_dark") {
    const darkGrad = octx.createLinearGradient(0, 0, cardW, cardH);
    darkGrad.addColorStop(0, "#241E1A");
    darkGrad.addColorStop(1, "#171310");
    octx.fillStyle = darkGrad;
    octx.fillRect(0, 0, cardW, cardH);

    octx.strokeStyle = "rgba(201, 142, 52, 0.34)";
    octx.lineWidth = 2 * unit;
    octx.strokeRect(20 * unit, 20 * unit, cardW - 40 * unit, cardH - 40 * unit);

    octx.fillStyle = "#2E2620";
    octx.fillRect(outerPad, outerPad, cardW - outerPad * 2, artH + bevelPad * 2);
    octx.strokeStyle = "rgba(251, 248, 242, 0.14)";
    octx.lineWidth = 1.6 * unit;
    octx.strokeRect(outerPad + unit, outerPad + unit, cardW - outerPad * 2 - 2 * unit, artH + bevelPad * 2 - 2 * unit);
  } else if (frame === "studio_polaroid") {
    octx.fillStyle = "#FFFFFF";
    octx.fillRect(0, 0, cardW, cardH);
    octx.strokeStyle = "rgba(35, 29, 25, 0.08)";
    octx.lineWidth = 2 * unit;
    octx.strokeRect(1 * unit, 1 * unit, cardW - 2 * unit, cardH - 2 * unit);
  }

  // Compute viewport crop camera
  const worldSpanW = Math.max(100, viewW / state.camera.zoom);
  const worldSpanH = Math.max(100, viewH / state.camera.zoom);
  const postZoom = Math.max(artW / worldSpanW, artH / worldSpanH);
  const postCamera = {
    centerX: state.camera.centerX,
    centerY: state.camera.centerY,
    zoom: postZoom
  };

  // Count visible artists & strokes in frame for optional artist metadata
  const halfWorldW = (artW * 0.5) / postZoom;
  const halfWorldH = (artH * 0.5) / postZoom;
  const minWX = postCamera.centerX - halfWorldW;
  const maxWX = postCamera.centerX + halfWorldW;
  const minWY = postCamera.centerY - halfWorldH;
  const maxWY = postCamera.centerY + halfWorldH;
  const visibleArtistNames = new Set();
  let visibleStrokeCount = 0;

  octx.save();
  octx.beginPath();
  octx.rect(pad, pad, artW, artH);
  octx.clip();
  octx.translate(pad, pad);

  const activeStudio = activePrivateStudio();
  drawInfiniteWallSurface(octx, artW, artH, postCamera, true, "none", false, activeSurfaceTone());
  const strokesList = activeStrokes();
  for (const s of strokesList) {
    drawStrokeTactile(octx, s, artW, artH, postCamera, 1.8 * unit);
    if (opts.showArtists) {
      const bMinX = Number.isFinite(s.minX) ? s.minX : -Infinity;
      const bMaxX = Number.isFinite(s.maxX) ? s.maxX : Infinity;
      const bMinY = Number.isFinite(s.minY) ? s.minY : -Infinity;
      const bMaxY = Number.isFinite(s.maxY) ? s.maxY : Infinity;
      if (bMaxX >= minWX && bMinX <= maxWX && bMaxY >= minWY && bMinY <= maxWY) {
        visibleStrokeCount += 1;
        const name = String(s.authorName || "").trim();
        if (name) visibleArtistNames.add(name);
      }
    }
  }
  octx.restore();

  // Inner frame crisp rules
  if (frame === "archival") {
    octx.strokeStyle = "rgba(35, 29, 25, 0.24)";
    octx.lineWidth = 2.5 * unit;
    octx.strokeRect(pad - unit, pad - unit, artW + 2 * unit, artH + 2 * unit);
    octx.strokeStyle = "rgba(201, 142, 52, 0.34)";
    octx.lineWidth = 1.5 * unit;
    octx.strokeRect(outerPad - 4 * unit, outerPad - 4 * unit, cardW - outerPad * 2 + 8 * unit, artH + bevelPad * 2 + 8 * unit);
  } else if (frame === "gallery_dark") {
    octx.strokeStyle = "rgba(0, 0, 0, 0.55)";
    octx.lineWidth = 2.5 * unit;
    octx.strokeRect(pad - unit, pad - unit, artW + 2 * unit, artH + 2 * unit);
    octx.strokeStyle = "rgba(201, 142, 52, 0.52)";
    octx.lineWidth = 1.6 * unit;
    octx.strokeRect(outerPad - 4 * unit, outerPad - 4 * unit, cardW - outerPad * 2 + 8 * unit, artH + bevelPad * 2 + 8 * unit);
  } else if (frame === "studio_polaroid") {
    octx.strokeStyle = "rgba(35, 29, 25, 0.14)";
    octx.lineWidth = 1.6 * unit;
    octx.strokeRect(pad, pad, artW, artH);
  }

  // Metadata placard / caption overlay
  if (hasAnyMeta) {
    const sx = sectorCoord(state.camera.centerX);
    const sy = sectorCoord(state.camera.centerY);
    const dateLabel = new Date().toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
    const placardTitle = activeStudio ? activeStudio.name : "PubWall";
    const placardSub = activeStudio ? "PRIVATE STUDIO  ·  PUBWALL.ART" : "DRAW TOGETHER.  ·  PUBWALL.ART";
    const coordsLabel = `Sector (${sx}, ${sy})  ·  X ${Math.round(state.camera.centerX)}, Y ${Math.round(state.camera.centerY)}`;
    const artistList = Array.from(visibleArtistNames);
    const artistSummary = !opts.showArtists
      ? ""
      : artistList.length === 1
        ? `By ${artistList[0]}  ·  ${visibleStrokeCount} stroke${visibleStrokeCount === 1 ? "" : "s"}`
        : artistList.length > 1
          ? `${artistList.length} artists  ·  ${visibleStrokeCount} stroke${visibleStrokeCount === 1 ? "" : "s"}`
          : `${visibleStrokeCount} stroke${visibleStrokeCount === 1 ? "" : "s"} in view`;

    const rightLines = [];
    if (opts.showCoords) rightLines.push(coordsLabel);
    const secondaryParts = [];
    if (opts.showDate) secondaryParts.push(dateLabel);
    if (artistSummary) secondaryParts.push(artistSummary);
    if (secondaryParts.length) rightLines.push(secondaryParts.join("  ·  "));

    if (frame === "borderless") {
      // Translucent floating museum caption pill at bottom-left / bottom-right
      const pillParts = [];
      if (opts.showBrand) pillParts.push(activeStudio ? `${placardTitle} · PubWall` : "PubWall.art");
      if (opts.showCoords) pillParts.push(`S(${sx}, ${sy})`);
      if (opts.showDate) pillParts.push(dateLabel);
      if (artistSummary) pillParts.push(artistSummary);
      const pillText = pillParts.join("  ·  ");
      if (pillText) {
        octx.font = `600 ${Math.round(20 * unit)}px system-ui, -apple-system, sans-serif`;
        const textW = octx.measureText(pillText).width;
        const pillPadX = 22 * unit;
        const pillH = 48 * unit;
        const maxPillW = opts.showBrand ? (cardW - 64 * unit) : (cardW - 240 * unit);
        const pillW = Math.min(maxPillW, textW + pillPadX * 2);
        const pillX = 32 * unit;
        const pillY = cardH - 32 * unit - pillH;
        octx.save();
        octx.fillStyle = "rgba(35, 29, 25, 0.78)";
        octx.beginPath();
        octx.roundRect(pillX, pillY, pillW, pillH, 24 * unit);
        octx.fill();
        octx.strokeStyle = "rgba(251, 248, 242, 0.24)";
        octx.lineWidth = 1.5 * unit;
        octx.stroke();
        octx.fillStyle = "#FBF8F2";
        octx.fillText(pillText, pillX + pillPadX, pillY + 31 * unit, pillW - pillPadX * 2);
        octx.restore();
      }
    } else {
      const isDark = frame === "gallery_dark";
      const titleColor = isDark ? "#FBF8F2" : "#231D19";
      const subColor = isDark ? "rgba(251, 248, 242, 0.62)" : "#8C7F72";
      const metaMainColor = isDark ? "#EDE5D8" : "#4A4038";
      const metaSubColor = isDark ? "rgba(237, 229, 216, 0.68)" : "#8C7F72";
      const placardTop = pad + artH + bevelPad + (frame === "studio_polaroid" ? 30 * unit : 22 * unit);
      const baselineY = placardTop + 42 * unit;
      const sideX = frame === "studio_polaroid" ? pad : outerPad;

      if (opts.showBrand) {
        if (frame !== "studio_polaroid") {
          octx.fillStyle = "#C98E34";
          octx.fillRect(sideX, placardTop + 14 * unit, 5 * unit, 36 * unit);
        }
        const textOffset = frame === "studio_polaroid" ? 0 : 20 * unit;
        octx.fillStyle = titleColor;
        octx.font = `700 ${Math.round(33 * unit)}px Georgia, serif`;
        octx.fillText(placardTitle, sideX + textOffset, baselineY - 4 * unit);
        octx.fillStyle = subColor;
        octx.font = `700 ${Math.round(15 * unit)}px system-ui, -apple-system, sans-serif`;
        octx.fillText(placardSub, sideX + textOffset, baselineY + 19 * unit);
      }

      if (rightLines.length > 0) {
        const alignLeft = !opts.showBrand;
        octx.fillStyle = metaMainColor;
        octx.font = `600 ${Math.round(21 * unit)}px system-ui, -apple-system, sans-serif`;
        const topStr = rightLines[0];
        const topX = alignLeft ? sideX : cardW - sideX - octx.measureText(topStr).width;
        octx.fillText(topStr, topX, rightLines.length > 1 ? baselineY - 6 * unit : baselineY + 6 * unit);

        if (rightLines[1]) {
          octx.fillStyle = metaSubColor;
          octx.font = `500 ${Math.round(16 * unit)}px system-ui, -apple-system, sans-serif`;
          const botStr = rightLines[1];
          const botX = alignLeft ? sideX : cardW - sideX - octx.measureText(botStr).width;
          octx.fillText(botStr, botX, baselineY + 18 * unit);
        }
      }
    }
  }

  // Subtle corner watermark whenever the main brand placard/pill is hidden (including Art Only & Full-Bleed)
  if (!opts.showBrand) {
    const tone = activeSurfaceTone();
    const isDarkSurface = tone === "slate" || tone === "blueprint";
    octx.save();
    octx.font = `700 ${Math.round(21 * unit)}px Georgia, serif`;
    octx.textAlign = "right";
    octx.textBaseline = "alphabetic";
    octx.fillStyle = isDarkSurface ? "rgba(251, 248, 242, 0.42)" : "rgba(35, 29, 25, 0.36)";
    octx.shadowColor = isDarkSurface ? "rgba(18, 15, 13, 0.55)" : "rgba(251, 248, 242, 0.65)";
    octx.shadowBlur = 5 * unit;
    octx.shadowOffsetX = 0;
    octx.shadowOffsetY = 1 * unit;
    octx.fillText("pubwall.art", pad + artW - 22 * unit, pad + artH - 18 * unit);
    octx.restore();
  }
  return true;
}

function openPostcardStudio() {
  openModal("postcard");
}

function releaseSvgExportData() {
  if (state.svgExportData?.url) {
    try { URL.revokeObjectURL(state.svgExportData.url); } catch {}
  }
  state.svgExportData = null;
}

let svgExportModulePromise = null;
function loadSvgExportModule() {
  if (!svgExportModulePromise) {
    svgExportModulePromise = import("./svg-export.js?v=3").catch((err) => {
      svgExportModulePromise = null;
      throw err;
    });
  }
  return svgExportModulePromise;
}

async function openSvgExportModal(strokesList, opts = {}) {
  let prepareSelectionSvgDownload;
  try {
    const mod = await loadSvgExportModule();
    prepareSelectionSvgDownload = mod.prepareSelectionSvgDownload;
  } catch (err) {
    console.warn("Failed to load SVG export module:", err);
    showNotice("Could not load vector SVG exporter. Please try again.");
    return;
  }
  const prepared = prepareSelectionSvgDownload(strokesList, opts);
  if (!prepared.ok) {
    showNotice("Could not build vector SVG for this selection.");
    return;
  }
  releaseSvgExportData();
  state.svgExportData = {
    ...prepared,
    title: opts.title || "PubWall Vector Selection",
    sectorLabel: opts.sectorLabel || ""
  };
  openModal("svg_export");
}

function exportViewportPostcard(opts = getPostcardOptions(), { preferShare = false } = {}) {
  let off = null;
  const releaseOff = () => {
    if (off) {
      off.width = 0;
      off.height = 0;
      off = null;
    }
  };
  try {
    off = document.createElement("canvas");
    off.width = 1600;
    off.height = 1200;
    if (!renderPostcardToCanvas(off, opts)) {
      releaseOff();
      showNotice("Unable to initialize postcard canvas on this browser.");
      return;
    }
    const activeStudio = activePrivateStudio();
    const sx = sectorCoord(state.camera.centerX);
    const sy = sectorCoord(state.camera.centerY);
    const safeSlug = activeStudio
      ? activeStudio.name.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "").slice(0, 28) || "studio"
      : "pubwall";
    const filename = `${safeSlug}-postcard-${opts.frame}-S${sx}_${sy}.png`;
    if (typeof off.toBlob === "function") {
      off.toBlob(async (blob) => {
        releaseOff();
        if (!blob) return;
        const file = typeof File !== "undefined" ? new File([blob], filename, { type: "image/png" }) : null;
        if (preferShare && file && navigator.canShare && navigator.canShare({ files: [file] })) {
          try {
            await navigator.share({
              files: [file],
              title: activeStudio
                ? `${activeStudio.name} · PubWall Private Studio`
                : `PubWall · Sector (${sx}, ${sy})`,
              text: activeStudio
                ? `Artwork exported from ${activeStudio.name} · PubWall Private Studio`
                : buildSpotLink()
            });
            return;
          } catch (shareErr) {
            if (shareErr?.name === "AbortError") {
              return;
            }
            // Fall through to clean download if Web Share is unavailable or failed
          }
        }
        const url = URL.createObjectURL(blob);
        const a = document.createElement("a");
        a.href = url;
        a.download = filename;
        a.style.display = "none";
        document.body.appendChild(a);
        a.click();
        setTimeout(() => {
          try { a.remove(); } catch {}
          try { URL.revokeObjectURL(url); } catch {}
        }, 2000);
        showNotice(`Downloaded ${filename}`);
      }, "image/png");
    } else {
      const a = document.createElement("a");
      a.href = off.toDataURL("image/png");
      releaseOff();
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      showNotice("Saved PubWall Postcard PNG!");
    }
  } catch (err) {
    releaseOff();
    showNotice(err?.message || "Unable to export postcard right now.");
  }
}

function stopTimelapse() {
  state.timelapsePlaying = false;
  if (state.timelapseTimer) {
    clearInterval(state.timelapseTimer);
    state.timelapseTimer = null;
  }
}

function startTimelapseInterval(frameCount) {
  if (state.timelapseTimer) {
    clearInterval(state.timelapseTimer);
    state.timelapseTimer = null;
  }
  if (!state.timelapsePlaying || frameCount <= 1) return;
  const delays = [1100, 550, 275];
  const ms = delays[state.timelapseSpeedStep] || 1100;
  state.timelapseTimer = setInterval(() => {
    if (state.activeModal !== "archive") {
      stopTimelapse();
      return;
    }
    state.timelapseIndex = (state.timelapseIndex + 1) % frameCount;
    updateTimelapseStageDom();
  }, ms);
}

function updateTimelapseStageDom() {
  const snapshots = state.archiveManifest?.snapshots || [];
  if (!snapshots.length) return;
  const frames = [...snapshots].reverse();
  const idx = Math.max(0, Math.min(frames.length - 1, state.timelapseIndex));
  const frame = frames[idx];
  const img = document.getElementById("timelapse-img");
  const cap = document.getElementById("timelapse-caption");
  const counter = document.getElementById("timelapse-counter");
  const scrubber = document.getElementById("timelapse-scrubber");
  const playBtn = document.getElementById("timelapse-play");
  const speedBtn = document.getElementById("timelapse-speed");
  if (img) img.src = `./${frame.thumbPath}`;
  if (cap) cap.textContent = `${formatArchiveTimestamp(frame.capturedAt)} · ${Number(frame.strokeCount || 0)} strokes`;
  if (counter) counter.textContent = `Frame ${idx + 1} / ${frames.length}`;
  if (scrubber) scrubber.value = String(idx);
  if (playBtn) playBtn.textContent = state.timelapsePlaying ? "❚❚" : "▶";
  if (speedBtn) speedBtn.textContent = ["1×", "2×", "4×"][state.timelapseSpeedStep] || "1×";
}

// --- Modals ---
let lastRenderedModalType = null;
let lastRenderedModalHtml = "";
let modalPointerActive = false;
let modalPendingLiveRefresh = false;
let modalScrollCooldownTimer = null;
let modalTriggerEl = null;

modalRoot.addEventListener("pointerdown", () => {
  modalPointerActive = true;
}, true);

let modalPointerFlushTimer = null;

function flushDeferredModalRefresh() {
  if (!modalPointerActive && !modalScrollCooldownTimer && modalPendingLiveRefresh && state.activeModal) {
    modalPendingLiveRefresh = false;
    renderModal({ liveUpdate: true });
  }
}

function schedulePointerFlush() {
  if (modalPointerFlushTimer) clearTimeout(modalPointerFlushTimer);
  modalPointerFlushTimer = setTimeout(() => {
    modalPointerFlushTimer = null;
    flushDeferredModalRefresh();
  }, 80);
}

window.addEventListener("pointerup", () => {
  if (!modalPointerActive) return;
  modalPointerActive = false;
  schedulePointerFlush();
});

window.addEventListener("pointercancel", () => {
  if (!modalPointerActive) return;
  modalPointerActive = false;
  schedulePointerFlush();
});

function attachSheetSwipeDismiss(backdropEl, sheetEl) {
  if (!backdropEl || !sheetEl || sheetEl.dataset.swipeBound === "1") return;
  sheetEl.dataset.swipeBound = "1";

  let tracking = false;
  let dragging = false;
  let dismissing = false;
  let startX = 0;
  let startY = 0;
  let lastY = 0;
  let startTime = 0;
  let startedOnHandle = false;

  let dismissTimer = null;
  let activePointerCleanup = null;

  const isInteractiveControl = (target) => {
    if (!(target instanceof Element)) return false;
    return Boolean(target.closest("input, textarea, select, canvas, [data-edit-corner], [data-delete-corner], .corner-actions, .corner-label-edit"));
  };

  const applyDragVisuals = (clampedY) => {
    const p = Math.min(1, clampedY / 320);
    // Subtle sheet transparency fade paired with deeper frosted blur
    const sheetOpacity = 1 - p * 0.16;
    const sheetBgAlpha = 0.96 - p * 0.14;
    const sheetBlur = 12 + p * 6;
    // Backdrop scrim & blur gradually ease out as the sheet is pulled down
    const backdropAlpha = 0.44 - p * 0.30;
    const backdropBlur = Math.max(0.5, 6 * (1 - p * 0.85));

    const useBlur = !document.body.classList.contains("no-frosted-blur");
    sheetEl.style.transform = `translateY(${clampedY}px)`;
    sheetEl.style.opacity = sheetOpacity.toFixed(3);
    sheetEl.style.backgroundColor = `rgba(251, 248, 242, ${sheetBgAlpha.toFixed(3)})`;
    if (useBlur) {
      sheetEl.style.backdropFilter = `blur(${sheetBlur.toFixed(1)}px)`;
      sheetEl.style.webkitBackdropFilter = `blur(${sheetBlur.toFixed(1)}px)`;
    }

    backdropEl.style.backgroundColor = `rgba(35, 29, 25, ${backdropAlpha.toFixed(3)})`;
    if (useBlur) {
      backdropEl.style.backdropFilter = `blur(${backdropBlur.toFixed(2)}px)`;
      backdropEl.style.webkitBackdropFilter = `blur(${backdropBlur.toFixed(2)}px)`;
    }
  };

  const resetVisuals = () => {
    sheetEl.classList.remove("dragging");
    backdropEl.classList.remove("dragging");
    sheetEl.style.transform = "";
    sheetEl.style.opacity = "";
    sheetEl.style.backgroundColor = "";
    sheetEl.style.backdropFilter = "";
    sheetEl.style.webkitBackdropFilter = "";
    backdropEl.style.opacity = "";
    backdropEl.style.backgroundColor = "";
    backdropEl.style.backdropFilter = "";
    backdropEl.style.webkitBackdropFilter = "";
  };

  sheetEl._cleanupSwipeDrag = () => {
    if (dismissTimer) {
      clearTimeout(dismissTimer);
      dismissTimer = null;
    }
    if (activePointerCleanup) {
      activePointerCleanup();
      activePointerCleanup = null;
    }
    tracking = false;
    dragging = false;
    dismissing = false;
    resetVisuals();
  };

  const finishDrag = () => {
    if (!tracking) return;
    tracking = false;
    if (!dragging) return;
    dragging = false;
    const dy = Math.max(0, lastY - startY);
    const dt = Math.max(1, performance.now() - startTime);
    const velocity = dy / dt;
    sheetEl.classList.remove("dragging");
    backdropEl.classList.remove("dragging");

    if (dy >= 88 || (dy >= 38 && velocity >= 0.48)) {
      dismissing = true;
      sheetEl.style.transform = "translateY(100%)";
      sheetEl.style.opacity = "0";
      backdropEl.style.opacity = "0";
      backdropEl.style.backdropFilter = "blur(0px)";
      backdropEl.style.webkitBackdropFilter = "blur(0px)";
      if (dismissTimer) clearTimeout(dismissTimer);
      dismissTimer = setTimeout(() => {
        dismissTimer = null;
        if (state.activeModal && state.activeModal !== "guidelines") {
          closeModal();
        }
      }, 170);
    } else {
      resetVisuals();
    }
  };

  const getScrollTop = () => {
    const scroller = sheetEl.querySelector(".pubwall-sheet-scroll");
    return scroller ? scroller.scrollTop : sheetEl.scrollTop;
  };

  sheetEl.addEventListener("touchstart", (e) => {
    if (dismissing || state.activeModal === "guidelines") return;
    if (e.touches.length !== 1) {
      tracking = false;
      if (dragging) {
        dragging = false;
        resetVisuals();
      }
      return;
    }
    const target = e.target;
    if (isInteractiveControl(target)) return;
    const onHandle = Boolean(
      target instanceof Element && target.closest(".sheet-handle, .sheet-header, .studio-emblem-wrap")
    );
    if (!onHandle && getScrollTop() > 2) return;
    const t = e.touches[0];
    tracking = true;
    dragging = false;
    startedOnHandle = onHandle;
    startX = t.clientX;
    startY = t.clientY;
    lastY = t.clientY;
    startTime = performance.now();
  }, { passive: true });

  sheetEl.addEventListener("touchmove", (e) => {
    if (!tracking || dismissing || e.touches.length !== 1) return;
    const t = e.touches[0];
    const dx = t.clientX - startX;
    const dy = t.clientY - startY;
    lastY = t.clientY;

    if (!dragging) {
      if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy)) {
        tracking = false;
        return;
      }
      if (dy < -6) {
        tracking = false;
        return;
      }
      if (dy > 8 && (startedOnHandle || getScrollTop() <= 1)) {
        dragging = true;
        sheetEl.classList.add("dragging");
        backdropEl.classList.add("dragging");
      } else {
        return;
      }
    }

    if (e.cancelable) e.preventDefault();
    applyDragVisuals(Math.max(0, dy));
  }, { passive: false });

  sheetEl.addEventListener("touchend", finishDrag, { passive: true });
  sheetEl.addEventListener("touchcancel", () => {
    tracking = false;
    dragging = false;
    if (!dismissing) resetVisuals();
  }, { passive: true });

  // Also support dragging the top pill handle with mouse / pen on hybrid devices
  sheetEl.addEventListener("pointerdown", (e) => {
    if (e.pointerType === "touch" || e.button !== 0 || dismissing || state.activeModal === "guidelines") return;
    if (!(e.target instanceof Element) || !e.target.closest(".sheet-handle")) return;
    if (activePointerCleanup) {
      activePointerCleanup();
      activePointerCleanup = null;
    }
    tracking = true;
    dragging = true;
    startedOnHandle = true;
    startX = e.clientX;
    startY = e.clientY;
    lastY = e.clientY;
    startTime = performance.now();
    sheetEl.classList.add("dragging");
    backdropEl.classList.add("dragging");
    const onMove = (ev) => {
      if (!tracking) return;
      lastY = ev.clientY;
      applyDragVisuals(Math.max(0, ev.clientY - startY));
    };
    const cleanup = () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      window.removeEventListener("pointercancel", onUp);
      window.removeEventListener("blur", onUp);
      activePointerCleanup = null;
    };
    const onUp = () => {
      cleanup();
      finishDrag();
    };
    activePointerCleanup = cleanup;
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
    window.addEventListener("pointercancel", onUp);
    window.addEventListener("blur", onUp);
  });
}

function syncAdminConsoleListeners(isOpen) {
  if (!cloud.configured || !cloud.initialized) return;
  if (!isOpen || !state.user || (state.staffRole !== "admin" && state.staffRole !== "moderator")) {
    cloud.detachStaffListeners();
    return;
  }
  cloud.subscribeAllReports((reports) => {
    state.adminReports = reports;
    if (state.activeModal === "admin" || state.activeModal === "studio" || state.activeModal === "atlas") {
      renderModal({ liveUpdate: true });
    }
  }, () => {});
  cloud.subscribeAllUsers(state.user.uid, (users) => {
    state.adminArtists = users;
    if (state.activeModal === "admin") renderModal({ liveUpdate: true });
  }, () => {});
  cloud.subscribeStaffMembers((members) => {
    state.staffMembers = members;
    if (state.activeModal === "admin") renderModal({ liveUpdate: true });
  }, () => {});
  if (state.staffRole === "admin") {
    cloud.subscribeAllStudiosForAdmin((studios) => {
      state.adminAllStudios = studios;
      if (state.activeModal === "admin") renderModal({ liveUpdate: true });
    }, () => {});
    refreshArtistAlertStatus();
  }
}

function openModal(name) {
  hudFade.wakeNow();
  stopTimelapse();
  stopGalleryStroll(false);
  clearStrollHudIdleTimer();
  state.strollHudAutoHidden = false;
  if (state.gazerHudHidden) {
    state.gazerHudHidden = false;
    document.body.classList.remove("gazer-hud-hidden");
    hideGazerHudHintToast();
    if (elGazerHudRestoreBtn) elGazerHudRestoreBtn.classList.add("hidden");
  }
  const prev = state.activeModal;
  if (prev === "svg_export" && name !== "svg_export") {
    releaseSvgExportData();
  }
  if (!prev && document.activeElement instanceof HTMLElement && !modalRoot.contains(document.activeElement)) {
    modalTriggerEl = document.activeElement;
  }
  state.activeModal = name;
  modalPendingLiveRefresh = false;
  syncBrushCursorRing();
  if (elSpaceSwitcherBtn) {
    elSpaceSwitcherBtn.setAttribute("aria-expanded", name === "private_studios" ? "true" : "false");
  }
  if (elAtlasBtn) {
    elAtlasBtn.setAttribute("aria-expanded", name === "atlas" ? "true" : "false");
  }
  if (elQuotaBtn) {
    elQuotaBtn.setAttribute("aria-expanded", name === "studio" ? "true" : "false");
  }
  if (elAdminTopBtn) {
    elAdminTopBtn.setAttribute("aria-expanded", name === "admin" ? "true" : "false");
  }
  renderModal();
  if (name === "studio" && state.user) {
    ensureArtistAdmiresLoaded(state.user.uid);
  }
  if (name === "archive") {
    fetchWallArchive();
  }
  if (name === "admin") {
    syncAdminConsoleListeners(true);
  } else if (prev === "admin") {
    syncAdminConsoleListeners(false);
  }
}

function closeModal() {
  const activeRenameInput = modalRoot.querySelector(".corner-card.editing .corner-edit-input");
  if (activeRenameInput) {
    try { activeRenameInput.blur(); } catch {}
  }
  stopTimelapse();
  if (state.activeModal === "local_signin_nudge") {
    dismissLocalSignInNudge();
  }
  const wasAdmin = state.activeModal === "admin";
  state.activeModal = null;
  syncBrushCursorRing();
  state.showAtlasWarp = false;
  state.atlasWarpX = "";
  state.atlasWarpY = "";
  state.atlasWarpError = "";
  state.authPassword = "";
  state.authShowPassword = false;
  state.authBusy = false;
  state.authError = "";
  state.authInfo = "";
  state.deleteReauthPassword = "";
  state.deleteError = "";
  state.deleteBusy = false;
  state.studioLinkPwOpen = false;
  state.studioLinkBusy = false;
  state.studioLinkError = "";
  state.studioLinkSuccess = "";
  releaseSvgExportData();
  cleanupAtlasVirtualList();
  lastRenderedModalType = null;
  lastRenderedModalHtml = "";
  modalPointerActive = false;
  modalPendingLiveRefresh = false;
  if (modalScrollCooldownTimer) {
    clearTimeout(modalScrollCooldownTimer);
    modalScrollCooldownTimer = null;
  }
  if (modalPointerFlushTimer) {
    clearTimeout(modalPointerFlushTimer);
    modalPointerFlushTimer = null;
  }
  modalRoot.querySelectorAll(".sheet").forEach((el) => {
    if (typeof el._cleanupSwipeDrag === "function") el._cleanupSwipeDrag();
  });
  modalRoot.innerHTML = "";
  if (elSpaceSwitcherBtn) elSpaceSwitcherBtn.setAttribute("aria-expanded", "false");
  if (elAtlasBtn) elAtlasBtn.setAttribute("aria-expanded", "false");
  if (elQuotaBtn) elQuotaBtn.setAttribute("aria-expanded", "false");
  if (elAdminTopBtn) elAdminTopBtn.setAttribute("aria-expanded", "false");
  if (wasAdmin) {
    syncAdminConsoleListeners(false);
  }
  const restoreEl = modalTriggerEl;
  modalTriggerEl = null;
  if (restoreEl && restoreEl.isConnected && typeof restoreEl.focus === "function") {
    try { restoreEl.focus({ preventScroll: true }); } catch { restoreEl.focus(); }
  }
}

function renderModal(options = {}) {
  if (!state.activeModal) {
    lastRenderedModalType = null;
    lastRenderedModalHtml = "";
    modalPendingLiveRefresh = false;
    modalRoot.innerHTML = "";
    return;
  }

  // Never interrupt active scrolling, pointer clicks, inline spot renaming, or warp coordinate entry with background Firestore snapshots
  const modalSheetNode = document.getElementById("modal-sheet");
  const activeEl = document.activeElement;
  const hasActiveWarpFocus = Boolean(
    state.showAtlasWarp &&
    activeEl &&
    (activeEl.id === "atlas-warp-x" || activeEl.id === "atlas-warp-y")
  );
  const hasActiveInlineEdit = Boolean(modalSheetNode?.querySelector(".corner-card.editing")) || hasActiveWarpFocus;
  if (options.liveUpdate && (modalPointerActive || modalScrollCooldownTimer || hasActiveInlineEdit)) {
    modalPendingLiveRefresh = true;
    return;
  }

  const profile = activeProfile();
  let inner = "";

  if (state.activeModal === "studio") {
    const cookieTag = localStore.deviceId.replace(/^web_/, "").slice(0, 6).toUpperCase();
    const unpublishedCount = localStore.strokes.filter((s) => !localStore.publishedIds.includes(s.id)).length;
    const draftingUnlocked = isDraftingKitUnlocked(profile.totalStrokes);
    const streetUnlocked = isStreetKitUnlocked(profile.totalStrokes);
    const visibleStudioTools = [
      ...ATELIER_TOOLS,
      ...(draftingUnlocked ? DRAFTING_KIT_TOOLS : []),
      ...(streetUnlocked ? STREET_KIT_TOOLS : [])
    ];
    const unlockedCount = visibleStudioTools.filter((t) => isToolUnlocked(t, profile.totalStrokes, profile.activeDays)).length;
    const unlockedKitLabel = streetUnlocked
      ? " · Drafting & Street"
      : draftingUnlocked
        ? " · Drafting Kit"
        : "";
    const perf = perfSettings();
    const slowOn = isSlowConnectionMode(perf);

    inner = `
      <div class="sheet-handle"></div>
      <div class="studio-emblem-wrap" aria-hidden="true">
        <svg class="studio-emblem-svg" viewBox="0 0 48 48" fill="none" stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round">
          <line x1="24" y1="4" x2="24" y2="10"/>
          <rect x="9" y="10" width="30" height="20" rx="2"/>
          <polyline points="13 24.5 20.5 17.5 26 22.5 30.5 19 35 24.5" stroke="var(--terracotta)" stroke-width="1.2"/>
          <line x1="6" y1="30" x2="42" y2="30"/>
          <line x1="17" y1="30" x2="11.5" y2="44"/>
          <line x1="24" y1="30" x2="24" y2="41.5"/>
          <line x1="31" y1="30" x2="36.5" y2="44"/>
        </svg>
      </div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Artist Studio</h2>
          <p class="sheet-subtitle">${escapeHtml(profile.artistName)}${state.user ? "" : ` · Cookie #${cookieTag}`}</p>
          ${state.user && state.totalAdmiresReceived > 0 ? `<div style="margin-top:6px;"><span class="studio-admire-badge">♥ ${state.totalAdmiresReceived} admire${state.totalAdmiresReceived === 1 ? "" : "s"} received</span></div>` : ""}
        </div>
        <div class="studio-header-right">
          <span class="badge ${state.user ? "sage" : "ochre"}">${state.user ? "Cloud Sync Active" : "On-Device"}</span>
          <button class="minimap-close" id="btn-close-modal" aria-label="Close Artist Studio">✕</button>
        </div>
      </div>

      ${!state.user ? `
        <div class="sync-card">
          <h3>${unpublishedCount > 0 ? `Publish ${unpublishedCount} Local Stroke${unpublishedCount === 1 ? "" : "s"}` : "Join the Live Shared Wall"}</h3>
          <p>${
            unpublishedCount > 0
              ? `You have ${unpublishedCount} stroke${unpublishedCount === 1 ? "" : "s"} saved only in this browser. Sign in with Google or a PubWall account to publish them straight to the live shared wall.`
              : "Your strokes, 30/hr quota, and tool unlocks are saved in this browser. Sign in with Google or a PubWall account anytime to draw live with Android &amp; Web artists."
          }</p>
          <button class="btn light full" id="modal-google-signin">${unpublishedCount > 0 ? `Sign In &amp; Publish (${unpublishedCount})` : "Sign In or Create Account"}</button>
        </div>
      ` : (cloud.isEmailPasswordUser(state.user) && !state.user.emailVerified ? `
        <div class="verify-email-card">
          <div class="verify-email-copy">
            <strong>Verify your email</strong>
            <span>We sent a quick verification link to ${escapeHtml(state.user.email || "your inbox")} to secure your PubWall account.</span>
          </div>
          <button type="button" class="btn light" id="btn-studio-resend-verify" style="padding:7px 12px;font-size:12px;white-space:nowrap;">Resend Link</button>
        </div>
      ` : "")}

      <div class="metric-grid">
        <div class="metric-card">
          <span class="metric-label">Hourly Quota</span>
          <span class="metric-value" style="color:var(--terracotta)">${strokesRemaining(profile)}/${maxStrokesPerHour(profile)}</span>
          <span class="metric-foot">${Number(profile.extraHourlyQuota || 0) > 0 ? `+${Math.floor(Number(profile.extraHourlyQuota))} boost · ` : "Resets "}${formatCountdown(secondsUntilNextHour())}</span>
        </div>
        <div class="metric-card">
          <span class="metric-label">Saved Strokes</span>
          <span class="metric-value">${profile.totalStrokes}</span>
          <span class="metric-foot">${unlockedCount}/${visibleStudioTools.length} tools${unlockedKitLabel}</span>
        </div>
        <div class="metric-card">
          <span class="metric-label">Daily Streak</span>
          <span class="metric-value" style="color:var(--ochre)">${profile.currentStreak}d</span>
          <span class="metric-foot">Best: ${profile.longestStreak}d · ${escapeHtml(formatDailyResetHint())}</span>
        </div>
        <div class="metric-card">
          <span class="metric-label">Active Days</span>
          <span class="metric-value" style="color:var(--sage)">${profile.activeDays}</span>
          <span class="metric-foot">${state.user ? "Synced across devices" : "Saved in browser"}</span>
        </div>
      </div>

      <div class="handle-row">
        <input class="text-input" id="artist-handle-input" maxlength="40" value="${escapeHtml(sanitizeCustomArtistName(profile.artistName, state.user ? "Wall Artist" : "Local Artist"))}" placeholder="Artist Signature" />
        <button class="btn primary" id="btn-save-handle">Save</button>
      </div>
      <p class="sheet-subtitle" style="margin-top:-6px;font-size:12px;">${state.user ? "Starts as First Name + Last Initial. Customize freely." : "Customize your artist signature freely."}</p>

      ${state.user ? (() => {
        const hasGoogle = cloud.isGoogleUser(state.user);
        const hasPassword = cloud.isEmailPasswordUser(state.user);
        const userEmail = String(state.user.email || "").trim();
        return `
          <div class="account-link-card">
            <div class="perf-card-head">
              <span class="perf-card-title">Sign-In Methods</span>
              ${hasGoogle && hasPassword ? '<span class="badge sage">BOTH LINKED</span>' : ""}
            </div>
            <div class="account-link-row">
              <div class="account-link-info">
                <strong>Google</strong>
                <span>${hasGoogle ? escapeHtml(userEmail || "Connected to this PubWall profile") : "One-tap sign-in across Android &amp; Web"}</span>
              </div>
              ${hasGoogle
                ? '<span class="badge sage">Connected</span>'
                : `<button type="button" class="btn light" id="btn-studio-link-google" style="padding:7px 12px;font-size:12px;white-space:nowrap;" ${state.studioLinkBusy ? "disabled" : ""}>${state.studioLinkBusy ? "Linking…" : "Link Google"}</button>`}
            </div>
            <div class="account-link-row">
              <div class="account-link-info">
                <strong>PubWall Password</strong>
                <span>${hasPassword ? escapeHtml(userEmail || "Email &amp; password enabled") : "Sign in anywhere, including in-app browsers"}</span>
              </div>
              ${hasPassword
                ? '<span class="badge sage">Connected</span>'
                : `<button type="button" class="btn light" id="btn-studio-toggle-link-pw" style="padding:7px 12px;font-size:12px;white-space:nowrap;" ${state.studioLinkBusy ? "disabled" : ""}>${state.studioLinkPwOpen ? "Cancel" : "Add Password"}</button>`}
            </div>
            ${!hasPassword && state.studioLinkPwOpen ? `
              <form id="studio-link-pw-form" class="account-link-form" autocomplete="on">
                <input type="email" id="studio-link-email" class="text-input" placeholder="you@example.com" value="${escapeHtml(userEmail)}" ${userEmail ? "readonly" : ""} required autocomplete="email" />
                <input type="password" id="studio-link-pw" class="text-input" placeholder="Create password (6+ characters)" minlength="6" required autocomplete="new-password" />
                <input type="password" id="studio-link-pw-confirm" class="text-input" placeholder="Confirm password" minlength="6" required autocomplete="new-password" />
                <button type="submit" class="btn primary full" id="btn-studio-submit-link-pw" ${state.studioLinkBusy ? "disabled" : ""}>${state.studioLinkBusy ? "Saving…" : "Save PubWall Password"}</button>
              </form>
            ` : ""}
            ${state.studioLinkError ? `<div class="auth-feedback error" role="alert">${escapeHtml(state.studioLinkError)}</div>` : ""}
            ${state.studioLinkSuccess ? `<div class="auth-feedback info" role="status">${escapeHtml(state.studioLinkSuccess)}</div>` : ""}
          </div>
        `;
      })() : ""}

      <div class="perf-card">
        <div class="perf-card-head">
          <span class="perf-card-title">Performance &amp; Data</span>
          ${slowOn ? '<span class="badge ochre">DATA SAVER</span>' : ""}
        </div>
        <div class="perf-row master">
          <div class="perf-row-text">
            <div class="perf-row-label">Slow Connection Mode</div>
            <div class="perf-row-sub">Pauses live streams, animations, and paper grain at once to save data and battery.</div>
          </div>
          <label class="toggle-switch master-switch">
            <input type="checkbox" id="toggle-slow-mode" aria-label="Slow Connection Mode" ${slowOn ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Live Wall Sync</div>
            <div class="perf-row-sub">Stream new strokes automatically. Turn off to use the manual Refresh button.</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-live-wall" aria-label="Live Wall Sync" ${perf.liveWallStream ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Live Reactions (Admires)</div>
            <div class="perf-row-sub">Keep ♥ counts synced in real time when inspecting artwork.</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-live-admires" aria-label="Live Reactions" ${perf.liveAdmiresStream ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Animations &amp; Effects</div>
            <div class="perf-row-sub">Smooth camera glides, minimap ripples, and HUD fade while sketching.</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-animations" aria-label="Animations and Effects" ${perf.animationsEnabled ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Floating Nibs</div>
            <div class="perf-row-sub">Show animated nibs and quiet edge hints when other artists draw nearby.</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-floating-nibs" aria-label="Floating Nibs" ${perf.floatingNibsEnabled !== false ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Paper &amp; Brush Grain</div>
            <div class="perf-row-sub">Tactile brush passes, dot grid, and eager archive thumbnail preloading.</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-rich-grain" aria-label="Paper and Brush Grain" ${perf.richSurfaceGrain ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Frosted Glass &amp; Blur</div>
            <div class="perf-row-sub">Acrylic backdrop blur on drafting guides, stencils, and floating panels (softens automatically while dragging).</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-frosted-overlays" aria-label="Frosted Glass and Blur" ${perf.frostedOverlays !== false ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Frontier Spawn Every Visit</div>
            <div class="perf-row-sub">First visits drop near an active neighborhood automatically. Turn on to land in a fresh corner every session.</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-frontier-spawn" aria-label="Frontier Spawn Every Visit" ${perf.frontierSpawnEveryVisit ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        <div class="perf-row">
          <div class="perf-row-text">
            <div class="perf-row-label">Studio Sound (Stereo ASMR)</div>
            <div class="perf-row-sub">Subtle stereo-panned paper, stone, charcoal, brush &amp; spray textures as you draw (best with headphones).</div>
          </div>
          <label class="toggle-switch">
            <input type="checkbox" id="toggle-studio-sound" aria-label="Studio Sound (Stereo ASMR)" ${perf.studioSoundEnabled ? "checked" : ""} />
            <span class="toggle-slider"></span>
          </label>
        </div>
        ${perf.studioSoundEnabled ? `
          <div class="sound-volume-row">
            <span style="font-size:12px;color:var(--muted);font-weight:600;">Sound Volume</span>
            <input type="range" id="slider-studio-sound-vol" min="0.1" max="1" step="0.05" value="${perf.studioSoundVolume}" aria-label="Studio Sound Volume" />
            <span class="sound-volume-val" id="label-studio-sound-vol">${Math.round(perf.studioSoundVolume * 100)}%</span>
          </div>
        ` : ""}
      </div>

      <div>
        <h3 style="margin:0 0 4px;font-size:17px;">Medium Mastery</h3>
        <p class="sheet-subtitle" style="margin-bottom:10px;">Keep sketching daily to unlock richer surfaces and pigments.</p>
        <div style="display:flex;flex-direction:column;gap:8px;">
          ${visibleStudioTools.map((tool) => {
            const unlocked = isToolUnlocked(tool, profile.totalStrokes, profile.activeDays);
            const prog = Math.round(toolProgress(tool, profile.totalStrokes, profile.activeDays) * 100);
            const eq = state.selectedTool.id === tool.id;
            return `
              <div class="medium-card ${eq ? "equipped" : ""} ${unlocked ? "" : "locked"}" data-studio-tool="${tool.id}" ${unlocked ? 'tabindex="0" role="button"' : 'aria-disabled="true"'}>
                <div class="medium-top">
                  <div>
                    <div class="medium-name"><span class="medium-icon ${unlocked ? "" : "locked"}">${unlocked ? toolIconSvg(tool.id, 15) : lockIconSvg(14)}</span><span>${escapeHtml(tool.displayName)}</span> ${eq ? '<span class="badge ochre" style="margin-left:2px;">EQUIPPED</span>' : ""}</div>
                    <div class="medium-desc">${escapeHtml(tool.subtitle)}</div>
                  </div>
                  <span style="font-size:13px;font-weight:700;color:${unlocked ? "var(--sage)" : "var(--muted)"}">${unlocked ? "✓" : `${prog}%`}</span>
                </div>
                ${!unlocked ? `
                  <div class="progress-track"><div class="progress-fill" style="width:${prog}%"></div></div>
                  <div style="font-size:11px;color:var(--muted);">Unlock: ${tool.requiredStrokes} strokes or ${tool.requiredDays} active days</div>
                ` : ""}
              </div>
            `;
          }).join("")}
        </div>
      </div>

      ${(() => {
        const masterUnlocked = isMasterPaletteUnlocked(profile.totalStrokes, profile.activeDays);
        const masterProg = Math.round(masterPaletteProgress(profile.totalStrokes, profile.activeDays) * 100);
        return `
          <div class="master-pigments-card ${masterUnlocked ? "unlocked" : ""}">
            <div class="medium-top">
              <div>
                <div class="medium-name">${masterUnlocked ? "✨ " : "🔒 "}Master Pigments ${masterUnlocked ? '<span class="badge ochre" style="margin-left:4px;">UNLOCKED</span>' : ""}</div>
                <div class="medium-desc">${masterUnlocked ? "8 rare mineral pigments are now ready in your palette drawer." : "Unlock all 6 drawing tools (85 strokes or 7 active days) to claim 8 rare mineral pigments."}</div>
              </div>
              <span style="font-size:13px;font-weight:700;color:${masterUnlocked ? "var(--sage)" : "var(--muted)"}">${masterUnlocked ? "✓" : `${masterProg}%`}</span>
            </div>
            <div class="master-swatch-strip">
              ${MASTER_PIGMENTS.map((p) => `<span class="master-swatch-dot" style="background:${p.hex}" title="${escapeHtml(p.name)}"></span>`).join("")}
            </div>
            ${!masterUnlocked ? `<div class="progress-track"><div class="progress-fill" style="width:${masterProg}%"></div></div>` : ""}
          </div>
        `;
      })()}

      <div class="divider"></div>
      <div class="studio-menu-stack">
        <div class="atlas-eyebrow">Wall &amp; Safety</div>
        <div class="atlas-list-card">
          <button type="button" class="atlas-list-row" id="btn-open-archive">
            <span class="atlas-list-row-left">
              <span class="atlas-row-icon" aria-hidden="true">
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><polyline points="12 7 12 12 15 14"/></svg>
              </span>
              <span>
                <div class="atlas-row-title">4K Wall Archive</div>
                <div class="atlas-row-sub">Time-lapse &amp; 12h snapshots</div>
              </span>
            </span>
            <span class="atlas-row-right">→</span>
          </button>
          ${state.user ? `
            <button type="button" class="atlas-list-row" id="btn-open-safety">
              <span class="atlas-list-row-left">
                <span class="atlas-row-icon accent" aria-hidden="true">
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/></svg>
                </span>
                <span>
                  <div class="atlas-row-title">Wall Safety &amp; Hidden Artists</div>
                  <div class="atlas-row-sub">Manage muted artists &amp; guidelines</div>
                </span>
              </span>
              <span class="atlas-row-right">${(profile.blockedUserIds || []).length ? `<span class="badge">${profile.blockedUserIds.length} hidden</span>` : "→"}</span>
            </button>
          ` : ""}
          <a class="atlas-list-row" href="./privacy-policy.html" target="_blank" rel="noopener">
            <span class="atlas-list-row-left">
              <span class="atlas-row-icon" aria-hidden="true">
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="11" width="18" height="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg>
              </span>
              <span>
                <div class="atlas-row-title">Privacy Policy</div>
                <div class="atlas-row-sub">How your data &amp; art are handled</div>
              </span>
            </span>
            <span class="atlas-row-right">↗</span>
          </a>
          <a class="atlas-list-row" href="./child-safety.html" target="_blank" rel="noopener">
            <span class="atlas-list-row-left">
              <span class="atlas-row-icon" aria-hidden="true">
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/></svg>
              </span>
              <span>
                <div class="atlas-row-title">Child Safety Standards</div>
                <div class="atlas-row-sub">Zero-tolerance CSAE/CSAM policy</div>
              </span>
            </span>
            <span class="atlas-row-right">↗</span>
          </a>
        </div>

        <div class="atlas-eyebrow">${state.user ? "Account" : "This Browser"}</div>
        <div class="atlas-list-card">
          ${state.user ? `
            <button type="button" class="atlas-list-row" id="btn-sign-out">
              <span class="atlas-list-row-left">
                <span class="atlas-row-icon" aria-hidden="true">
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>
                </span>
                <span>
                  <div class="atlas-row-title">Sign Out</div>
                  <div class="atlas-row-sub">Keep viewing the live wall read-only</div>
                </span>
              </span>
              <span class="atlas-row-right">→</span>
            </button>
            <button type="button" class="atlas-list-row" id="btn-delete-account">
              <span class="atlas-list-row-left">
                <span class="atlas-row-icon danger" aria-hidden="true">
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/></svg>
                </span>
                <span>
                  <div class="atlas-row-title danger">Delete Account &amp; Data</div>
                  <div class="atlas-row-sub">Permanently remove profile &amp; strokes</div>
                </span>
              </span>
              <span class="atlas-row-right">→</span>
            </button>
          ` : `
            <button type="button" class="atlas-list-row" id="btn-clear-local">
              <span class="atlas-list-row-left">
                <span class="atlas-row-icon danger" aria-hidden="true">
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/></svg>
                </span>
                <span>
                  <div class="atlas-row-title danger">Clear Browser Cookie &amp; Local Strokes</div>
                  <div class="atlas-row-sub">Erase local drafts, cookie &amp; unlocks</div>
                </span>
              </span>
              <span class="atlas-row-right">→</span>
            </button>
          `}
        </div>
      </div>
      <button type="button" class="shortcut-tip-bar" id="btn-open-shortcuts">
        <span>Tip: Press <kbd class="kbd-inline">?</kbd> anytime for keyboard shortcuts</span>
        <span style="font-weight:700;color:var(--terracotta);">View →</span>
      </button>
      <button type="button" class="studio-version-footer" id="btn-copy-support-info" title="Tap to copy version &amp; support info">
        <span>${escapeHtml(formatWebVersionLabel())}</span>
        <span class="studio-version-hint" id="studio-version-hint">Tap to copy support info</span>
      </button>
      <div class="studio-colophon">PubWall.art by <a href="https://steltzdesign.com" target="_blank" rel="noopener noreferrer">Steltz Design</a></div>
    `;
  } else if (state.activeModal === "atlas") {
    const strokes = activeStrokes();
    const sectorAgg = getAtlasSectorAggregates(strokes);
    const sectors = sectorAgg.sectors;
    const sx = sectorCoord(state.camera.centerX);
    const sy = sectorCoord(state.camera.centerY);
    const currentChunkKey = `c_${sx}_${sy}`;
    const corners = activeBookmarks();
    const recentMarks = activeRecentMarks();
    const latestMark = recentMarks[0] || null;
    const showReturnToLastMark =
      Boolean(latestMark) &&
      Math.hypot((latestMark.x || 0) - state.camera.centerX, (latestMark.y || 0) - state.camera.centerY) > 600;
    const resolvedTab = state.atlasTab === "auto"
      ? (recentMarks.length > 0 ? "marks" : corners.length > 0 ? "corners" : "sectors")
      : state.atlasTab;
    const isPrivate = isInPrivateStudio();

    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div class="sheet-title-row">
          <svg class="atlas-compass-svg" viewBox="0 0 28 28" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <circle cx="14" cy="14" r="11.5"/>
            <line x1="14" y1="2.8" x2="14" y2="5.4"/>
            <line x1="14" y1="22.6" x2="14" y2="25.2"/>
            <line x1="2.8" y1="14" x2="5.4" y2="14"/>
            <line x1="22.6" y1="14" x2="25.2" y2="14"/>
            <polygon points="19.6 8.4 15.8 15.8 8.4 19.6 12.2 12.2 19.6 8.4" stroke="var(--terracotta)" stroke-width="1.35"/>
            <circle cx="14" cy="14" r="1.1" fill="currentColor" stroke="none"/>
          </svg>
          <h2 class="sheet-title" id="modal-sheet-title">Wall Atlas</h2>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close Wall Atlas">✕</button>
      </div>

      <div class="atlas-hero">
        <div class="atlas-hero-top">
          <div>
            <div class="atlas-sector-kicker">Sector (${sx}, ${sy})</div>
            <button type="button" class="atlas-coords atlas-coords-btn" id="atlas-coords-toggle" aria-expanded="${state.showAtlasWarp ? "true" : "false"}" title="Tap to enter coordinates">
              <span>X ${Math.round(state.camera.centerX)} · Y ${Math.round(state.camera.centerY)} · ${Math.round(state.camera.zoom * 100)}%</span>
              <svg class="atlas-coords-chevron ${state.showAtlasWarp ? "open" : ""}" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="6 9 12 15 18 9"/></svg>
            </button>
          </div>
          <div class="atlas-hero-stats">
            <span class="atlas-stat-pill">${strokes.length} stroke${strokes.length === 1 ? "" : "s"}</span>
            ${state.sectorCache.size > 0 ? `<span class="atlas-stat-sub">${state.sectorCache.size} sectors loaded</span>` : ""}
          </div>
        </div>
        ${showReturnToLastMark ? `
          <button type="button" class="atlas-return-pill" id="atlas-return-last-mark">
            <span>
              <div>Return to Last Sketch</div>
              <div class="atlas-return-pill-sub">Sector (${sectorCoord(latestMark.x)}, ${sectorCoord(latestMark.y)}) · ${formatRelativeMarkTime(latestMark.updatedAtMs)}</div>
            </span>
            <span>→</span>
          </button>
        ` : ""}
        <div class="atlas-jump-row">
          <button type="button" class="atlas-jump-btn" id="atlas-origin">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="3"/><path d="M12 2v4M12 18v4M2 12h4M18 12h4"/></svg>
            <span>Origin</span>
          </button>
          <button type="button" class="atlas-jump-btn" id="atlas-center">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="7"/><circle cx="12" cy="12" r="2"/></svg>
            <span>Center</span>
          </button>
          <button type="button" class="atlas-jump-btn" id="atlas-random">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="16 3 21 3 21 8"/><line x1="4" y1="20" x2="21" y2="3"/><polyline points="21 16 21 21 16 21"/><line x1="15" y1="15" x2="21" y2="21"/></svg>
            <span>Random</span>
          </button>
          <button type="button" class="atlas-jump-btn ${state.showAtlasWarp ? "active" : ""}" id="atlas-warp-toggle" aria-expanded="${state.showAtlasWarp ? "true" : "false"}">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 3 14 21l-3-7-7-3Z"/></svg>
            <span>Warp</span>
          </button>
        </div>
        ${state.showAtlasWarp ? `
          <form class="atlas-warp-panel" id="atlas-warp-form" novalidate>
            <div class="atlas-warp-row">
              <label class="atlas-warp-field" for="atlas-warp-x">
                <span class="atlas-warp-axis" aria-hidden="true">X</span>
                <input
                  type="text"
                  inputmode="text"
                  autocomplete="off"
                  spellcheck="false"
                  class="atlas-warp-input"
                  id="atlas-warp-x"
                  value="${escapeHtml(state.atlasWarpX)}"
                  placeholder="${Math.round(state.camera.centerX)}"
                  aria-label="Target X coordinate"
                  aria-invalid="${state.atlasWarpError ? "true" : "false"}"
                />
              </label>
              <label class="atlas-warp-field" for="atlas-warp-y">
                <span class="atlas-warp-axis" aria-hidden="true">Y</span>
                <input
                  type="text"
                  inputmode="text"
                  autocomplete="off"
                  spellcheck="false"
                  class="atlas-warp-input"
                  id="atlas-warp-y"
                  value="${escapeHtml(state.atlasWarpY)}"
                  placeholder="${Math.round(state.camera.centerY)}"
                  aria-label="Target Y coordinate"
                  aria-invalid="${state.atlasWarpError ? "true" : "false"}"
                />
              </label>
              <button type="submit" class="atlas-warp-submit" id="atlas-warp-submit">Warp</button>
            </div>
            <div class="atlas-warp-hint ${state.atlasWarpError ? "is-error" : ""}" id="atlas-warp-feedback" role="${state.atlasWarpError ? "alert" : "status"}">
              ${state.atlasWarpError ? escapeHtml(state.atlasWarpError) : "Enter coordinates, or paste \u201cX, Y\u201d or a spot link."}
            </div>
          </form>
        ` : ""}
      </div>

      <div class="atlas-places-head">
        <div class="atlas-tabs" role="tablist" aria-label="Wall locations">
          <button type="button" class="atlas-tab ${resolvedTab === "marks" ? "active" : ""}" id="atlas-tab-marks" role="tab" aria-selected="${resolvedTab === "marks"}">My Marks (${recentMarks.length})</button>
          <button type="button" class="atlas-tab ${resolvedTab === "corners" ? "active" : ""}" id="atlas-tab-corners" role="tab" aria-selected="${resolvedTab === "corners"}">Pinned (${corners.length})</button>
          <button type="button" class="atlas-tab ${resolvedTab === "sectors" ? "active" : ""}" id="atlas-tab-sectors" role="tab" aria-selected="${resolvedTab === "sectors"}">Sectors (${sectors.length})</button>
        </div>
        ${!isCurrentSpaceReadOnly() ? `<button type="button" class="atlas-pin-btn" id="atlas-pin-toggle">${state.showPinComposer ? "Cancel" : "+ Pin Spot"}</button>` : ""}
      </div>

      ${state.showPinComposer && !isCurrentSpaceReadOnly() ? `
        <div class="pin-composer">
          <input class="text-input" id="pin-label-input" maxlength="32" value="Sector (${sx}, ${sy})" placeholder="Name this corner" />
          <button class="btn primary" id="btn-save-pin">Save</button>
        </div>
      ` : ""}

      <div class="atlas-places-list" id="atlas-places-list" role="tabpanel" aria-labelledby="atlas-tab-${resolvedTab}">
        ${resolvedTab === "marks"
          ? (recentMarks.length === 0
              ? `<div class="metric-card"><span class="metric-foot">Your recent drawing spots appear here automatically — so you can always jump right back even if you forget to pin.</span></div>`
              : recentMarks.map((m) => {
                  const mx = sectorCoord(m.x);
                  const my = sectorCoord(m.y);
                  const tool = toolById(m.toolId);
                  return `
                    <div class="corner-card">
                      <div class="corner-main" data-jump-mark="${escapeHtml(m.id)}" tabindex="0" role="button">
                        <div class="medium-name">Sector (${mx}, ${my}) · ${formatRelativeMarkTime(m.updatedAtMs)}</div>
                        <div class="medium-desc">${m.strokeCount || 1} stroke${(m.strokeCount || 1) === 1 ? "" : "s"} · ${escapeHtml(tool?.shortName || "Sketch")} · X ${Math.round(m.x)}, Y ${Math.round(m.y)}</div>
                      </div>
                      ${!isCurrentSpaceReadOnly() ? `<button type="button" class="recent-mark-pin-btn" data-pin-mark="${escapeHtml(m.id)}" title="Save this spot permanently" aria-label="Pin Sector (${mx}, ${my}) to Saved Corners">Pin</button>` : ""}
                    </div>
                  `;
                }).join(""))
          : resolvedTab === "corners"
            ? (corners.length === 0
                ? `<div class="metric-card"><span class="metric-foot">No pinned spots yet. Tap <strong>+ Pin Spot</strong> to save favorite neighborhoods for one-tap travel.</span></div>`
                : corners.map((c) => {
                    const p = parseSector(c.chunkId) || [sectorCoord(c.x), sectorCoord(c.y)];
                    return `
                      <div class="corner-card" data-corner-id="${escapeHtml(c.id)}">
                        <div class="corner-main" data-jump-corner="${escapeHtml(c.id)}" tabindex="0" role="button">
                          <div class="corner-label-view">
                            <div class="medium-name">${escapeHtml(c.label)}</div>
                            <div class="medium-desc">Sector (${p[0]}, ${p[1]}) · ${Math.round((c.zoom || 1) * 100)}% zoom</div>
                          </div>
                          <div class="corner-label-edit hidden">
                            <input type="text" class="corner-edit-input" maxlength="32" value="${escapeHtml(c.label)}" aria-label="Edit saved spot name" />
                          </div>
                        </div>
                        <div class="corner-actions">
                          ${!isCurrentSpaceReadOnly() ? `
                            <button type="button" class="corner-edit-btn" data-edit-corner="${escapeHtml(c.id)}" title="Rename pinned spot" aria-label="Rename pinned spot ${escapeHtml(c.label)}">
                              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M17 3a2.85 2.85 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/></svg>
                            </button>
                            <button type="button" class="corner-delete" data-delete-corner="${escapeHtml(c.id)}" title="Remove corner" aria-label="Remove corner ${escapeHtml(c.label)}">✕</button>
                          ` : ""}
                        </div>
                      </div>
                    `;
                  }).join(""))
            : (sectors.length === 0
                ? `<div class="metric-card"><span class="metric-foot">No sectors etched yet. Make the first mark on Sector (0, 0).</span></div>`
                : `<div class="atlas-virtual-list" id="atlas-virtual-sectors" data-total-sectors="${sectors.length}" data-current-chunk="${escapeHtml(currentChunkKey)}" data-sectors-version="${sectorAgg.version}">
                    <div class="atlas-virtual-spacer" id="atlas-virtual-top" aria-hidden="true"></div>
                    <div class="atlas-virtual-items" id="atlas-virtual-items"></div>
                    <div class="atlas-virtual-spacer" id="atlas-virtual-bottom" aria-hidden="true" style="height:${Math.max(0, sectors.length * ATLAS_VIRTUAL_ESTIMATED_STRIDE - ATLAS_VIRTUAL_ROW_GAP)}px;"></div>
                  </div>`)}
      </div>

      <div class="atlas-eyebrow">Capture &amp; Tools</div>
      <div class="atlas-list-card">
        ${!isPrivate ? `
          <button type="button" class="atlas-list-row" id="atlas-share-spot">
            <span class="atlas-list-row-left">
              <span class="atlas-row-icon" aria-hidden="true">
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>
              </span>
              <span>
                <div class="atlas-row-title">Copy Spot Link</div>
                <div class="atlas-row-sub">Share these exact coordinates</div>
              </span>
            </span>
            <span class="atlas-row-right">Copy</span>
          </button>
        ` : ""}
        <button type="button" class="atlas-list-row" id="atlas-postcard">
          <span class="atlas-list-row-left">
            <span class="atlas-row-icon" aria-hidden="true">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="8.5" cy="10.5" r="1.5"/><path d="m21 15-5-5L5 19"/></svg>
            </span>
            <span>
              <div class="atlas-row-title">${isPrivate ? "Export Studio Postcard" : "Viewport Postcard"}</div>
              <div class="atlas-row-sub">Save current frame as PNG</div>
            </span>
          </span>
          <span class="atlas-row-right">PNG</span>
        </button>
        <button type="button" class="atlas-list-row" id="atlas-archive">
          <span class="atlas-list-row-left">
            <span class="atlas-row-icon" aria-hidden="true">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><polyline points="12 7 12 12 15 14"/></svg>
            </span>
            <span>
              <div class="atlas-row-title">4K Wall Archive</div>
              <div class="atlas-row-sub">Time-lapse &amp; 12h snapshots</div>
            </span>
          </span>
          <span class="atlas-row-right">→</span>
        </button>
      </div>
    `;
  } else if (state.activeModal === "shortcuts") {
    const modKey = IS_MAC_PLATFORM ? "⌘" : "Ctrl";
    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Keyboard Shortcuts</h2>
          <p class="sheet-subtitle">Press <kbd class="kbd-inline">?</kbd> anytime to open or close this guide.</p>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close Keyboard Shortcuts">✕</button>
      </div>

      <div class="shortcuts-group">
        <div class="atlas-eyebrow">Modes &amp; Navigation</div>
        <div class="shortcuts-card">
          <div class="shortcut-row">
            <span>Draw mode</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">D</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Pan / Hand mode</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">H</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Temporary Pan (release to return)</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Hold Space</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Select / Inspect area</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">S</kbd><span class="shortcut-or">or</span><kbd class="kbd-cap">V</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Loupe Zoom-to-Area</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Z</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Wall Gazer (quiet read-only view)</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">G</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Hide / Show HUD <span class="shortcut-or">(in Wall Gazer)</span></span>
            <span class="shortcut-keys"><kbd class="kbd-cap">H</kbd><span class="shortcut-or">/</span><kbd class="kbd-cap">Esc</kbd></span>
          </div>
        </div>
      </div>

      <div class="shortcuts-group">
        <div class="atlas-eyebrow">Drawing &amp; Canvas</div>
        <div class="shortcuts-card">
          <div class="shortcut-row">
            <span>Toggle Brushes &amp; Pigments</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">B</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Undo last stroke</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">${modKey}</kbd><span class="shortcut-or">+</span><kbd class="kbd-cap">Z</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Redo undone stroke</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">${modKey}</kbd><span class="shortcut-or">+</span><kbd class="kbd-cap">${IS_MAC_PLATFORM ? "⇧Z" : "Y"}</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Close drawer or clear selection</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Esc</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Show / hide this shortcuts guide</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">?</kbd></span>
          </div>
        </div>
      </div>

      <div class="shortcuts-group">
        <div class="atlas-eyebrow">Mouse Wheel &amp; Trackpad</div>
        <div class="shortcuts-card">
          <div class="shortcut-row">
            <span>Adjust brush size <span class="shortcut-or">(Draw mode)</span></span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Scroll</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Adjust brush opacity 5% <span class="shortcut-or">(Draw mode)</span></span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Shift</kbd><span class="shortcut-or">+</span><kbd class="kbd-cap">Scroll</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Zoom at cursor <span class="shortcut-or">(Pan · Select · Gazer)</span></span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Scroll</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Pan canvas <span class="shortcut-or">(Pan · Select · Gazer)</span></span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Shift</kbd><span class="shortcut-or">+</span><kbd class="kbd-cap">Scroll</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Temp zoom / pan while drawing</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Space</kbd><span class="shortcut-or">+</span><kbd class="kbd-cap">Scroll</kbd></span>
          </div>
          <div class="shortcut-row">
            <span>Trackpad zoom &amp; two-finger pan</span>
            <span class="shortcut-keys"><kbd class="kbd-cap">Pinch</kbd><span class="shortcut-or">/</span><kbd class="kbd-cap">2-Finger</kbd></span>
          </div>
        </div>
      </div>

      <button class="btn primary full" id="btn-close-modal-bottom">Got it</button>
    `;
  } else if (state.activeModal === "archive") {
    const manifest = state.archiveManifest;
    const snapshots = manifest?.snapshots || [];
    const frames = [...snapshots].reverse();
    if (frames.length > 0 && (state.timelapseIndex >= frames.length || state.timelapseIndex < 0)) {
      state.timelapseIndex = frames.length - 1;
    }
    const activeFrame = frames[state.timelapseIndex] || frames[frames.length - 1] || null;
    const speedLabel = ["1×", "2×", "4×"][state.timelapseSpeedStep] || "1×";
    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Wall Archive · 4K</h2>
          <p class="sheet-subtitle">Automatic 3840×2160 snapshots of all public artwork captured every 12 hours.</p>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close Wall Archive">✕</button>
      </div>
      <div class="btn-row">
        <button class="btn primary" id="btn-export-4k" ${state.exporting4k ? "disabled" : ""}>${state.exporting4k ? "Rendering 4K…" : "Save Current Wall (4K PNG)"}</button>
        <button class="btn" id="btn-refresh-archive" ${state.archiveLoading ? "disabled" : ""}>${state.archiveLoading ? "Loading…" : "Refresh"}</button>
      </div>
      ${state.archiveError ? `
        <div class="metric-card"><span class="metric-foot">Could not load archive right now (${escapeHtml(state.archiveError)}).</span></div>
      ` : state.archiveLoading && !manifest ? `
        <div class="metric-card"><span class="metric-foot">Loading 4K snapshot archive…</span></div>
      ` : snapshots.length === 0 ? `
        <div class="metric-card" style="gap:6px;">
          <span class="medium-name">No scheduled snapshots archived yet</span>
          <span class="metric-foot">The 12-hour archive automatically saves a 4K (3840×2160) snapshot of the full wall here once the GitHub Action runs. You can also save an instant 4K PNG of your current wall right now using the button above.</span>
        </div>
      ` : `
        ${activeFrame ? `
          <div class="timelapse-card">
            <div class="timelapse-head">
              <span class="timelapse-title">✦ Wall Time-Lapse</span>
              <span id="timelapse-counter" class="timelapse-counter">Frame ${state.timelapseIndex + 1} / ${frames.length}</span>
            </div>
            <div class="timelapse-stage">
              <img id="timelapse-img" src="./${escapeHtml(activeFrame.thumbPath)}" alt="Wall time-lapse frame" />
              <span id="timelapse-caption" class="timelapse-caption">${escapeHtml(formatArchiveTimestamp(activeFrame.capturedAt))} · ${Number(activeFrame.strokeCount || 0)} strokes</span>
            </div>
            <div class="timelapse-controls">
              <button id="timelapse-play" class="timelapse-play-btn" aria-label="Play or pause time-lapse" ${frames.length <= 1 ? "disabled" : ""}>${state.timelapsePlaying ? "❚❚" : "▶"}</button>
              ${frames.length > 1
                ? `<input id="timelapse-scrubber" class="timelapse-scrubber" type="range" min="0" max="${frames.length - 1}" step="1" value="${state.timelapseIndex}" aria-label="Time-lapse timeline scrubber" />`
                : `<span style="flex:1;font-size:12px;opacity:0.75;">Time-lapse activates automatically once 2+ snapshots are archived.</span>`}
              <button id="timelapse-speed" class="timelapse-speed-btn" ${frames.length <= 1 ? "disabled" : ""}>${speedLabel}</button>
            </div>
          </div>
        ` : ""}
        <div class="archive-grid">
          ${snapshots.map((snap) => `
            <div class="archive-card">
              <div class="archive-thumb-wrap">
                <img class="archive-thumb" src="./${escapeHtml(snap.thumbPath)}" alt="PubWall 4K snapshot from ${escapeHtml(snap.capturedAt)}" loading="lazy" />
                <span class="archive-res-tag">${escapeHtml(snap.width || 3840)}×${escapeHtml(snap.height || 2160)}</span>
              </div>
              <div class="archive-body">
                <div>
                  <div class="archive-meta-title">${escapeHtml(formatArchiveTimestamp(snap.capturedAt))}</div>
                  <div class="archive-meta-sub">${Number(snap.strokeCount || 0)} stroke${Number(snap.strokeCount || 0) === 1 ? "" : "s"} · ${Number(snap.artistCount || 0)} artist${Number(snap.artistCount || 0) === 1 ? "" : "s"}</div>
                </div>
                <div class="btn-row">
                  <a class="btn primary" href="./${escapeHtml(snap.imagePath)}" target="_blank" rel="noopener">View 4K</a>
                  <a class="btn" href="./${escapeHtml(snap.imagePath)}" download="${escapeHtml(snap.id || "pubwall-4k")}.png">Download 4K</a>
                </div>
              </div>
            </div>
          `).join("")}
        </div>
      `}
      <button class="btn full" id="btn-close-modal-bottom">Close</button>
    `;
  } else if (state.activeModal === "safety") {
    const artists = computeOtherArtists();
    const blocked = profile.blockedUserIds || [];
    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Wall Safety &amp; Hidden Artists</h2>
          <p class="sheet-subtitle">Preview each artist's drawings, locate them on the wall, or tap any drawing in Select or Wall Gazer mode to inspect, report, or hide.</p>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close Wall Safety">✕</button>
      </div>
      <h3 style="margin:0;font-size:15px;">Artists on the Wall</h3>
      ${artists.length === 0
        ? `<div class="metric-card"><span class="metric-foot">No drawings from other artists are currently on the wall.</span></div>`
        : artists.map((entry) => {
            const sec = parseSector(entry.latestChunkId);
            const secLabel = sec ? `Sector (${sec[0]}, ${sec[1]})` : entry.latestChunkId;
            return `
              <div class="artist-card">
                <div class="artist-top">
                  <canvas class="artist-thumb" data-thumb-uid="${escapeHtml(entry.userId)}"></canvas>
                  <div style="flex:1;">
                    <div class="medium-name">${escapeHtml(entry.authorName)} ${entry.isInCurrentSector ? '<span class="badge sage" style="margin-left:4px;">NEARBY</span>' : ""}</div>
                    <div class="medium-desc">${entry.strokeCount} stroke${entry.strokeCount === 1 ? "" : "s"} · ${escapeHtml(secLabel)}</div>
                    <button class="locate-link" data-locate-uid="${escapeHtml(entry.userId)}">Locate on Wall →</button>
                  </div>
                </div>
                <div class="quiet-moderation-row">
                  <button type="button" class="quiet-action-link" data-report-uid="${escapeHtml(entry.userId)}">Report</button>
                  <span class="quiet-action-sep" aria-hidden="true">·</span>
                  <button type="button" class="quiet-action-link" data-block-uid="${escapeHtml(entry.userId)}" data-block-name="${escapeHtml(entry.authorName)}">Hide</button>
                </div>
              </div>
            `;
          }).join("")}
      <div class="divider"></div>
      <h3 style="margin:0;font-size:15px;">Hidden Artists (${blocked.length})</h3>
      ${blocked.length === 0
        ? `<p class="sheet-subtitle">You haven't hidden any artists.</p>`
        : blocked.map((uid) => `
            <div class="sector-card" style="cursor:default;">
              <span style="font-size:13px;">Hidden Artist (${escapeHtml(uid.slice(0, 8))}…)</span>
              <button class="locate-link" data-unblock-uid="${escapeHtml(uid)}">Unhide</button>
            </div>
          `).join("")}
    `;
  } else if (state.activeModal === "admin" && canModerate()) {
    const reports = state.adminReports || [];
    const artists = state.adminArtists || [];
    const staffMembers = state.staffMembers || [];
    const staffByUid = new Map(staffMembers.map((m) => [m.userId || m.id, m]));
    const strokesByUid = new Map();
    for (const s of state.mergedCloudStrokes) {
      if (!s.userId) continue;
      strokesByUid.set(s.userId, (strokesByUid.get(s.userId) || 0) + 1);
    }
    const q = String(state.adminSearch || "").trim().toLowerCase();
    const filteredArtists = q
      ? artists.filter((a) => String(a.artistName || "").toLowerCase().includes(q) || String(a.userId || "").toLowerCase().includes(q))
      : artists;
    const bucket = currentHourBucket();
    const reasonLabels = {
      hate_or_harassment: "Hate speech or harassment",
      explicit_content: "Explicit or adult imagery",
      spam_or_vandalism: "Spam or vandalism",
      other: "Other guideline violation"
    };

    let tabHtml = "";
    if (state.adminTab === "reports") {
      tabHtml = reports.length === 0
        ? `<div class="metric-card"><span class="medium-name" style="color:var(--sage);">✓ All clear</span><span class="metric-foot">No open community reports on the wall right now.</span></div>`
        : reports.map((r) => {
            const sec = parseSector(r.chunkId);
            const secLabel = sec ? `Sector (${sec[0]}, ${sec[1]})` : String(r.chunkId || "c_0_0");
            const rLabel = reasonLabels[r.reason] || String(r.reason || "Report");
            return `
              <div class="admin-card report">
                <div class="admin-card-head">
                  <span class="badge" style="background:rgba(184,74,50,0.14);color:var(--terracotta);">${escapeHtml(rLabel)}</span>
                  <span style="font-size:11.5px;color:var(--muted);">${escapeHtml(secLabel)}</span>
                </div>
                <div class="medium-name">Artist: ${escapeHtml(r.reportedAuthorName || "Wall Artist")}</div>
                ${r.details ? `<div class="medium-desc">"${escapeHtml(r.details)}"</div>` : ""}
                <div style="font-size:11px;color:var(--muted);">Stroke ${escapeHtml(String(r.strokeId || "").slice(0, 12))}… · UID ${escapeHtml(String(r.reportedUserId || "").slice(0, 8))}…</div>
                <div class="admin-chip-row">
                  <button class="quota-step-btn" data-admin-jump-report="${escapeHtml(r.id)}">Jump to Spot</button>
                  <button class="quota-step-btn accent" data-admin-delete-resolve="${escapeHtml(r.id)}">Delete Stroke &amp; Resolve</button>
                  <button class="quiet-action-link" data-admin-dismiss-report="${escapeHtml(r.id)}">Dismiss</button>
                </div>
              </div>
            `;
          }).join("");
    } else if (state.adminTab === "artists") {
      tabHtml = `
        <input class="text-input" id="admin-artist-search" maxlength="60" value="${escapeHtml(state.adminSearch || "")}" placeholder="Search artist name or UID" aria-label="Search artist name or UID" />
        ${filteredArtists.length === 0
          ? `<div class="metric-card"><span class="metric-foot">No matching artists found.</span></div>`
          : filteredArtists.map((a) => {
              const uid = a.userId || a.id;
              const isSelf = state.user && uid === state.user.uid;
              const staffRec = staffByUid.get(uid);
              const dRole = staffRec ? String(staffRec.role || "").toLowerCase() : "none";
              const bonus = Math.max(0, Math.min(MAX_EXTRA_HOURLY_QUOTA, Math.floor(Number(a.extraHourlyQuota || 0))));
              const maxHr = MAX_STROKES_PER_HOUR + bonus;
              const used = a.hourBucket === bucket ? Math.min(maxHr, Number(a.strokesThisHour || 0)) : 0;
              const liveCount = strokesByUid.get(uid) || 0;
              const leaseSlots = Math.max(0, Math.min(MAX_STUDIO_LEASE_SLOTS, Math.floor(Number(a.studioLeaseSlots || 0))));
              return `
                <div class="admin-card ${isSelf ? "self" : ""}">
                  <div class="admin-card-head">
                    <div class="admin-chip-row">
                      <span class="medium-name">${escapeHtml(a.artistName || "Wall Artist")}</span>
                      ${isSelf ? `<span class="badge ochre">YOU</span>` : ""}
                      ${dRole === "admin" ? `<span class="badge" style="background:var(--ink);color:var(--ochre-soft);">ADMIN</span>` : ""}
                      ${dRole === "moderator" ? `<span class="badge" style="background:var(--terracotta);color:#FFF;">MOD</span>` : ""}
                    </div>
                    <strong style="font-size:13px;color:${bonus > 0 ? "var(--terracotta)" : "var(--ink)"};">${used}/${maxHr} hr</strong>
                  </div>
                  <div class="medium-desc">${Number(a.totalStrokes || 0)} total strokes${bonus > 0 ? ` · +${bonus}/hr bonus` : ""} · UID ${escapeHtml(uid.slice(0, 8))}…</div>
                  ${isAdminUser() ? `
                    <div class="admin-chip-row">
                      <button class="quota-step-btn" data-admin-quota-uid="${escapeHtml(uid)}" data-admin-quota-val="${bonus + 15}" data-admin-quota-name="${escapeHtml(a.artistName || "Wall Artist")}">+15</button>
                      <button class="quota-step-btn" data-admin-quota-uid="${escapeHtml(uid)}" data-admin-quota-val="${bonus + 30}" data-admin-quota-name="${escapeHtml(a.artistName || "Wall Artist")}">+30</button>
                      <button class="quota-step-btn" data-admin-quota-uid="${escapeHtml(uid)}" data-admin-quota-val="${bonus + 100}" data-admin-quota-name="${escapeHtml(a.artistName || "Wall Artist")}">+100</button>
                      ${bonus > 0 ? `<button class="quota-step-btn" data-admin-quota-uid="${escapeHtml(uid)}" data-admin-quota-val="0" data-admin-quota-name="${escapeHtml(a.artistName || "Wall Artist")}">Base (${MAX_STROKES_PER_HOUR})</button>` : ""}
                      ${used > 0 ? `<button class="quota-step-btn accent" data-admin-refill-uid="${escapeHtml(uid)}" data-admin-refill-name="${escapeHtml(a.artistName || "Wall Artist")}">Refill Hr</button>` : ""}
                    </div>
                    <div class="admin-lease-row">
                      <span class="badge ${leaseSlots > 0 ? "sage" : "ochre"}">STUDIOS: ${leaseSlots}</span>
                      ${leaseSlots > 0 ? `<button class="quota-step-btn" data-admin-lease-uid="${escapeHtml(uid)}" data-admin-lease-val="${Math.max(0, leaseSlots - 1)}" data-admin-lease-name="${escapeHtml(a.artistName || "Wall Artist")}">-1 Lease</button>` : ""}
                      <button class="quota-step-btn" data-admin-lease-uid="${escapeHtml(uid)}" data-admin-lease-val="${Math.min(MAX_STUDIO_LEASE_SLOTS, leaseSlots + 1)}" data-admin-lease-name="${escapeHtml(a.artistName || "Wall Artist")}">+1 Lease</button>
                      <button class="quota-step-btn accent" data-admin-lease-uid="${escapeHtml(uid)}" data-admin-lease-val="${Math.min(MAX_STUDIO_LEASE_SLOTS, leaseSlots + 3)}" data-admin-lease-name="${escapeHtml(a.artistName || "Wall Artist")}">+3 Lease</button>
                    </div>
                  ` : ""}
                  <div class="admin-chip-row" style="padding-top:4px;border-top:1px solid rgba(214,207,195,0.6);">
                    ${liveCount > 0 ? `<button class="locate-link" data-admin-locate-uid="${escapeHtml(uid)}">Locate (${liveCount})</button>` : ""}
                    <button class="quiet-action-link danger" data-admin-purge-uid="${escapeHtml(uid)}" data-admin-purge-name="${escapeHtml(a.artistName || "Wall Artist")}">Delete Strokes</button>
                    ${isAdminUser() && !isSelf ? (
                      dRole === "none"
                        ? `<button class="quiet-action-link" data-admin-role-uid="${escapeHtml(uid)}" data-admin-role-val="moderator" data-admin-role-name="${escapeHtml(a.artistName || "Wall Artist")}">Make Mod</button>`
                        : dRole === "moderator"
                          ? `<button class="quiet-action-link" data-admin-role-uid="${escapeHtml(uid)}" data-admin-role-val="admin" data-admin-role-name="${escapeHtml(a.artistName || "Wall Artist")}">Promote Admin</button>
                             <button class="quiet-action-link" data-admin-role-uid="${escapeHtml(uid)}" data-admin-role-val="none" data-admin-role-name="${escapeHtml(a.artistName || "Wall Artist")}">Revoke Mod</button>`
                          : `<button class="quiet-action-link" data-admin-role-uid="${escapeHtml(uid)}" data-admin-role-val="none" data-admin-role-name="${escapeHtml(a.artistName || "Wall Artist")}">Revoke Admin</button>`
                    ) : ""}
                  </div>
                </div>
              `;
            }).join("")}
      `;
    } else {
      const alertInfo = state.artistAlertStatus;
      const allStudios = state.adminAllStudios || [];
      tabHtml = `
        <h3 style="margin:0;font-size:15px;">Staff Roster</h3>
        <div class="sync-card" style="flex-direction:row;align-items:center;justify-content:space-between;">
          <div>
            <div style="font-size:13.5px;font-weight:700;">${escapeHtml(PUBLIC_CONTACT_EMAIL)}</div>
            <div style="font-size:12px;opacity:0.8;">Primary Owner · Permanent Super Admin</div>
          </div>
          <span class="badge ochre">OWNER</span>
        </div>
        ${staffMembers.length === 0
          ? `<p class="sheet-subtitle">No delegated moderators or co-admins yet. Use the Quotas tab to appoint any artist.</p>`
          : staffMembers.map((m) => {
              const uid = m.userId || m.id;
              return `
                <div class="sector-card" style="cursor:default;">
                  <div>
                    <div class="medium-name">${escapeHtml(m.artistName || "Staff")} <span class="badge ${m.role === "admin" ? "ochre" : "sage"}" style="margin-left:4px;">${escapeHtml(String(m.role || "mod").toUpperCase())}</span></div>
                    <div class="medium-desc">UID ${escapeHtml(uid.slice(0, 10))}…</div>
                  </div>
                  ${isAdminUser() && state.user && uid !== state.user.uid
                    ? `<button class="quiet-action-link danger" data-admin-role-uid="${escapeHtml(uid)}" data-admin-role-val="none" data-admin-role-name="${escapeHtml(m.artistName || "Staff")}">Revoke</button>`
                    : ""}
                </div>
              `;
            }).join("")}
        ${isAdminUser() ? `
          <div class="divider"></div>
          <h3 style="margin:0;font-size:15px;">Private Studios (${allStudios.length})</h3>
          ${allStudios.length === 0
            ? `<p class="sheet-subtitle">No Private Studios created yet.</p>`
            : allStudios.map((st) => {
                const inGrace = st.leaseStatus === "grace";
                const toneMeta = studioSurfaceToneById(st.surfaceTone);
                return `
                  <div class="admin-card">
                    <div class="admin-card-head">
                      <div class="admin-chip-row">
                        <span class="space-tone-dot" style="background:${toneMeta.bgHex};"></span>
                        <span class="medium-name">${escapeHtml(st.name)}</span>
                        <span class="badge ${inGrace ? "ochre" : "sage"}">${inGrace ? `GRACE (${formatGraceDaysRemaining(st)}d)` : "ACTIVE"}</span>
                      </div>
                      <button type="button" class="quota-step-btn ${inGrace ? "accent" : ""}" data-admin-studio-status="${escapeHtml(st.id)}" data-admin-studio-next="${inGrace ? "active" : "grace"}">${inGrace ? "Reactivate" : "Start 90d Grace"}</button>
                    </div>
                    <div class="medium-desc">Owner: ${escapeHtml(st.ownerName)} · ${st.memberIds.length} member${st.memberIds.length === 1 ? "" : "s"} · ${escapeHtml(toneMeta.displayName)}</div>
                  </div>
                `;
              }).join("")}
          <div class="divider"></div>
          <div class="admin-card" style="border-color:rgba(201,142,52,0.6);">
            <div class="admin-card-head">
              <strong style="font-size:14px;">New-Artist Email Alerts</strong>
              <button class="locate-link" id="btn-refresh-alert-status">Refresh</button>
            </div>
            <div class="medium-desc">Recipient: <strong>${escapeHtml(alertInfo?.alertRecipient || PUBLIC_CONTACT_EMAIL)}</strong></div>
            <div class="medium-desc">${alertInfo
              ? `Tracked artists: ${alertInfo.notifiedUserIds.length} · Last check: ${escapeHtml(alertInfo.lastCheckedAt || "Pending")}`
              : "Runs automatically every 15 minutes via GitHub Actions once RESEND_API_KEY (or SMTP_USER + SMTP_PASS) is added to your GitHub repository Secrets."}</div>
            ${alertInfo?.lastNotifiedArtistName ? `<div style="font-size:12px;color:var(--sage);font-weight:600;">Latest alerted artist: ${escapeHtml(alertInfo.lastNotifiedArtistName)}</div>` : ""}
          </div>
        ` : ""}
      `;
    }

    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Admin &amp; Mod Console</h2>
          <p class="sheet-subtitle">Remove strokes, review reports, adjust hourly quotas, and manage studio leases.</p>
        </div>
        <span class="badge" style="background:${isAdminUser() ? "var(--ink)" : "var(--terracotta)"};color:${isAdminUser() ? "var(--ochre-soft)" : "#FFF"};">${isAdminUser() ? "SUPER ADMIN" : "MODERATOR"}</span>
      </div>
      <div class="admin-stat-strip">
        <div class="metric-card"><span class="metric-label">Reports</span><span class="metric-value" style="color:${reports.length ? "var(--terracotta)" : "var(--sage)"}">${reports.length}</span></div>
        <div class="metric-card"><span class="metric-label">Artists</span><span class="metric-value">${artists.length}</span></div>
        <div class="metric-card"><span class="metric-label">Staff</span><span class="metric-value" style="color:var(--ochre)">${staffMembers.length + 1}</span></div>
      </div>
      <div class="admin-tab-row" role="tablist" aria-label="Admin console sections">
        <button type="button" role="tab" aria-selected="${state.adminTab === "reports" ? "true" : "false"}" class="admin-tab-btn ${state.adminTab === "reports" ? "active" : ""}" data-admin-tab="reports">Reports (${reports.length})</button>
        <button type="button" role="tab" aria-selected="${state.adminTab === "artists" ? "true" : "false"}" class="admin-tab-btn ${state.adminTab === "artists" ? "active" : ""}" data-admin-tab="artists">Quotas (${artists.length})</button>
        <button type="button" role="tab" aria-selected="${state.adminTab === "staff" ? "true" : "false"}" class="admin-tab-btn ${state.adminTab === "staff" ? "active" : ""}" data-admin-tab="staff">Studios &amp; Staff</button>
      </div>
      ${tabHtml}
      <button type="button" class="btn full" id="btn-close-modal">Close</button>
    `;
  } else if (state.activeModal === "mod_delete_stroke" && state.modDeleteStrokeTarget) {
    const t = state.modDeleteStrokeTarget;
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Delete this stroke?</h2>
      <p class="sheet-subtitle">This permanently removes the selected stroke by ${escapeHtml(t.authorName || "Wall Artist")} from the live public wall for everyone.</p>
      <div class="btn-row">
        <button type="button" class="btn" id="btn-close-modal">Cancel</button>
        <button type="button" class="btn terracotta" id="btn-confirm-mod-delete-stroke">Delete Stroke</button>
      </div>
    `;
  } else if (state.activeModal === "delete_selected_area" && state.deleteAreaTarget) {
    const t = state.deleteAreaTarget;
    const count = t.strokes.length;
    const inPrivateModal = Boolean(activePrivateStudio());
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Delete ${count} selected stroke${count === 1 ? "" : "s"}?</h2>
      <p class="sheet-subtitle">This permanently removes ${escapeHtml(t.label)} from ${inPrivateModal ? "this private studio" : state.user ? "the live public wall for everyone" : "this browser"}.</p>
      <div class="btn-row">
        <button type="button" class="btn" id="btn-close-modal">Cancel</button>
        <button type="button" class="btn terracotta" id="btn-confirm-delete-area">Delete ${count} Stroke${count === 1 ? "" : "s"}</button>
      </div>
    `;
  } else if (state.activeModal === "mod_purge_artist" && state.modPurgeArtistTarget) {
    const t = state.modPurgeArtistTarget;
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Delete recent strokes by ${escapeHtml(t.artistName || "Wall Artist")}?</h2>
      <p class="sheet-subtitle">This permanently removes up to 50 public strokes authored by ${escapeHtml(t.artistName || "Wall Artist")} from the live wall.</p>
      <div class="btn-row">
        <button class="btn" id="btn-close-modal">Cancel</button>
        <button class="btn terracotta" id="btn-confirm-mod-purge">Delete Strokes</button>
      </div>
    `;
  } else if (state.activeModal === "guidelines") {
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">PubWall™ Community Guidelines</h2>
      <p class="sheet-subtitle">PubWall is a shared public canvas. Before drawing live, please agree to keep the wall welcoming and safe:</p>
      <ul style="margin:0;padding-left:18px;font-size:13px;line-height:1.6;">
        <li>Keep artwork PG-13 and respectful — no hate speech, harassment, slurs, or explicit imagery.</li>
        <li>Share the space fairly — 30 strokes per hour keeps a friendly pace for every artist.</li>
        <li>Report inappropriate drawings or hide artists anytime from Wall Safety or by tapping any stroke in Select or Wall Gazer mode.</li>
      </ul>
      <div class="btn-row">
        <button class="btn" id="btn-guidelines-signout">Sign Out</button>
        <button class="btn primary" id="btn-guidelines-accept">I Agree — Enter Wall</button>
      </div>
    `;
  } else if (state.activeModal === "report" && state.reportTarget) {
    const t = state.reportTarget;
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Report Artwork · ${escapeHtml(t.authorName)}</h2>
      <label for="report-reason-select" style="font-size:13px;font-weight:600;">Reason</label>
      <select class="text-input" id="report-reason-select">
        <option value="spam_or_vandalism">Spam or vandalism</option>
        <option value="hate_or_harassment">Hate speech or harassment</option>
        <option value="explicit_content">Explicit or adult imagery</option>
        <option value="other">Other guideline violation</option>
      </select>
      <textarea class="text-input" id="report-details-input" rows="3" maxlength="300" aria-label="Optional report details" placeholder="Optional details (max 300 chars)"></textarea>
      <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
        <input type="checkbox" id="report-also-block" checked /> Also hide this artist's strokes from my wall
      </label>
      <div class="btn-row">
        <button class="btn" id="btn-close-modal">Cancel</button>
        <button class="btn terracotta" id="btn-submit-report">Submit Report</button>
      </div>
    `;
  } else if (state.activeModal === "block" && state.blockTarget) {
    const t = state.blockTarget;
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Hide ${escapeHtml(t.authorName || "Wall Artist")}?</h2>
      <p class="sheet-subtitle">Their drawings will be hidden from your view of the wall. You can unhide them anytime in Wall Safety.</p>
      <div class="btn-row">
        <button class="btn" id="btn-close-modal">Cancel</button>
        <button class="btn primary" id="btn-confirm-block">Hide Artist</button>
      </div>
    `;
  } else if (state.activeModal === "clear") {
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Clear Local Browser Data?</h2>
      <p class="sheet-subtitle">This erases your browser cookie ID, saved local strokes, hourly quota counter, and local tool progression. It does not affect any signed-in cloud account.</p>
      <div class="btn-row">
        <button class="btn" id="btn-close-modal">Cancel</button>
        <button class="btn terracotta" id="btn-confirm-clear">Clear Local Data</button>
      </div>
    `;
  } else if (state.activeModal === "delete") {
    const needsPassword = Boolean(state.user && cloud.isEmailPasswordUser(state.user));
    inner = `
      <div class="sheet-handle"></div>
      <h2 class="sheet-title" id="modal-sheet-title">Delete PubWall Account?</h2>
      <p class="sheet-subtitle">This permanently deletes your artist profile, daily streak, public wall strokes, admires, saved corners, submitted reports, and sign-in account. Delete any owned Private Studios first if you want them removed. This action cannot be undone.</p>
      ${needsPassword ? `
        <div class="auth-field-group">
          <label class="auth-label" for="delete-reauth-password">Confirm your PubWall password</label>
          <input class="text-input" id="delete-reauth-password" type="password" autocomplete="current-password" placeholder="Enter your password to confirm" value="${escapeHtml(state.deleteReauthPassword || "")}" ${state.deleteBusy ? "disabled" : ""} />
        </div>
      ` : ""}
      ${state.deleteError ? `<div class="auth-alert error" role="alert">${escapeHtml(state.deleteError)}</div>` : ""}
      <div class="btn-row">
        <button class="btn" id="btn-close-modal" ${state.deleteBusy ? "disabled" : ""}>Cancel</button>
        <button class="btn terracotta" id="btn-confirm-delete" ${state.deleteBusy ? "disabled" : ""}>${state.deleteBusy ? "Deleting…" : "Delete Permanently"}</button>
      </div>
    `;
  } else if (state.activeModal === "local_signin_nudge") {
    const unsynced = Math.max(1, countUnpublishedLocalStrokes());
    inner = `
      <div class="sheet-handle"></div>
      <div class="local-nudge-badge">Not on the live wall</div>
      <h2 class="sheet-title" id="modal-sheet-title">Only you can see these strokes</h2>
      <p class="sheet-subtitle">You have <strong>${unsynced} stroke${unsynced === 1 ? "" : "s"}</strong> saved only in this browser. Nobody else on PubWall can see your art yet — sign in with Google or a quick PubWall account to publish them straight to the live shared wall.</p>
      <div class="btn-row">
        <button class="btn" id="btn-local-nudge-later">Keep Drawing Locally</button>
        <button class="btn terracotta" id="btn-local-nudge-signin">Publish to Live Wall</button>
      </div>
    `;
  } else if (state.activeModal === "auth") {
    const unsynced = countUnpublishedLocalStrokes();
    const inApp = detectInAppBrowser();
    const reason = state.authModalReason || "default";
    const tab = state.authTab || "signin";
    const headingMap = {
      publish: unsynced > 0
        ? `Publish ${unsynced} local stroke${unsynced === 1 ? "" : "s"}`
        : "Join the Live Wall",
      admire: "Sign in to admire artwork",
      private_studios: "Sign in for Private Studios",
      tv_painters: "Sign in for TV Painters Easel",
      studio_invite: "You're invited to a Private Studio",
      studio: "Sync your Artist Studio",
      default: unsynced > 0
        ? `Publish ${unsynced} local stroke${unsynced === 1 ? "" : "s"}`
        : "Sign in to PubWall"
    };
    const subtitleMap = {
      publish: unsynced > 0
        ? "Your local strokes will automatically publish to the shared limestone wall the moment you sign in."
        : "Draw live alongside artists on web & Android, keep your unlocks, and admire artwork.",
      admire: unsynced > 0
        ? `Leave quiet ♥ admires on the shared wall—plus we'll bring your ${unsynced} local stroke${unsynced === 1 ? "" : "s"} onto the live wall too.`
        : "Leave quiet ♥ admires on artwork, save corners across devices, and draw live with everyone.",
      private_studios: "Create your own invite-only infinite canvas or join a friend's studio with an invite code.",
      tv_painters: "Anyone can browse the TV Painters Gallery. Sign in to set up your own wet-on-wet oil canvas, sign it, and hang it on the gallery wall.",
      studio_invite: "Sign in with Google or a quick PubWall account and we'll drop you straight into this invite-only studio.",
      studio: "Keep your strokes, unlocked tools, and daily streak synced across every browser and device.",
      default: unsynced > 0
        ? "Sign in in seconds—your local strokes will publish automatically to the live shared wall."
        : "Draw live with artists around the world and keep your tools synced across devices."
    };
    const modalTitle = tab === "reset"
      ? "Reset PubWall Password"
      : (headingMap[reason] || headingMap.default);
    const modalSub = tab === "reset"
      ? "Enter the email for your PubWall account and we'll send you a password reset link."
      : (subtitleMap[reason] || subtitleMap.default);
    const inviteBadgeCode = (reason === "studio_invite" || state.pendingStudioInviteCode) && tab !== "reset"
      ? String(state.pendingStudioInviteCode || "").trim()
      : "";
    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          ${inviteBadgeCode ? `<div class="auth-invite-pill">Private Studio Invite · <code>${escapeHtml(inviteBadgeCode)}</code></div>` : ""}
          ${unsynced > 0 && tab !== "reset" ? `<div class="auth-draft-pill">${unsynced} local stroke${unsynced === 1 ? "" : "s"} ready to publish</div>` : ""}
          <h2 class="sheet-title" id="modal-sheet-title">${escapeHtml(modalTitle)}</h2>
          <p class="sheet-subtitle">${escapeHtml(modalSub)}</p>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close sign in">✕</button>
      </div>

      ${inApp.isInApp ? `
        <div class="auth-inapp-card" role="note">
          <div class="auth-inapp-copy">
            <strong>Opened inside ${escapeHtml(inApp.appName)}</strong>
            <span>Google Sign-In is often blocked in in-app browsers. Use a <strong>PubWall email account</strong> right below, or open pubwall.art in Safari/Chrome.</span>
          </div>
          <button type="button" class="btn" id="btn-auth-copy-url" style="padding:7px 11px;font-size:12px;white-space:nowrap;">Copy Link</button>
        </div>
      ` : ""}

      ${state.authError ? `<div class="auth-alert error" role="alert">${escapeHtml(state.authError)}</div>` : ""}
      ${state.authInfo ? `<div class="auth-alert info" role="status">${escapeHtml(state.authInfo)}</div>` : ""}

      ${tab !== "reset" ? `
        <button type="button" class="auth-google-btn" id="btn-auth-google" ${state.authBusy ? "disabled" : ""}>
          <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true">
            <path fill="#4285F4" d="M23.49 12.27c0-.79-.07-1.55-.2-2.27H12v4.3h6.45a5.52 5.52 0 0 1-2.39 3.62v3.01h3.87c2.26-2.08 3.56-5.15 3.56-8.66z"/>
            <path fill="#34A853" d="M12 24c3.24 0 5.95-1.07 7.93-2.91l-3.87-3.01c-1.07.72-2.45 1.15-4.06 1.15-3.12 0-5.77-2.11-6.72-4.95H1.28v3.1A12 12 0 0 0 12 24z"/>
            <path fill="#FBBC05" d="M5.28 14.28A7.22 7.22 0 0 1 4.9 12c0-.79.14-1.56.38-2.28v-3.1H1.28A12 12 0 0 0 0 12c0 1.94.46 3.77 1.28 5.38l4-3.1z"/>
            <path fill="#EA4335" d="M12 4.77c1.76 0 3.34.61 4.58 1.8l3.44-3.44C17.94 1.19 15.23 0 12 0A12 12 0 0 0 1.28 6.62l4 3.1c.95-2.84 3.6-4.95 6.72-4.95z"/>
          </svg>
          <span>${state.authBusy ? "Connecting…" : "Continue with Google"}</span>
        </button>

        <div class="auth-or-divider" aria-hidden="true">
          <span>or use a PubWall account</span>
        </div>

        <div class="auth-tab-row" role="tablist" aria-label="PubWall account mode">
          <button type="button" role="tab" aria-selected="${tab === "signin" ? "true" : "false"}" class="auth-tab-btn ${tab === "signin" ? "active" : ""}" data-auth-tab="signin" ${state.authBusy ? "disabled" : ""}>Sign In</button>
          <button type="button" role="tab" aria-selected="${tab === "signup" ? "true" : "false"}" class="auth-tab-btn ${tab === "signup" ? "active" : ""}" data-auth-tab="signup" ${state.authBusy ? "disabled" : ""}>Create Account</button>
        </div>
      ` : ""}

      <form id="auth-email-form" class="auth-form" novalidate>
        ${tab === "signup" ? `
          <div class="auth-field-group">
            <label class="auth-label" for="auth-artist-name">Artist Signature <span style="opacity:0.65;font-weight:500;">(optional)</span></label>
            <input class="text-input" id="auth-artist-name" type="text" maxlength="40" autocomplete="nickname" placeholder="e.g. Chalk Wanderer" value="${escapeHtml(state.authArtistName || "")}" ${state.authBusy ? "disabled" : ""} />
          </div>
        ` : ""}
        <div class="auth-field-group">
          <label class="auth-label" for="auth-email-input">Email</label>
          <input class="text-input" id="auth-email-input" type="email" inputmode="email" autocomplete="email" placeholder="you@example.com" value="${escapeHtml(state.authEmail || "")}" ${state.authBusy ? "disabled" : ""} required />
        </div>
        ${tab !== "reset" ? `
          <div class="auth-field-group">
            <div class="auth-label-row">
              <label class="auth-label" for="auth-password-input">Password</label>
              ${tab === "signin" ? `<button type="button" class="auth-link-btn" id="btn-auth-forgot" ${state.authBusy ? "disabled" : ""}>Forgot password?</button>` : `<span class="auth-hint-inline">Min 6 characters</span>`}
            </div>
            <div class="auth-password-wrap">
              <input class="text-input" id="auth-password-input" type="${state.authShowPassword ? "text" : "password"}" autocomplete="${tab === "signup" ? "new-password" : "current-password"}" placeholder="${tab === "signup" ? "Create a password" : "Enter your password"}" value="${escapeHtml(state.authPassword || "")}" ${state.authBusy ? "disabled" : ""} required />
              <button type="button" class="auth-toggle-pw" id="btn-auth-toggle-pw" aria-label="${state.authShowPassword ? "Hide password" : "Show password"}">${state.authShowPassword ? "Hide" : "Show"}</button>
            </div>
          </div>
        ` : ""}
        <button type="submit" class="btn ${unsynced > 0 && tab !== "reset" ? "terracotta" : "primary"} full" id="btn-auth-submit" ${state.authBusy ? "disabled" : ""}>
          ${state.authBusy
            ? "Please wait…"
            : tab === "reset"
              ? "Send Password Reset Email"
              : tab === "signup"
                ? (unsynced > 0 ? `Create Account & Publish (${unsynced})` : "Create PubWall Account")
                : (unsynced > 0 ? `Sign In & Publish (${unsynced})` : "Sign In with Email")}
        </button>
        ${tab === "reset" ? `
          <button type="button" class="btn full" id="btn-auth-back-signin" ${state.authBusy ? "disabled" : ""}>← Back to Sign In</button>
        ` : ""}
      </form>
    `;
  } else if (state.activeModal === "postcard") {
    const opts = getPostcardOptions();
    const isFullPreset = opts.showBrand && opts.showCoords && opts.showDate && opts.showArtists;
    const isMinimalPreset = opts.showBrand && opts.showCoords && !opts.showDate && !opts.showArtists;
    const isCleanPreset = !opts.showBrand && !opts.showCoords && !opts.showDate && !opts.showArtists;
    const frames = [
      { id: "archival", label: "Archival Mat", swatch: "linear-gradient(135deg,#FAF6EE,#EDE3D4)" },
      { id: "gallery_dark", label: "Dark Gallery", swatch: "linear-gradient(135deg,#241E1A,#171310)" },
      { id: "studio_polaroid", label: "Studio Print", swatch: "#FFFFFF" },
      { id: "borderless", label: "Full-Bleed", swatch: "repeating-linear-gradient(45deg,#E7DDD0,#E7DDD0 5px,#D8CBB8 5px,#D8CBB8 10px)" }
    ];
    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Postcard Studio</h2>
          <p class="sheet-subtitle">Pick a frame and choose how much placard metadata to stamp on your 1600×1200 PNG.</p>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close Postcard Studio">✕</button>
      </div>

      <div class="postcard-preview-wrap">
        <canvas id="postcard-preview-canvas" class="postcard-preview-canvas" width="800" height="600" aria-label="Postcard preview"></canvas>
      </div>

      <div class="postcard-section-label">Frame Style</div>
      <div class="postcard-frame-grid" role="radiogroup" aria-label="Postcard frame style">
        ${frames.map((f) => `
          <button type="button" class="postcard-frame-chip ${opts.frame === f.id ? "active" : ""}" data-postcard-frame="${f.id}" role="radio" aria-checked="${opts.frame === f.id ? "true" : "false"}">
            <span class="postcard-frame-swatch" style="background:${f.swatch}"></span>
            <span>${escapeHtml(f.label)}</span>
          </button>
        `).join("")}
      </div>

      <div class="postcard-section-label">Metadata</div>
      <div class="postcard-preset-row">
        <button type="button" class="postcard-preset-btn ${isFullPreset ? "active" : ""}" data-postcard-preset="full">Full Archival</button>
        <button type="button" class="postcard-preset-btn ${isMinimalPreset ? "active" : ""}" data-postcard-preset="minimal">Minimal</button>
        <button type="button" class="postcard-preset-btn ${isCleanPreset ? "active" : ""}" data-postcard-preset="clean">Art Only</button>
      </div>
      <div class="postcard-meta-grid">
        <label class="postcard-meta-toggle ${opts.showBrand ? "checked" : ""}">
          <input type="checkbox" id="pc-toggle-brand" ${opts.showBrand ? "checked" : ""} />
          <span>Title &amp; Stamp</span>
        </label>
        <label class="postcard-meta-toggle ${opts.showCoords ? "checked" : ""}">
          <input type="checkbox" id="pc-toggle-coords" ${opts.showCoords ? "checked" : ""} />
          <span>Sector &amp; Coords</span>
        </label>
        <label class="postcard-meta-toggle ${opts.showDate ? "checked" : ""}">
          <input type="checkbox" id="pc-toggle-date" ${opts.showDate ? "checked" : ""} />
          <span>Date</span>
        </label>
        <label class="postcard-meta-toggle ${opts.showArtists ? "checked" : ""}">
          <input type="checkbox" id="pc-toggle-artists" ${opts.showArtists ? "checked" : ""} />
          <span>Artists in View</span>
        </label>
      </div>

      <div class="sheet-actions" style="display:flex;gap:8px;margin-top:4px;">
        <button type="button" class="btn terracotta full" id="btn-postcard-export" style="flex:1;">Download Postcard PNG</button>
        ${(typeof navigator !== "undefined" && typeof navigator.share === "function") ? `<button type="button" class="btn" id="btn-postcard-share">Share…</button>` : ""}
      </div>
    `;
  } else if (state.activeModal === "svg_export" && state.svgExportData) {
    const data = state.svgExportData;
    const kb = data.byteSize >= 1024 ? `${(data.byteSize / 1024).toFixed(1)} KB` : `${data.byteSize} B`;
    const canSaveAs = typeof window !== "undefined" && typeof window.showSaveFilePicker === "function";
    inner = `
      <div class="sheet-handle"></div>
      <div class="sheet-header">
        <div>
          <h2 class="sheet-title" id="modal-sheet-title">Vector SVG Export</h2>
          <p class="sheet-subtitle">Clean scalable paths grouped by artist layer — ready for Illustrator, Figma, or Inkscape.</p>
        </div>
        <button class="minimap-close" id="btn-close-modal" aria-label="Close Vector SVG Export">✕</button>
      </div>

      <div class="svg-preview-wrap">
        <img class="svg-preview-img" src="${escapeHtml(data.url)}" alt="Preview of selected strokes as vector SVG" />
      </div>

      <div class="svg-meta-row">
        <span class="svg-meta-file">${escapeHtml(data.filename)}</span>
        <span class="svg-meta-stats">${data.strokeCount} stroke${data.strokeCount === 1 ? "" : "s"} · ${data.artistCount} layer${data.artistCount === 1 ? "" : "s"} · ${data.width}×${data.height} · ${kb}</span>
      </div>

      <div class="sheet-actions" style="display:flex;gap:8px;flex-wrap:wrap;margin-top:4px;">
        <a class="btn terracotta full" id="btn-svg-download-link" href="${escapeHtml(data.url)}" download="${escapeHtml(data.filename)}" style="flex:1;min-width:160px;text-decoration:none;text-align:center;">Download .SVG</a>
        ${canSaveAs ? `<button type="button" class="btn" id="btn-svg-save-as">Save As…</button>` : ""}
        <button type="button" class="btn" id="btn-svg-copy">Copy SVG</button>
      </div>
    `;
  } else if (state.activeModal === "private_studios") {
    const managedStudio = state.managingStudioId
      ? state.myStudios.find((s) => s.id === state.managingStudioId) || null
      : null;
    if (managedStudio && isStudioOwner(managedStudio)) {
      const members = managedStudio.memberIds || [];
      const confirmDelete = state.confirmDeleteStudioId === managedStudio.id;
      const inGrace = isStudioGrace(managedStudio);
      inner = `
        <div class="sheet-handle"></div>
        <div class="sheet-header">
          <div>
            <h2 class="sheet-title" id="modal-sheet-title">Studio Settings</h2>
            <p class="sheet-subtitle">${escapeHtml(managedStudio.name)} · ${inGrace ? `Grace period (${formatGraceDaysRemaining(managedStudio)}d left)` : "Active lease"}</p>
          </div>
          <button class="btn" id="btn-ps-back" style="padding:7px 12px;font-size:12.5px;">← Back</button>
        </div>

        <div class="ps-section-card">
          <div class="medium-name">Studio Name &amp; Surface Tone</div>
          <div class="handle-row">
            <input class="text-input" id="ps-edit-name" maxlength="40" value="${escapeHtml(managedStudio.name)}" placeholder="Studio Name" aria-label="Studio name" ${inGrace ? "disabled" : ""} />
            <button type="button" class="btn primary" id="btn-ps-save-meta" ${state.studioBusy || inGrace ? "disabled" : ""}>Save</button>
          </div>
          <div class="ps-tone-grid" role="radiogroup" aria-label="Canvas surface tone">
            ${STUDIO_SURFACE_TONES.map((tone) => {
              const selected = managedStudio.surfaceTone === tone.id;
              return `
                <button type="button" role="radio" aria-checked="${selected ? "true" : "false"}" class="ps-tone-swatch ${selected ? "selected" : ""}" data-ps-edit-tone="${tone.id}" ${state.studioBusy || inGrace ? "disabled" : ""}>
                  <span class="ps-tone-swatch-dot" style="background:${tone.bgHex};" aria-hidden="true"></span>
                  <span class="ps-tone-swatch-text">
                    <span class="ps-tone-swatch-name">${escapeHtml(tone.displayName)}</span>
                    <span class="ps-tone-swatch-sub">${escapeHtml(tone.subtitle)}</span>
                  </span>
                </button>
              `;
            }).join("")}
          </div>
        </div>

        <div class="ps-invite-box">
          <div class="admin-card-head">
            <div>
              <div style="font-size:11px;font-weight:700;letter-spacing:0.08em;color:var(--ochre-soft);">SECRET INVITE CODE</div>
              <div class="ps-invite-code">${escapeHtml(managedStudio.inviteCode || "--------")}</div>
            </div>
            <label class="toggle-switch">
              <input type="checkbox" id="toggle-ps-invite-enabled" ${managedStudio.inviteEnabled ? "checked" : ""} ${state.studioBusy || inGrace ? "disabled" : ""} aria-label="Enable invite code" />
              <span class="toggle-slider"></span>
            </label>
          </div>
          <div style="font-size:12px;opacity:0.85;">${managedStudio.inviteEnabled ? "Anyone with this code or link can join your studio." : "Invites are paused. Turn on to let invited guests join."}</div>
          <div class="admin-chip-row">
            <button type="button" class="btn light" id="btn-ps-copy-code" style="padding:6px 11px;font-size:12px;">Copy Code</button>
            <button type="button" class="btn light" id="btn-ps-copy-link" style="padding:6px 11px;font-size:12px;">Copy Invite Link</button>
            <button type="button" class="btn" id="btn-ps-regen-code" style="padding:6px 11px;font-size:12px;background:rgba(255,255,255,0.12);color:#FFF;border-color:rgba(255,255,255,0.22);" ${state.studioBusy || inGrace ? "disabled" : ""}>Regenerate</button>
          </div>
          <div class="admin-chip-row" role="radiogroup" aria-label="Default invitee role" style="padding-top:4px;border-top:1px solid rgba(255,255,255,0.12);">
            <span style="font-size:11.5px;opacity:0.8;">Invitees join as:</span>
            <button type="button" role="radio" aria-checked="${managedStudio.inviteDefaultRole !== "visitor" ? "true" : "false"}" class="quota-step-btn ${managedStudio.inviteDefaultRole !== "visitor" ? "accent" : ""}" data-ps-default-role="collaborator" ${state.studioBusy || inGrace ? "disabled" : ""}>Collaborator (Draw)</button>
            <button type="button" role="radio" aria-checked="${managedStudio.inviteDefaultRole === "visitor" ? "true" : "false"}" class="quota-step-btn ${managedStudio.inviteDefaultRole === "visitor" ? "accent" : ""}" data-ps-default-role="visitor" ${state.studioBusy || inGrace ? "disabled" : ""}>Visitor (View)</button>
          </div>
        </div>

        <div class="ps-section-card">
          <div class="medium-name">Members (${members.length})</div>
          ${members.map((uid) => {
            const isOwn = uid === managedStudio.ownerId;
            const role = isOwn ? "owner" : (managedStudio.memberRoles?.[uid] === "visitor" ? "visitor" : "collaborator");
            const displayName = managedStudio.memberNames?.[uid] || (isOwn ? managedStudio.ownerName : "Studio Guest");
            return `
              <div class="ps-member-row">
                <div>
                  <div style="font-size:13.5px;font-weight:700;">${escapeHtml(displayName)}</div>
                  <div style="font-size:11.5px;color:var(--muted);">${isOwn ? "Studio Owner" : role === "visitor" ? "Visitor · Read-only" : "Collaborator · Can draw"}</div>
                </div>
                ${isOwn ? `<span class="badge ochre">OWNER</span>` : `
                  <div class="admin-chip-row">
                    <button type="button" class="quota-step-btn" data-ps-toggle-role="${escapeHtml(uid)}" data-ps-next-role="${role === "visitor" ? "collaborator" : "visitor"}" ${state.studioBusy || inGrace ? "disabled" : ""}>${role === "visitor" ? "Make Collaborator" : "Make Visitor"}</button>
                    <button type="button" class="quiet-action-link danger" data-ps-remove-member="${escapeHtml(uid)}" ${state.studioBusy ? "disabled" : ""}>Remove</button>
                  </div>
                `}
              </div>
            `;
          }).join("")}
        </div>

        <div class="btn-row">
          <button type="button" class="btn" id="btn-ps-export-png">${state.activeSpace === managedStudio.id ? "Export View PNG" : "Enter Studio to Export PNG"}</button>
          ${confirmDelete
            ? `<button type="button" class="btn terracotta" id="btn-ps-confirm-delete" ${state.studioBusy ? "disabled" : ""}>Confirm Delete Studio</button>`
            : `<button type="button" class="btn danger" id="btn-ps-delete-init" ${state.studioBusy ? "disabled" : ""}>Delete Studio</button>`}
        </div>
        ${confirmDelete ? `<p class="sheet-subtitle" style="color:var(--danger);margin-top:-4px;">Deleting this studio removes its invite code and canvas immediately.</p>` : ""}
      `;
    } else {
      const ownedCount = ownedStudioCount();
      const slots = totalLeaseSlots();
      const remSlots = remainingLeaseSlots();
      const canCreate = canCreateNewStudio();
      inner = `
        <div class="sheet-handle"></div>
        <h2 class="sr-only" id="modal-sheet-title">Wall Spaces</h2>

        <div class="ps-top-row">
          <div class="ps-space-list">
            <div class="ps-space-card ${state.activeSpace === "public" && !tvPainters.isOpen() ? "active" : ""}">
              <button type="button" class="ps-space-main" id="btn-enter-public-wall" aria-current="${state.activeSpace === "public" && !tvPainters.isOpen() ? "true" : "false"}">
                <div class="ps-space-left">
                  <span class="ps-tone-chip" style="background:#F4F1EA;" aria-hidden="true"></span>
                  <div class="ps-space-meta">
                    <div class="ps-space-title-row">
                      <span class="ps-space-title">Public Wall</span>
                      ${state.activeSpace === "public" && !tvPainters.isOpen() ? `<span class="badge sage">ACTIVE</span>` : ""}
                    </div>
                    <div class="ps-space-sub">Shared limestone wall · 30/hr pace</div>
                  </div>
                </div>
                <span style="font-size:12px;font-weight:700;color:var(--terracotta);">${state.activeSpace === "public" && !tvPainters.isOpen() ? "HERE" : "ENTER →"}</span>
              </button>
            </div>

            <div class="ps-space-card ${tvPainters.isOpen() ? "active" : ""}">
              <button type="button" class="ps-space-main" id="btn-enter-tv-painters" aria-current="${tvPainters.isOpen() ? "true" : "false"}">
                <div class="ps-space-left">
                  <span class="ps-tone-chip" style="background:linear-gradient(135deg,#2B4D7E,#466B2F 60%,#C98E34);" aria-hidden="true"></span>
                  <div class="ps-space-meta">
                    <div class="ps-space-title-row">
                      <span class="ps-space-title">TV Painters</span>
                      ${tvPainters.isOpen() ? `<span class="badge sage">ACTIVE</span>` : `<span class="badge ochre">GALLERY</span>`}
                    </div>
                    <div class="ps-space-sub">Wet-on-Wet Studio + Gallery · Browse free, sign in to paint</div>
                  </div>
                </div>
                <span style="font-size:12px;font-weight:700;color:var(--terracotta);">${tvPainters.isOpen() ? "HERE" : "ENTER →"}</span>
              </button>
            </div>

            ${state.myStudios.map((st) => {
              const isActive = state.activeSpace === st.id && !tvPainters.isOpen();
              const toneMeta = studioSurfaceToneById(st.surfaceTone);
              const role = myStudioRole(st);
              const inGrace = isStudioGrace(st);
              const own = isStudioOwner(st);
              return `
                <div class="ps-space-card ${isActive ? "active" : ""}">
                  <button type="button" class="ps-space-main" data-ps-enter="${escapeHtml(st.id)}" aria-current="${isActive ? "true" : "false"}">
                    <div class="ps-space-left">
                      <span class="ps-tone-chip" style="background:${toneMeta.bgHex};" aria-hidden="true"></span>
                      <div class="ps-space-meta">
                        <div class="ps-space-title-row">
                          <span class="ps-space-title">${escapeHtml(st.name)}</span>
                          ${isActive ? `<span class="badge sage">ACTIVE</span>` : ""}
                          ${inGrace ? `<span class="badge ochre">GRACE · ${formatGraceDaysRemaining(st)}d</span>` : ""}
                          ${!own ? `<span class="badge ochre">${role === "visitor" ? "VISITOR" : "COLLAB"}</span>` : ""}
                        </div>
                        <div class="ps-space-sub">${escapeHtml(toneMeta.displayName)} · ${st.memberIds.length} member${st.memberIds.length === 1 ? "" : "s"} · ∞ Ink</div>
                      </div>
                    </div>
                  </button>
                  <div class="ps-space-actions">
                    ${own
                      ? `<button type="button" class="quota-step-btn" data-ps-manage="${escapeHtml(st.id)}" aria-label="Manage ${escapeHtml(st.name)}">Manage</button>`
                      : `<button type="button" class="quiet-action-link danger" data-ps-leave="${escapeHtml(st.id)}" aria-label="Leave ${escapeHtml(st.name)}">Leave</button>`}
                  </div>
                </div>
              `;
            }).join("")}
          </div>
          <button type="button" class="minimap-close ps-close-btn" id="btn-close-modal" aria-label="Close Wall Spaces">✕</button>
        </div>

        <div class="ps-editorial-card">
          <span class="ps-eyebrow">PRIVATE STUDIOS</span>
          <h3 class="ps-headline">A little space of your own.</h3>
          <p class="ps-copy">An invite-only infinite canvas with every tool unlocked and unlimited ink.</p>
          <span class="ps-sustain-note">Studio leases help keep the public wall free for everyone.</span>
        </div>

        ${!state.user ? `
          <div class="ps-lease-card">
            <h3>Sign In for Private Studios</h3>
            <p>Open your own studio or join one with an invite code.</p>
            <button type="button" class="btn light full" id="btn-ps-signin">Sign In or Create Account</button>
          </div>
        ` : canCreate ? `
          <div class="ps-section-card">
            <div class="admin-card-head">
              <span class="medium-name">Create a Private Studio</span>
              <span class="badge sage">${isAdminUser() ? "ADMIN ACCESS" : `${remSlots} of ${slots} slot${slots === 1 ? "" : "s"} open`}</span>
            </div>
            <p class="sheet-subtitle" style="margin:0;">Infinite private canvas · all tools unlocked · invite-only.</p>
            <input class="text-input" id="ps-create-name" maxlength="40" value="${escapeHtml(state.studioCreateName || "")}" placeholder="e.g. Late Night Sketchbook" aria-label="New studio name" />
            <div class="ps-tone-grid" role="radiogroup" aria-label="Canvas surface tone">
              ${STUDIO_SURFACE_TONES.map((tone) => {
                const selected = state.studioCreateTone === tone.id;
                return `
                  <button type="button" role="radio" aria-checked="${selected ? "true" : "false"}" class="ps-tone-swatch ${selected ? "selected" : ""}" data-ps-create-tone="${tone.id}">
                    <span class="ps-tone-swatch-dot" style="background:${tone.bgHex};" aria-hidden="true"></span>
                    <span class="ps-tone-swatch-text">
                      <span class="ps-tone-swatch-name">${escapeHtml(tone.displayName)}</span>
                      <span class="ps-tone-swatch-sub">${escapeHtml(tone.subtitle)}</span>
                    </span>
                  </button>
                `;
              }).join("")}
            </div>
            <button type="button" class="btn primary full" id="btn-ps-create" ${state.studioBusy ? "disabled" : ""}>${state.studioBusy ? "Creating Studio…" : "Create Private Studio"}</button>
          </div>
        ` : `
          <div class="ps-lease-card">
            <h3>${ownedCount > 0 ? `All ${slots} Studio Slot${slots === 1 ? "" : "s"} In Use` : "Private Studio Leases"}</h3>
            <p>One private infinite wall with every tool unlocked, unlimited ink, and 90-day grace protection.</p>
            <a class="btn light full" href="mailto:${encodeURIComponent(PUBLIC_CONTACT_EMAIL)}?subject=PubWall%20Private%20Studio">Request a Private Studio Lease</a>
          </div>
        `}

        ${state.user ? `
          <div class="ps-section-card">
            <div class="medium-name">Join with Invite Code</div>
            <div class="handle-row">
              <input class="text-input" id="ps-join-code" maxlength="16" value="${escapeHtml(state.studioJoinCode || "")}" placeholder="8-CHAR CODE" aria-label="Studio invite code" style="text-transform:uppercase;letter-spacing:0.12em;font-weight:700;" />
              <button type="button" class="btn primary" id="btn-ps-join" ${state.studioBusy ? "disabled" : ""}>${state.studioBusy ? "Joining…" : "Join"}</button>
            </div>
          </div>
        ` : ""}
      `;
    }
  }

  const handleToken = '<div class="sheet-handle"></div>';
  const trimmedInner = inner.trim();
  const bodyHtml = trimmedInner.startsWith(handleToken)
    ? trimmedInner.slice(handleToken.length)
    : trimmedInner;
  const wrappedInner = `${handleToken}<div class="pubwall-sheet-scroll" id="modal-sheet-scroll">${bodyHtml}</div>`;

  const existingBackdrop = document.getElementById("modal-backdrop");
  const existingSheet = document.getElementById("modal-sheet");
  const existingScrollEl = document.getElementById("modal-sheet-scroll");
  const isSameModal = Boolean(
    existingBackdrop &&
    existingSheet &&
    lastRenderedModalType === state.activeModal
  );

  // Skip redundant DOM rebuilds when background snapshots don't change the visible modal markup
  if (isSameModal && lastRenderedModalHtml === wrappedInner && !options.resetScroll) {
    return;
  }

  let prevScrollTop = 0;
  let prevFocusId = null;
  let prevFocusValue = null;
  let prevSelectionStart = null;
  let prevSelectionEnd = null;

  if (isSameModal) {
    const scroller = existingScrollEl || existingSheet;
    prevScrollTop = options.resetScroll ? 0 : scroller.scrollTop;
    const activeEl = document.activeElement;
    if (activeEl && existingSheet.contains(activeEl) && activeEl.id && activeEl !== existingSheet) {
      prevFocusId = activeEl.id;
      if (
        (activeEl.tagName === "INPUT" && activeEl.type !== "checkbox" && activeEl.type !== "radio") ||
        activeEl.tagName === "TEXTAREA" ||
        activeEl.tagName === "SELECT"
      ) {
        prevFocusValue = activeEl.value;
      }
      try {
        if (typeof activeEl.selectionStart === "number") {
          prevSelectionStart = activeEl.selectionStart;
          prevSelectionEnd = activeEl.selectionEnd;
        }
      } catch {}
    }
    cleanupAtlasVirtualList();
    if (existingScrollEl) {
      existingScrollEl.innerHTML = bodyHtml;
    } else {
      existingSheet.innerHTML = wrappedInner;
    }
  } else {
    cleanupAtlasVirtualList();
    modalRoot.querySelectorAll(".sheet").forEach((el) => {
      if (typeof el._cleanupSwipeDrag === "function") el._cleanupSwipeDrag();
    });
    modalRoot.innerHTML = `<div class="modal-backdrop" id="modal-backdrop"><div class="sheet" id="modal-sheet" role="dialog" aria-modal="true" aria-labelledby="modal-sheet-title" tabindex="-1">${wrappedInner}</div></div>`;
  }

  lastRenderedModalType = state.activeModal;
  lastRenderedModalHtml = wrappedInner;

  const modalSheetEl = document.getElementById("modal-sheet");
  const modalScrollEl = document.getElementById("modal-sheet-scroll") || modalSheetEl;
  if (modalSheetEl && !isSameModal) {
    if (modalScrollEl && modalScrollEl.dataset.scrollBound !== "1") {
      modalScrollEl.dataset.scrollBound = "1";
      modalScrollEl.addEventListener("scroll", () => {
        if (modalScrollCooldownTimer) clearTimeout(modalScrollCooldownTimer);
        modalScrollCooldownTimer = setTimeout(() => {
          modalScrollCooldownTimer = null;
          flushDeferredModalRefresh();
        }, 220);
      }, { passive: true });
    }
    try { modalSheetEl.focus({ preventScroll: true }); } catch { modalSheetEl.focus(); }
  } else if (modalSheetEl && isSameModal) {
    if (modalScrollEl) {
      modalScrollEl.scrollTop = prevScrollTop;
    }
    if (prevFocusId) {
      const target = document.getElementById(prevFocusId);
      if (target) {
        if (prevFocusValue !== null && options.liveUpdate && target.value !== prevFocusValue) {
          target.value = prevFocusValue;
        }
        try { target.focus({ preventScroll: true }); } catch { target.focus(); }
        if (prevSelectionStart !== null && typeof target.setSelectionRange === "function") {
          try { target.setSelectionRange(prevSelectionStart, prevSelectionEnd ?? prevSelectionStart); } catch {}
        }
      }
    }
  }

  const backdrop = document.getElementById("modal-backdrop");
  if (modalSheetEl && backdrop && !isSameModal) {
    attachSheetSwipeDismiss(backdrop, modalSheetEl);
  }
  backdrop.onclick = (e) => {
    if (e.target === backdrop && state.activeModal !== "guidelines") closeModal();
  };
  const closeBtn = document.getElementById("btn-close-modal");
  if (closeBtn) closeBtn.onclick = closeModal;

  // Bind modal-specific handlers
  if (state.activeModal === "studio") {
    const signBtn = document.getElementById("modal-google-signin");
    if (signBtn) signBtn.onclick = () => { closeModal(); openSignInModal("studio"); };

    const resendVerifyBtn = document.getElementById("btn-studio-resend-verify");
    if (resendVerifyBtn) {
      resendVerifyBtn.onclick = async () => {
        resendVerifyBtn.disabled = true;
        try {
          await cloud.resendVerificationEmail();
          showNotice("Verification link sent! Check your inbox.");
        } catch (err) {
          showNotice(formatFriendlyAuthError(err) || "Unable to send verification email right now.");
        } finally {
          resendVerifyBtn.disabled = false;
        }
      };
    }

    const linkGoogleBtn = document.getElementById("btn-studio-link-google");
    if (linkGoogleBtn) {
      linkGoogleBtn.onclick = async () => {
        if (state.studioLinkBusy) return;
        state.studioLinkBusy = true;
        state.studioLinkError = "";
        state.studioLinkSuccess = "";
        renderModal();
        try {
          const res = await cloud.linkGoogleAccount();
          if (res?.redirected) return;
          state.user = cloud.auth?.currentUser || state.user;
          state.studioLinkSuccess = "Google connected! Both sign-in methods now open this profile.";
        } catch (err) {
          const msg = formatFriendlyAuthError(err);
          if (msg) state.studioLinkError = msg;
        } finally {
          state.studioLinkBusy = false;
          renderModal();
        }
      };
    }

    const toggleLinkPwBtn = document.getElementById("btn-studio-toggle-link-pw");
    if (toggleLinkPwBtn) {
      toggleLinkPwBtn.onclick = () => {
        state.studioLinkPwOpen = !state.studioLinkPwOpen;
        state.studioLinkError = "";
        state.studioLinkSuccess = "";
        renderModal();
      };
    }

    const linkPwForm = document.getElementById("studio-link-pw-form");
    if (linkPwForm) {
      linkPwForm.onsubmit = async (e) => {
        e.preventDefault();
        if (state.studioLinkBusy) return;
        const emailVal = (document.getElementById("studio-link-email")?.value || state.user?.email || "").trim();
        const pwVal = document.getElementById("studio-link-pw")?.value || "";
        const pwConfirmVal = document.getElementById("studio-link-pw-confirm")?.value || "";
        if (pwVal.length < 6) {
          state.studioLinkError = "Please choose a password with at least 6 characters.";
          renderModal();
          return;
        }
        if (pwVal !== pwConfirmVal) {
          state.studioLinkError = "Passwords don't match yet — please double-check both fields.";
          renderModal();
          return;
        }
        state.studioLinkBusy = true;
        state.studioLinkError = "";
        state.studioLinkSuccess = "";
        renderModal();
        try {
          await cloud.linkEmailPasswordAccount(emailVal, pwVal);
          state.user = cloud.auth?.currentUser || state.user;
          state.studioLinkPwOpen = false;
          state.studioLinkSuccess = "PubWall password added! You can now sign in with Google or email & password.";
        } catch (err) {
          state.studioLinkError = formatFriendlyAuthError(err) || "Unable to add password right now.";
        } finally {
          state.studioLinkBusy = false;
          renderModal();
        }
      };
    }

    document.getElementById("btn-save-handle").onclick = () => {
      const rawVal = document.getElementById("artist-handle-input").value.trim();
      if (!rawVal) return;
      const val = sanitizeCustomArtistName(rawVal, state.user ? "Wall Artist" : "Local Artist");
      if (state.user && state.cloudProfile) {
        cloud.syncPreferences(state.user.uid, { artistName: val }).then(() => {
          showNotice(`Artist signature saved as "${val}".`);
        }).catch((e) => showNotice(e?.message || "Failed to update signature."));
      } else {
        localStore.profile.artistName = val;
        localStore.strokes = localStore.strokes.map((s) => ({ ...s, authorName: val }));
        saveLocalStore(localStore);
        showNotice(`Artist signature saved as "${val}".`);
      }
      renderModal();
    };

    // Bind Performance & Data toggle switches
    const slowToggle = document.getElementById("toggle-slow-mode");
    if (slowToggle) {
      slowToggle.onchange = (e) => {
        const enableSlow = Boolean(e.target.checked);
        const cur = perfSettings();
        applyPerformanceSettings(
          enableSlow
            ? { ...cur, liveWallStream: false, liveAdmiresStream: false, animationsEnabled: false, richSurfaceGrain: false, frostedOverlays: false }
            : { ...cur, liveWallStream: true, liveAdmiresStream: true, animationsEnabled: true, richSurfaceGrain: true, frostedOverlays: true }
        );
      };
    }
    const wallToggle = document.getElementById("toggle-live-wall");
    if (wallToggle) {
      wallToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), liveWallStream: Boolean(e.target.checked) });
    }
    const admiresToggle = document.getElementById("toggle-live-admires");
    if (admiresToggle) {
      admiresToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), liveAdmiresStream: Boolean(e.target.checked) });
    }
    const animToggle = document.getElementById("toggle-animations");
    if (animToggle) {
      animToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), animationsEnabled: Boolean(e.target.checked) });
    }
    const nibsToggle = document.getElementById("toggle-floating-nibs");
    if (nibsToggle) {
      nibsToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), floatingNibsEnabled: Boolean(e.target.checked) });
    }
    const grainToggle = document.getElementById("toggle-rich-grain");
    if (grainToggle) {
      grainToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), richSurfaceGrain: Boolean(e.target.checked) });
    }
    const frostedToggle = document.getElementById("toggle-frosted-overlays");
    if (frostedToggle) {
      frostedToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), frostedOverlays: Boolean(e.target.checked) });
    }
    const frontierToggle = document.getElementById("toggle-frontier-spawn");
    if (frontierToggle) {
      frontierToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), frontierSpawnEveryVisit: Boolean(e.target.checked) });
    }
    const soundToggle = document.getElementById("toggle-studio-sound");
    if (soundToggle) {
      soundToggle.onchange = (e) => applyPerformanceSettings({ ...perfSettings(), studioSoundEnabled: Boolean(e.target.checked) });
    }
    const soundVolSlider = document.getElementById("slider-studio-sound-vol");
    const soundVolLabel = document.getElementById("label-studio-sound-vol");
    if (soundVolSlider) {
      soundVolSlider.oninput = (e) => {
        const v = Math.max(0.1, Math.min(1, Number(e.target.value) || 0.65));
        localStore.perfSettings.studioSoundVolume = v;
        studioAudio.setVolume(v);
        if (soundVolLabel) soundVolLabel.textContent = `${Math.round(v * 100)}%`;
      };
      soundVolSlider.onchange = (e) => {
        const v = Math.max(0.1, Math.min(1, Number(e.target.value) || 0.65));
        localStore.perfSettings.studioSoundVolume = v;
        saveLocalStore(localStore);
        studioAudio.setVolume(v);
        studioAudio.playStudioTick();
      };
    }

    modalRoot.querySelectorAll("[data-studio-tool]").forEach((card) => {
      const activate = () => {
        const tool = toolById(card.dataset.studioTool);
        if (isToolUnlocked(tool, profile.totalStrokes, profile.activeDays)) {
          selectTool(tool);
          closeModal();
        }
      };
      card.onclick = activate;
      card.onkeydown = (e) => {
        if (e.key === "Enter" || e.key === " ") {
          e.preventDefault();
          activate();
        }
      };
    });

    const archiveBtn = document.getElementById("btn-open-archive");
    if (archiveBtn) archiveBtn.onclick = () => openModal("archive");

    const safetyBtn = document.getElementById("btn-open-safety");
    if (safetyBtn) safetyBtn.onclick = () => openModal("safety");

    const signOutBtn = document.getElementById("btn-sign-out");
    if (signOutBtn) signOutBtn.onclick = async () => {
      closeModal();
      setCloudSessionHint(false);
      clearRestoringSession();
      await cloud.signOut();
      resetSignedOutUserState();
      showNotice("Signed out. Live public wall remains viewable read-only.");
    };

    const clearBtn = document.getElementById("btn-clear-local");
    if (clearBtn) clearBtn.onclick = () => openModal("clear");

    const delBtn = document.getElementById("btn-delete-account");
    if (delBtn) delBtn.onclick = () => openModal("delete");

    const openShortcutsBtn = document.getElementById("btn-open-shortcuts");
    if (openShortcutsBtn) openShortcutsBtn.onclick = () => openModal("shortcuts");

    const copySupportBtn = document.getElementById("btn-copy-support-info");
    if (copySupportBtn) copySupportBtn.onclick = copyWebSupportInfo;
  } else if (state.activeModal === "atlas") {
    document.getElementById("atlas-origin").onclick = () => {
      closeModal();
      glideCameraTo(0, 0, 1);
    };
    document.getElementById("atlas-center").onclick = () => { closeModal(); centerOnArtwork(); };
    document.getElementById("atlas-random").onclick = () => { closeModal(); jumpToRandomArtwork(); };
    const toggleWarpComposer = () => {
      state.showAtlasWarp = !state.showAtlasWarp;
      state.atlasWarpError = "";
      if (state.showAtlasWarp && !state.atlasWarpX && !state.atlasWarpY) {
        state.atlasWarpX = String(Math.round(state.camera.centerX));
        state.atlasWarpY = String(Math.round(state.camera.centerY));
      }
      renderModal();
      if (state.showAtlasWarp) {
        requestAnimationFrame(() => {
          const xInp = document.getElementById("atlas-warp-x");
          if (xInp) {
            xInp.focus();
            xInp.select();
          }
        });
      }
    };
    const warpToggleBtn = document.getElementById("atlas-warp-toggle");
    if (warpToggleBtn) warpToggleBtn.onclick = toggleWarpComposer;
    const coordsToggleBtn = document.getElementById("atlas-coords-toggle");
    if (coordsToggleBtn) coordsToggleBtn.onclick = toggleWarpComposer;

    const warpForm = document.getElementById("atlas-warp-form");
    const warpXInput = document.getElementById("atlas-warp-x");
    const warpYInput = document.getElementById("atlas-warp-y");
    const warpFeedback = document.getElementById("atlas-warp-feedback");
    const clearWarpError = () => {
      if (!state.atlasWarpError) return;
      state.atlasWarpError = "";
      if (warpXInput) warpXInput.setAttribute("aria-invalid", "false");
      if (warpYInput) warpYInput.setAttribute("aria-invalid", "false");
      if (warpFeedback) {
        warpFeedback.classList.remove("is-error");
        warpFeedback.setAttribute("role", "status");
        warpFeedback.textContent = "Enter coordinates, or paste \u201cX, Y\u201d or a spot link.";
      }
    };
    const applyPastedPair = (pastedText) => {
      const pair = parseWarpInputPair(pastedText);
      if (!pair) return false;
      state.atlasWarpX = String(pair.x);
      state.atlasWarpY = String(pair.y);
      if (warpXInput) warpXInput.value = state.atlasWarpX;
      if (warpYInput) warpYInput.value = state.atlasWarpY;
      clearWarpError();
      return true;
    };
    if (warpXInput) {
      warpXInput.addEventListener("input", () => {
        state.atlasWarpX = warpXInput.value;
        clearWarpError();
      });
      warpXInput.addEventListener("paste", (ev) => {
        const pasted = ev.clipboardData?.getData("text") || "";
        if (applyPastedPair(pasted)) {
          ev.preventDefault();
        }
      });
      warpXInput.addEventListener("blur", () => {
        setTimeout(() => flushDeferredModalRefresh(), 0);
      });
    }
    if (warpYInput) {
      warpYInput.addEventListener("input", () => {
        state.atlasWarpY = warpYInput.value;
        clearWarpError();
      });
      warpYInput.addEventListener("paste", (ev) => {
        const pasted = ev.clipboardData?.getData("text") || "";
        if (applyPastedPair(pasted)) {
          ev.preventDefault();
        }
      });
      warpYInput.addEventListener("blur", () => {
        setTimeout(() => flushDeferredModalRefresh(), 0);
      });
    }
    if (warpForm) {
      warpForm.onsubmit = (ev) => {
        ev.preventDefault();
        let rawX = warpXInput ? warpXInput.value : state.atlasWarpX;
        let rawY = warpYInput ? warpYInput.value : state.atlasWarpY;

        if (!String(rawY).trim() && String(rawX).trim()) {
          const pair = parseWarpInputPair(rawX);
          if (pair) {
            rawX = String(pair.x);
            rawY = String(pair.y);
            state.atlasWarpX = rawX;
            state.atlasWarpY = rawY;
            if (warpXInput) warpXInput.value = rawX;
            if (warpYInput) warpYInput.value = rawY;
          }
        } else if (!String(rawX).trim() && String(rawY).trim()) {
          const pair = parseWarpInputPair(rawY);
          if (pair) {
            rawX = String(pair.x);
            rawY = String(pair.y);
            state.atlasWarpX = rawX;
            state.atlasWarpY = rawY;
            if (warpXInput) warpXInput.value = rawX;
            if (warpYInput) warpYInput.value = rawY;
          }
        }

        const parsedX = parseWarpCoordinateValue(rawX);
        const parsedY = parseWarpCoordinateValue(rawY);
        if (!parsedX || !parsedY) {
          state.atlasWarpError = "Enter valid numeric X and Y coordinates.";
          if (warpXInput) warpXInput.setAttribute("aria-invalid", parsedX ? "false" : "true");
          if (warpYInput) warpYInput.setAttribute("aria-invalid", parsedY ? "false" : "true");
          if (warpFeedback) {
            warpFeedback.classList.add("is-error");
            warpFeedback.setAttribute("role", "alert");
            warpFeedback.textContent = state.atlasWarpError;
          }
          const focusTarget = !parsedX ? warpXInput : warpYInput;
          if (focusTarget) {
            focusTarget.focus();
            focusTarget.select();
          }
          return;
        }

        const targetZoom = state.camera.zoom < 0.75 ? 1 : state.camera.zoom;
        state.atlasWarpX = String(parsedX.value);
        state.atlasWarpY = String(parsedY.value);
        state.showAtlasWarp = false;
        state.atlasWarpError = "";
        closeModal();
        glideCameraTo(parsedX.value, parsedY.value, targetZoom);
        showNotice(
          parsedX.wasClamped || parsedY.wasClamped
            ? `Warped to X ${parsedX.value}, Y ${parsedY.value} (clamped to wall bounds).`
            : `Warped to X ${parsedX.value}, Y ${parsedY.value}.`
        );
      };
    }
    const returnLastBtn = document.getElementById("atlas-return-last-mark");
    if (returnLastBtn) {
      returnLastBtn.onclick = () => {
        const latest = activeRecentMarks()[0];
        if (!latest) return;
        closeModal();
        glideCameraTo(latest.x, latest.y, latest.zoom || 1);
        showNotice("Returned to your last sketch spot.");
      };
    }
    const tabMarks = document.getElementById("atlas-tab-marks");
    if (tabMarks) tabMarks.onclick = () => { state.atlasTab = "marks"; renderModal(); };
    const tabCorners = document.getElementById("atlas-tab-corners");
    if (tabCorners) tabCorners.onclick = () => { state.atlasTab = "corners"; renderModal(); };
    const tabSectors = document.getElementById("atlas-tab-sectors");
    if (tabSectors) tabSectors.onclick = () => { state.atlasTab = "sectors"; renderModal(); };
    const shareSpotBtn = document.getElementById("atlas-share-spot");
    if (shareSpotBtn) shareSpotBtn.onclick = () => { closeModal(); copySpotLink(); };
    const postcardBtn = document.getElementById("atlas-postcard");
    if (postcardBtn) postcardBtn.onclick = () => { closeModal(); openPostcardStudio(); };
    const archiveBtn = document.getElementById("atlas-archive");
    if (archiveBtn) archiveBtn.onclick = () => openModal("archive");

    const pinToggleBtn = document.getElementById("atlas-pin-toggle");
    if (pinToggleBtn) {
      pinToggleBtn.onclick = () => {
        state.showPinComposer = !state.showPinComposer;
        if (state.showPinComposer) state.atlasTab = "corners";
        renderModal();
      };
    }
    const savePinBtn = document.getElementById("btn-save-pin");
    if (savePinBtn) {
      savePinBtn.onclick = () => {
        const inp = document.getElementById("pin-label-input");
        pinCurrentCorner(inp ? inp.value : "");
      };
    }
    const marksById = new Map(activeRecentMarks().map((m) => [m.id, m]));
    const cornersById = new Map(activeBookmarks().map((c) => [c.id, c]));
    const atlasPlacesListEl = document.getElementById("atlas-places-list");

    const activateJumpMark = (markId) => {
      const mark = marksById.get(markId);
      if (!mark) return;
      closeModal();
      glideCameraTo(mark.x, mark.y, mark.zoom || 1);
      showNotice(`Returned to Sector (${sectorCoord(mark.x)}, ${sectorCoord(mark.y)})`);
    };

    const activateJumpCorner = (el) => {
      const card = el.closest(".corner-card");
      if (card && card.classList.contains("editing")) return;
      const corner = cornersById.get(el.dataset.jumpCorner);
      if (!corner) return;
      closeModal();
      glideCameraTo(corner.x, corner.y, corner.zoom || 1);
      showNotice(`Jumped to "${corner.label}"`);
    };

    const activateJumpSector = (sectorPair) => {
      if (!sectorPair) return;
      const [cx, cy] = sectorPair.split(",").map(Number);
      if (!Number.isFinite(cx) || !Number.isFinite(cy)) return;
      closeModal();
      glideCameraTo((cx + 0.5) * WALL_SECTOR_SIZE, (cy + 0.5) * WALL_SECTOR_SIZE, 0.85);
    };

    const startCornerRename = (btn) => {
      const cornerId = btn.dataset.editCorner;
      const card = btn.closest(".corner-card");
      if (!card) return;
      const viewDiv = card.querySelector(".corner-label-view");
      const editDiv = card.querySelector(".corner-label-edit");
      const input = card.querySelector(".corner-edit-input");
      const editBtn = card.querySelector("[data-edit-corner]");
      const deleteBtn = card.querySelector("[data-delete-corner]");
      const titleEl = viewDiv ? viewDiv.querySelector(".medium-name") : null;
      const corner = cornersById.get(cornerId);
      const initialLabel = corner?.label || titleEl?.textContent || "";

      card.classList.add("editing");
      if (viewDiv) viewDiv.classList.add("hidden");
      if (editDiv) editDiv.classList.remove("hidden");
      if (editBtn) editBtn.classList.add("hidden");
      if (!input) return;

      input.value = initialLabel;
      input.focus();
      input.select();

      let settled = false;
      const finishUiInPlace = (displayLabel) => {
        card.classList.remove("editing");
        if (titleEl) titleEl.textContent = displayLabel;
        input.value = displayLabel;
        if (editBtn) {
          editBtn.classList.remove("hidden");
          editBtn.setAttribute("aria-label", `Rename pinned spot ${displayLabel}`);
        }
        if (deleteBtn) {
          deleteBtn.setAttribute("aria-label", `Remove corner ${displayLabel}`);
        }
        if (viewDiv) viewDiv.classList.remove("hidden");
        if (editDiv) editDiv.classList.add("hidden");
        lastRenderedModalHtml = "";
      };

      const cancelEdit = () => {
        if (settled || !card.classList.contains("editing")) return;
        settled = true;
        const fallbackLabel = cornersById.get(cornerId)?.label || initialLabel || "Pinned Spot";
        finishUiInPlace(fallbackLabel);
        flushDeferredModalRefresh();
      };

      const commitEdit = () => {
        if (settled || !card.classList.contains("editing")) return;
        settled = true;
        const cleanVal = String(input.value || "").trim().replace(/\s+/g, " ").slice(0, 32);
        const currentCorner = cornersById.get(cornerId);
        const originalClean = String(currentCorner?.label || initialLabel || "").trim().replace(/\s+/g, " ").slice(0, 32);
        if (!cleanVal || cleanVal === originalClean) {
          finishUiInPlace(currentCorner?.label || initialLabel || "Pinned Spot");
          flushDeferredModalRefresh();
          return;
        }
        if (currentCorner) currentCorner.label = cleanVal;
        finishUiInPlace(cleanVal);
        renameCornerById(cornerId, cleanVal).finally(() => {
          flushDeferredModalRefresh();
        });
      };

      input.onkeydown = (ev) => {
        ev.stopPropagation();
        if (ev.key === "Enter") {
          ev.preventDefault();
          commitEdit();
        } else if (ev.key === "Escape") {
          ev.preventDefault();
          cancelEdit();
        }
      };
      input.onblur = () => {
        commitEdit();
      };
    };

    // Single delegated listeners on the Atlas places container (zero per-row listeners)
    if (atlasPlacesListEl) {
      const stopDelegatedControlPropagation = (ev) => {
        if (ev.target && ev.target.closest(".corner-edit-input, [data-edit-corner], [data-delete-corner]")) {
          ev.stopPropagation();
        }
      };
      atlasPlacesListEl.addEventListener("pointerdown", stopDelegatedControlPropagation, { passive: true });
      atlasPlacesListEl.addEventListener("mousedown", stopDelegatedControlPropagation, { passive: true });
      atlasPlacesListEl.addEventListener("touchstart", stopDelegatedControlPropagation, { passive: true });

      atlasPlacesListEl.onclick = (e) => {
        const target = e.target;
        if (!target || typeof target.closest !== "function") return;
        if (target.closest(".corner-edit-input")) {
          e.stopPropagation();
          return;
        }
        const pinMarkBtn = target.closest("[data-pin-mark]");
        if (pinMarkBtn) {
          e.stopPropagation();
          const mark = marksById.get(pinMarkBtn.dataset.pinMark);
          if (!mark) return;
          const label = `Sketch (${sectorCoord(mark.x)}, ${sectorCoord(mark.y)})`;
          state.atlasTab = "corners";
          pinSpotAt(label, mark.x, mark.y, mark.zoom || 1);
          return;
        }
        const editCornerBtn = target.closest("[data-edit-corner]");
        if (editCornerBtn) {
          e.stopPropagation();
          startCornerRename(editCornerBtn);
          return;
        }
        const deleteCornerBtn = target.closest("[data-delete-corner]");
        if (deleteCornerBtn) {
          e.stopPropagation();
          deleteCornerById(deleteCornerBtn.dataset.deleteCorner);
          return;
        }
        const jumpMarkEl = target.closest("[data-jump-mark]");
        if (jumpMarkEl) {
          activateJumpMark(jumpMarkEl.dataset.jumpMark);
          return;
        }
        const jumpCornerEl = target.closest("[data-jump-corner]");
        if (jumpCornerEl) {
          activateJumpCorner(jumpCornerEl);
          return;
        }
        const jumpSectorEl = target.closest("[data-jump-sector]");
        if (jumpSectorEl) {
          activateJumpSector(jumpSectorEl.dataset.jumpSector);
        }
      };

      atlasPlacesListEl.onkeydown = (e) => {
        const target = e.target;
        if (!target || typeof target.closest !== "function") return;
        if (target.closest(".corner-edit-input")) return;

        const jumpSectorEl = target.closest("[data-jump-sector]");
        if (jumpSectorEl) {
          if (e.key === "Enter" || e.key === " ") {
            e.preventDefault();
            activateJumpSector(jumpSectorEl.dataset.jumpSector);
            return;
          }
          if (atlasVirtualController) {
            const curIdx = Number(jumpSectorEl.dataset.sectorIndex ?? -1);
            if (curIdx >= 0) {
              if (e.key === "ArrowDown") {
                e.preventDefault();
                atlasVirtualController.focusSectorIndex(curIdx + 1);
              } else if (e.key === "ArrowUp") {
                e.preventDefault();
                atlasVirtualController.focusSectorIndex(curIdx - 1);
              } else if (e.key === "PageDown") {
                e.preventDefault();
                atlasVirtualController.focusSectorIndex(curIdx + 10);
              } else if (e.key === "PageUp") {
                e.preventDefault();
                atlasVirtualController.focusSectorIndex(curIdx - 10);
              } else if (e.key === "Home") {
                e.preventDefault();
                atlasVirtualController.focusSectorIndex(0);
              } else if (e.key === "End") {
                e.preventDefault();
                atlasVirtualController.focusSectorIndex(atlasVirtualController.total - 1);
              }
            }
          }
          return;
        }

        if (e.key !== "Enter" && e.key !== " ") return;
        const jumpMarkEl = target.closest("[data-jump-mark]");
        if (jumpMarkEl) {
          e.preventDefault();
          activateJumpMark(jumpMarkEl.dataset.jumpMark);
          return;
        }
        const jumpCornerEl = target.closest("[data-jump-corner]");
        if (jumpCornerEl) {
          e.preventDefault();
          activateJumpCorner(jumpCornerEl);
        }
      };
    }

    const virtualSectorsEl = document.getElementById("atlas-virtual-sectors");
    if (virtualSectorsEl && modalScrollEl) {
      const sectorAgg = getAtlasSectorAggregates();
      mountAtlasVirtualSectors(
        modalScrollEl,
        virtualSectorsEl,
        sectorAgg.sectors,
        virtualSectorsEl.dataset.currentChunk || ""
      );
    }
  } else if (state.activeModal === "shortcuts") {
    const closeBottom = document.getElementById("btn-close-modal-bottom");
    if (closeBottom) closeBottom.onclick = closeModal;
  } else if (state.activeModal === "archive") {
    const expBtn = document.getElementById("btn-export-4k");
    if (expBtn) expBtn.onclick = exportCurrentWall4K;
    const refBtn = document.getElementById("btn-refresh-archive");
    if (refBtn) refBtn.onclick = fetchWallArchive;
    const closeBottom = document.getElementById("btn-close-modal-bottom");
    if (closeBottom) closeBottom.onclick = closeModal;

    const snapshots = state.archiveManifest?.snapshots || [];
    const frameCount = snapshots.length;
    if (frameCount > 1) {
      // Preload each unique thumbnail once when not in data-saver / slow-connection mode
      if (perfSettings().richSurfaceGrain && perfSettings().liveWallStream) {
        if (!window._pubwallPreloadedThumbs) window._pubwallPreloadedThumbs = new Set();
        const seen = window._pubwallPreloadedThumbs;
        for (const snap of snapshots) {
          const thumbSrc = `./${snap.thumbPath}`;
          if (seen.has(thumbSrc) || seen.size >= 64) continue;
          seen.add(thumbSrc);
          const pre = new Image();
          pre.src = thumbSrc;
        }
      }
      const playBtn = document.getElementById("timelapse-play");
      const scrubber = document.getElementById("timelapse-scrubber");
      const speedBtn = document.getElementById("timelapse-speed");
      if (playBtn) {
        playBtn.onclick = () => {
          if (!state.timelapsePlaying && state.timelapseIndex >= frameCount - 1) {
            state.timelapseIndex = 0;
          }
          state.timelapsePlaying = !state.timelapsePlaying;
          updateTimelapseStageDom();
          if (state.timelapsePlaying) startTimelapseInterval(frameCount);
          else stopTimelapse();
        };
      }
      if (scrubber) {
        scrubber.oninput = (e) => {
          stopTimelapse();
          state.timelapseIndex = Number(e.target.value) || 0;
          updateTimelapseStageDom();
        };
      }
      if (speedBtn) {
        speedBtn.onclick = () => {
          state.timelapseSpeedStep = (state.timelapseSpeedStep + 1) % 3;
          updateTimelapseStageDom();
          if (state.timelapsePlaying) startTimelapseInterval(frameCount);
        };
      }
    }
  } else if (state.activeModal === "safety") {
    const artists = computeOtherArtists();
    const byId = new Map(artists.map((a) => [a.userId, a]));
    modalRoot.querySelectorAll("[data-thumb-uid]").forEach((thumb) => {
      const entry = byId.get(thumb.dataset.thumbUid);
      if (entry) {
        drawArtistThumbnail(thumb, entry.previewStrokes);
        thumb.onclick = () => locateArtist(entry);
      }
    });
    modalRoot.querySelectorAll("[data-locate-uid]").forEach((btn) => {
      btn.onclick = () => {
        const entry = byId.get(btn.dataset.locateUid);
        if (entry) locateArtist(entry);
      };
    });
    modalRoot.querySelectorAll("[data-report-uid]").forEach((btn) => {
      btn.onclick = () => {
        state.reportTarget = byId.get(btn.dataset.reportUid) || null;
        if (state.reportTarget) openModal("report");
      };
    });
    modalRoot.querySelectorAll("[data-block-uid]").forEach((btn) => {
      btn.onclick = () => {
        state.blockTarget = { userId: btn.dataset.blockUid, authorName: btn.dataset.blockName };
        openModal("block");
      };
    });
    modalRoot.querySelectorAll("[data-unblock-uid]").forEach((btn) => {
      btn.onclick = () => unblockArtist(btn.dataset.unblockUid);
    });
  } else if (state.activeModal === "admin" && canModerate()) {
    modalRoot.querySelectorAll("[data-admin-tab]").forEach((btn) => {
      btn.onclick = () => {
        state.adminTab = btn.dataset.adminTab;
        if (state.adminTab === "staff" && isAdminUser()) refreshArtistAlertStatus();
        renderModal({ resetScroll: true });
      };
    });
    const searchInput = document.getElementById("admin-artist-search");
    if (searchInput) {
      searchInput.oninput = (e) => {
        state.adminSearch = e.target.value;
        renderModal();
      };
    }
    const reportsById = new Map((state.adminReports || []).map((r) => [r.id, r]));
    modalRoot.querySelectorAll("[data-admin-jump-report]").forEach((btn) => {
      btn.onclick = () => {
        const rep = reportsById.get(btn.dataset.adminJumpReport);
        if (!rep) return;
        closeModal();
        const match = state.mergedCloudStrokes.find((s) => s.id === rep.strokeId);
        if (match) {
          const cx = (match.minX + match.maxX) * 0.5;
          const cy = (match.minY + match.maxY) * 0.5;
          state.mode = "pan";
          state.inspectedIsSelf = Boolean(state.user && match.userId === state.user.uid);
          state.inspectedStroke = match;
          state.inspectedToolName = toolById(match.toolId).displayName;
          state.inspectedArtist = {
            userId: match.userId,
            authorName: sanitizeCustomArtistName(match.authorName, "Wall Artist"),
            latestStrokeId: match.id,
            latestChunkId: match.chunkId,
            strokeCount: state.mergedCloudStrokes.filter((s) => s.userId === match.userId).length,
            isInCurrentSector: true,
            previewStrokes: [],
            focusCenterX: cx,
            focusCenterY: cy
          };
          glideCameraTo(cx, cy, 1.3);
        } else {
          const sec = parseSector(rep.chunkId);
          if (sec) glideCameraTo((sec[0] + 0.5) * WALL_SECTOR_SIZE, (sec[1] + 0.5) * WALL_SECTOR_SIZE, 0.85);
        }
      };
    });
    modalRoot.querySelectorAll("[data-admin-delete-resolve]").forEach((btn) => {
      btn.onclick = () => {
        const rep = reportsById.get(btn.dataset.adminDeleteResolve);
        if (rep) handleModResolveReport(rep, true);
      };
    });
    modalRoot.querySelectorAll("[data-admin-dismiss-report]").forEach((btn) => {
      btn.onclick = () => {
        const rep = reportsById.get(btn.dataset.adminDismissReport);
        if (rep) handleModResolveReport(rep, false);
      };
    });
    modalRoot.querySelectorAll("[data-admin-quota-uid]").forEach((btn) => {
      btn.onclick = () => handleAdminAdjustQuota(btn.dataset.adminQuotaUid, Number(btn.dataset.adminQuotaVal), btn.dataset.adminQuotaName);
    });
    modalRoot.querySelectorAll("[data-admin-refill-uid]").forEach((btn) => {
      btn.onclick = () => handleAdminRefillHour(btn.dataset.adminRefillUid, btn.dataset.adminRefillName);
    });
    modalRoot.querySelectorAll("[data-admin-locate-uid]").forEach((btn) => {
      btn.onclick = () => {
        const uid = btn.dataset.adminLocateUid;
        const list = state.mergedCloudStrokes.filter((s) => s.userId === uid);
        const latest = list[list.length - 1];
        if (!latest) return;
        closeModal();
        const cx = (latest.minX + latest.maxX) * 0.5;
        const cy = (latest.minY + latest.maxY) * 0.5;
        state.mode = "pan";
        state.inspectedIsSelf = Boolean(state.user && uid === state.user.uid);
        state.inspectedStroke = latest;
        state.inspectedToolName = toolById(latest.toolId).displayName;
        state.inspectedArtist = {
          userId: uid,
          authorName: sanitizeCustomArtistName(latest.authorName, "Wall Artist"),
          latestStrokeId: latest.id,
          latestChunkId: latest.chunkId,
          strokeCount: list.length,
          isInCurrentSector: true,
          previewStrokes: [],
          focusCenterX: cx,
          focusCenterY: cy
        };
        glideCameraTo(cx, cy, 1.25);
      };
    });
    modalRoot.querySelectorAll("[data-admin-purge-uid]").forEach((btn) => {
      btn.onclick = () => {
        state.modPurgeArtistTarget = { userId: btn.dataset.adminPurgeUid, artistName: btn.dataset.adminPurgeName };
        openModal("mod_purge_artist");
      };
    });
    modalRoot.querySelectorAll("[data-admin-role-uid]").forEach((btn) => {
      btn.onclick = () => handleAdminSetStaffRole(btn.dataset.adminRoleUid, btn.dataset.adminRoleName, btn.dataset.adminRoleVal);
    });
    modalRoot.querySelectorAll("[data-admin-lease-uid]").forEach((btn) => {
      btn.onclick = () => handleAdminUpdateLeaseSlots(btn.dataset.adminLeaseUid, Number(btn.dataset.adminLeaseVal), btn.dataset.adminLeaseName);
    });
    const studiosById = new Map((state.adminAllStudios || []).map((st) => [st.id, st]));
    modalRoot.querySelectorAll("[data-admin-studio-status]").forEach((btn) => {
      btn.onclick = () => {
        const st = studiosById.get(btn.dataset.adminStudioStatus);
        if (st) handleAdminSetStudioLeaseStatus(st, btn.dataset.adminStudioNext);
      };
    });
    const refreshAlertBtn = document.getElementById("btn-refresh-alert-status");
    if (refreshAlertBtn) refreshAlertBtn.onclick = refreshArtistAlertStatus;
  } else if (state.activeModal === "mod_delete_stroke" && state.modDeleteStrokeTarget) {
    document.getElementById("btn-confirm-mod-delete-stroke").onclick = async () => {
      const target = state.modDeleteStrokeTarget;
      state.modDeleteStrokeTarget = null;
      closeModal();
      await handleModDeleteStroke(target.id, target.authorName);
    };
  } else if (state.activeModal === "delete_selected_area" && state.deleteAreaTarget) {
    document.getElementById("btn-confirm-delete-area").onclick = async () => {
      const target = state.deleteAreaTarget;
      state.deleteAreaTarget = null;
      closeModal();
      await handleDeleteSelectedStrokes(target.strokes);
    };
  } else if (state.activeModal === "mod_purge_artist" && state.modPurgeArtistTarget) {
    document.getElementById("btn-confirm-mod-purge").onclick = async () => {
      const target = state.modPurgeArtistTarget;
      state.modPurgeArtistTarget = null;
      closeModal();
      await handleModPurgeArtistStrokes(target.userId, target.artistName);
    };
  } else if (state.activeModal === "guidelines") {
    document.getElementById("btn-guidelines-accept").onclick = async () => {
      if (state.user) {
        await cloud.updateSafety(state.user.uid, { guidelinesAccepted: true });
      }
      closeModal();
      syncUnpublishedLocalStrokes();
      if (state.pendingStudioInviteCode) {
        autoJoinPendingStudioInvite();
      }
    };
    document.getElementById("btn-guidelines-signout").onclick = async () => {
      closeModal();
      setCloudSessionHint(false);
      clearRestoringSession();
      await cloud.signOut();
      resetSignedOutUserState();
    };
  } else if (state.activeModal === "report" && state.reportTarget) {
    document.getElementById("btn-submit-report").onclick = async () => {
      const reason = document.getElementById("report-reason-select").value;
      const details = document.getElementById("report-details-input").value;
      const alsoBlock = document.getElementById("report-also-block").checked;
      const target = state.reportTarget;
      closeModal();
      try {
        await cloud.submitReport(state.user.uid, target, reason, details);
        if (alsoBlock) {
          await blockArtist(target.userId, target.authorName);
        } else {
          showNotice("Report submitted for moderation review. Thank you.");
        }
      } catch (err) {
        showNotice(err?.message || "Unable to submit report.");
      }
    };
  } else if (state.activeModal === "block" && state.blockTarget) {
    document.getElementById("btn-confirm-block").onclick = async () => {
      const target = state.blockTarget;
      state.blockTarget = null;
      closeModal();
      await blockArtist(target.userId, target.authorName);
    };
  } else if (state.activeModal === "clear") {
    document.getElementById("btn-confirm-clear").onclick = () => {
      localStore.deviceId = generateDeviceId();
      localStore.strokes = [];
      localStore.publishedIds = [];
      localStore.bookmarks = [];
      localStore.profile = {
        ...localStore.profile,
        userId: localStore.deviceId,
        artistName: "Local Artist",
        totalStrokes: 0,
        activeDays: 0,
        currentStreak: 0,
        longestStreak: 0,
        lastActiveDay: "",
        hourBucket: 0,
        strokesThisHour: 0,
        selectedTool: "graphite_pencil",
        selectedColor: ATELIER_PIGMENTS[0].argb,
        lastViewportX: 0,
        lastViewportY: 0,
        lastViewportZoom: 1
      };
      saveLocalStore(localStore);
      clearAllMediumSettings();
      state.redoStack = [];
      state.selectedTool = toolById("graphite_pencil");
      state.selectedColor = ATELIER_PIGMENTS[0].argb;
      state.strokeWidth = state.selectedTool.defaultWidth;
      state.strokeOpacity = state.selectedTool.defaultOpacity;
      state.selectedBlendMode = "normal";
      state.camera = { centerX: 0, centerY: 0, zoom: 1 };
      state.inspectedArtist = null;
      state.inspectedStroke = null;
      state.newlyUnlockedTool = null;
      state.newlyUnlockedMasterPigments = false;
      state.sessionLocalStrokes = 0;
      state.signInNudgeDismissedAtMs = 0;
      try {
        localStorage.removeItem(SIGNIN_NUDGE_DISMISSED_KEY);
        localStorage.removeItem(SIGNIN_NUDGE_DISMISSED_AT_KEY);
      } catch { /* ignore */ }
      closeModal();
      renderCanvas();
      renderHUD();
      showNotice("Cleared local browser cookie & saved strokes.");
    };
  } else if (state.activeModal === "delete") {
    const pwInput = document.getElementById("delete-reauth-password");
    if (pwInput) {
      pwInput.oninput = (e) => {
        state.deleteReauthPassword = e.target.value;
        if (state.deleteError) state.deleteError = "";
      };
    }
    document.getElementById("btn-confirm-delete").onclick = async () => {
      if (state.deleteBusy || !state.user) return;
      const needsPassword = cloud.isEmailPasswordUser(state.user);
      const pw = state.deleteReauthPassword || "";
      if (needsPassword && !pw) {
        state.deleteError = "Please enter your password to confirm account deletion.";
        renderModal();
        return;
      }
      state.deleteBusy = true;
      state.deleteError = "";
      renderModal();
      try {
        await cloud.deleteAccountAndData(state.user.uid, pw);
        closeModal();
        resetSignedOutUserState();
        showNotice("Account and cloud artwork permanently deleted.");
      } catch (err) {
        state.deleteBusy = false;
        state.deleteError = formatFriendlyAuthError(err) || "Please sign in again before deleting your account.";
        renderModal();
      }
    };
  } else if (state.activeModal === "local_signin_nudge") {
    const signInNowBtn = document.getElementById("btn-local-nudge-signin");
    if (signInNowBtn) {
      signInNowBtn.onclick = () => {
        dismissLocalSignInNudge();
        closeModal();
        openSignInModal("publish");
      };
    }
    const laterBtn = document.getElementById("btn-local-nudge-later");
    if (laterBtn) {
      laterBtn.onclick = () => {
        dismissLocalSignInNudge();
        closeModal();
      };
    }
  } else if (state.activeModal === "auth") {
    const googleBtn = document.getElementById("btn-auth-google");
    if (googleBtn) {
      googleBtn.onclick = () => triggerGoogleSignIn();
    }
    const copyUrlBtn = document.getElementById("btn-auth-copy-url");
    if (copyUrlBtn) {
      copyUrlBtn.onclick = async () => {
        const url = window.location.href;
        try {
          if (navigator.clipboard && navigator.clipboard.writeText) {
            await navigator.clipboard.writeText(url);
          } else {
            const ta = document.createElement("textarea");
            ta.value = url;
            ta.style.position = "fixed";
            ta.style.opacity = "0";
            document.body.appendChild(ta);
            ta.select();
            document.execCommand("copy");
            ta.remove();
          }
          state.authInfo = "Link copied! Paste it into Safari or Chrome to sign in with Google.";
          renderModal();
        } catch {
          state.authInfo = `Open ${url} in Safari or Chrome.`;
          renderModal();
        }
      };
    }
    modalRoot.querySelectorAll("[data-auth-tab]").forEach((btn) => {
      btn.onclick = () => {
        state.authTab = btn.dataset.authTab;
        state.authError = "";
        state.authInfo = "";
        renderModal();
      };
    });
    const forgotBtn = document.getElementById("btn-auth-forgot");
    if (forgotBtn) {
      forgotBtn.onclick = () => {
        state.authTab = "reset";
        state.authError = "";
        state.authInfo = "";
        renderModal();
      };
    }
    const backBtn = document.getElementById("btn-auth-back-signin");
    if (backBtn) {
      backBtn.onclick = () => {
        state.authTab = "signin";
        state.authError = "";
        state.authInfo = "";
        renderModal();
      };
    }
    const togglePwBtn = document.getElementById("btn-auth-toggle-pw");
    if (togglePwBtn) {
      togglePwBtn.onclick = () => {
        state.authShowPassword = !state.authShowPassword;
        renderModal();
      };
    }
    const nameInput = document.getElementById("auth-artist-name");
    if (nameInput) {
      nameInput.oninput = (e) => { state.authArtistName = e.target.value; };
    }
    const emailInput = document.getElementById("auth-email-input");
    if (emailInput) {
      emailInput.oninput = (e) => { state.authEmail = e.target.value; };
    }
    const passwordInput = document.getElementById("auth-password-input");
    if (passwordInput) {
      passwordInput.oninput = (e) => { state.authPassword = e.target.value; };
    }
    const emailForm = document.getElementById("auth-email-form");
    if (emailForm) {
      emailForm.onsubmit = async (e) => {
        e.preventDefault();
        if (state.authBusy) return;
        if (!cloud.configured) {
          state.authError = "Cloud sync is not configured in this preview build.";
          renderModal();
          return;
        }
        state.authBusy = true;
        state.authError = "";
        state.authInfo = "";
        renderModal();
        try {
          if (state.authTab === "reset") {
            await cloud.sendPasswordReset(state.authEmail);
            state.authBusy = false;
            state.authInfo = "Password reset email sent! Check your inbox and spam folder.";
            renderModal();
          } else if (state.authTab === "signup") {
            await cloud.signUpWithEmail(state.authEmail, state.authPassword, state.authArtistName);
            state.authBusy = false;
            state.authPassword = "";
            showNotice("Welcome to PubWall! Check your inbox to verify your email.");
          } else {
            await cloud.signInWithEmail(state.authEmail, state.authPassword);
            state.authBusy = false;
            state.authPassword = "";
          }
        } catch (err) {
          state.authBusy = false;
          state.authError = formatFriendlyAuthError(err) || "Sign-in failed. Please try again.";
          renderModal();
        }
      };
    }
  } else if (state.activeModal === "private_studios") {
    const managedStudio = state.managingStudioId
      ? state.myStudios.find((s) => s.id === state.managingStudioId) || null
      : null;

    if (managedStudio && isStudioOwner(managedStudio)) {
      const backBtn = document.getElementById("btn-ps-back");
      if (backBtn) {
        backBtn.onclick = () => {
          state.managingStudioId = null;
          state.confirmDeleteStudioId = null;
          renderModal({ resetScroll: true });
        };
      }

      const saveMetaBtn = document.getElementById("btn-ps-save-meta");
      if (saveMetaBtn) {
        saveMetaBtn.onclick = async () => {
          const nameInput = document.getElementById("ps-edit-name");
          const nextName = nameInput ? nameInput.value.trim() : managedStudio.name;
          if (!nextName) return;
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.updateStudioSettings(managedStudio, {
              name: nextName,
              surfaceTone: managedStudio.surfaceTone,
              inviteEnabled: managedStudio.inviteEnabled,
              inviteDefaultRole: managedStudio.inviteDefaultRole
            });
            showNotice(`Studio renamed to "${nextName}".`);
          } catch (err) {
            showNotice(err?.message || "Unable to rename studio.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      }

      modalRoot.querySelectorAll("[data-ps-edit-tone]").forEach((btn) => {
        btn.onclick = async () => {
          const nextTone = btn.dataset.psEditTone;
          if (!nextTone || nextTone === managedStudio.surfaceTone) return;
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.updateStudioSettings(managedStudio, {
              name: managedStudio.name,
              surfaceTone: nextTone,
              inviteEnabled: managedStudio.inviteEnabled,
              inviteDefaultRole: managedStudio.inviteDefaultRole
            });
            showNotice(`Surface switched to ${studioSurfaceToneById(nextTone).displayName}.`);
            renderCanvas();
            renderHUD();
          } catch (err) {
            showNotice(err?.message || "Unable to update surface tone.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      });

      const invToggle = document.getElementById("toggle-ps-invite-enabled");
      if (invToggle) {
        invToggle.onchange = async (e) => {
          const enabled = Boolean(e.target.checked);
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.updateStudioSettings(managedStudio, {
              name: managedStudio.name,
              surfaceTone: managedStudio.surfaceTone,
              inviteEnabled: enabled,
              inviteDefaultRole: managedStudio.inviteDefaultRole
            });
            showNotice(enabled ? "Invite code enabled." : "Invite code paused.");
          } catch (err) {
            showNotice(err?.message || "Unable to update invite status.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      }

      const copyCodeBtn = document.getElementById("btn-ps-copy-code");
      if (copyCodeBtn) {
        copyCodeBtn.onclick = async () => {
          try {
            await navigator.clipboard.writeText(managedStudio.inviteCode);
            showNotice(`Copied invite code ${managedStudio.inviteCode}`);
          } catch {
            showNotice(`Invite code: ${managedStudio.inviteCode}`);
          }
        };
      }

      const copyLinkBtn = document.getElementById("btn-ps-copy-link");
      if (copyLinkBtn) {
        copyLinkBtn.onclick = async () => {
          const link = buildStudioInviteLink(managedStudio.inviteCode);
          try {
            await navigator.clipboard.writeText(link);
            showNotice("Copied Private Studio invite link!");
          } catch {
            showNotice(link);
          }
        };
      }

      const regenBtn = document.getElementById("btn-ps-regen-code");
      if (regenBtn) {
        regenBtn.onclick = async () => {
          state.studioBusy = true;
          renderModal();
          try {
            const updated = await cloud.updateStudioSettings(managedStudio, {
              name: managedStudio.name,
              surfaceTone: managedStudio.surfaceTone,
              inviteEnabled: managedStudio.inviteEnabled,
              inviteDefaultRole: managedStudio.inviteDefaultRole,
              regenerateCode: true
            });
            showNotice(`Generated fresh invite code: ${updated.inviteCode}`);
          } catch (err) {
            showNotice(err?.message || "Unable to regenerate invite code.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      }

      modalRoot.querySelectorAll("[data-ps-default-role]").forEach((btn) => {
        btn.onclick = async () => {
          const nextRole = btn.dataset.psDefaultRole === "visitor" ? "visitor" : "collaborator";
          if (nextRole === managedStudio.inviteDefaultRole) return;
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.updateStudioSettings(managedStudio, {
              name: managedStudio.name,
              surfaceTone: managedStudio.surfaceTone,
              inviteEnabled: managedStudio.inviteEnabled,
              inviteDefaultRole: nextRole
            });
            showNotice(`New invitees will join as ${nextRole === "visitor" ? "Visitors" : "Collaborators"}.`);
          } catch (err) {
            showNotice(err?.message || "Unable to update default invite role.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      });

      modalRoot.querySelectorAll("[data-ps-toggle-role]").forEach((btn) => {
        btn.onclick = async () => {
          const targetUid = btn.dataset.psToggleRole;
          const nextRole = btn.dataset.psNextRole;
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.updateStudioMemberRole(managedStudio, targetUid, nextRole);
            showNotice(`Updated member role to ${nextRole}.`);
          } catch (err) {
            showNotice(err?.message || "Unable to update member role.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      });

      modalRoot.querySelectorAll("[data-ps-remove-member]").forEach((btn) => {
        btn.onclick = async () => {
          const targetUid = btn.dataset.psRemoveMember;
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.removeStudioMember(managedStudio, targetUid);
            showNotice("Removed member from studio.");
          } catch (err) {
            showNotice(err?.message || "Unable to remove member.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      });

      const exportBtn = document.getElementById("btn-ps-export-png");
      if (exportBtn) {
        exportBtn.onclick = () => {
          if (state.activeSpace !== managedStudio.id) {
            enterPrivateStudio(managedStudio.id, true);
            closeModal();
            showNotice(`Switched to "${managedStudio.name}" — open Atlas → Viewport Postcard or Studio Settings once loaded to export PNG.`, 4500);
            return;
          }
          closeModal();
          openPostcardStudio();
        };
      }

      const delInitBtn = document.getElementById("btn-ps-delete-init");
      if (delInitBtn) {
        delInitBtn.onclick = () => {
          state.confirmDeleteStudioId = managedStudio.id;
          renderModal();
        };
      }

      const delConfirmBtn = document.getElementById("btn-ps-confirm-delete");
      if (delConfirmBtn) {
        delConfirmBtn.onclick = async () => {
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.deleteStudio(managedStudio);
            if (state.activeSpace === managedStudio.id) {
              enterPublicWall(false);
            }
            state.managingStudioId = null;
            state.confirmDeleteStudioId = null;
            showNotice(`Deleted "${managedStudio.name}".`);
          } catch (err) {
            showNotice(err?.message || "Unable to delete studio.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      }
    } else {
      const publicBtn = document.getElementById("btn-enter-public-wall");
      if (publicBtn) {
        publicBtn.onclick = () => {
          enterPublicWall(true);
          closeModal();
        };
      }

      const tvPaintersBtn = document.getElementById("btn-enter-tv-painters");
      if (tvPaintersBtn) {
        tvPaintersBtn.onclick = () => {
          closeModal();
          tvPainters.open({ startView: "gallery" });
          renderHUD();
        };
      }

      modalRoot.querySelectorAll("[data-ps-enter]").forEach((btn) => {
        btn.onclick = () => {
          enterPrivateStudio(btn.dataset.psEnter, true);
          closeModal();
        };
      });

      modalRoot.querySelectorAll("[data-ps-manage]").forEach((btn) => {
        btn.onclick = (e) => {
          e.stopPropagation();
          state.managingStudioId = btn.dataset.psManage;
          state.confirmDeleteStudioId = null;
          renderModal({ resetScroll: true });
        };
      });

      modalRoot.querySelectorAll("[data-ps-leave]").forEach((btn) => {
        btn.onclick = async (e) => {
          e.stopPropagation();
          const st = state.myStudios.find((s) => s.id === btn.dataset.psLeave);
          if (!st || !state.user) return;
          state.studioBusy = true;
          renderModal();
          try {
            await cloud.leaveStudio(st, state.user.uid);
            if (state.activeSpace === st.id) enterPublicWall(false);
            showNotice(`Left "${st.name}".`);
          } catch (err) {
            showNotice(err?.message || "Unable to leave studio.");
          } finally {
            state.studioBusy = false;
            renderModal();
          }
        };
      });

      const psSignInBtn = document.getElementById("btn-ps-signin");
      if (psSignInBtn) {
        psSignInBtn.onclick = () => {
          closeModal();
          openSignInModal("private_studios");
        };
      }

      const createNameInput = document.getElementById("ps-create-name");
      if (createNameInput) {
        createNameInput.oninput = (e) => { state.studioCreateName = e.target.value; };
      }

      modalRoot.querySelectorAll("[data-ps-create-tone]").forEach((btn) => {
        btn.onclick = () => {
          state.studioCreateTone = btn.dataset.psCreateTone;
          renderModal();
        };
      });

      const createBtn = document.getElementById("btn-ps-create");
      if (createBtn) {
        createBtn.onclick = async () => {
          if (!state.user) return;
          const name = (state.studioCreateName || "").trim() || "My Private Studio";
          state.studioBusy = true;
          renderModal();
          try {
            const ownerName = sanitizeCustomArtistName(activeProfile().artistName, "Wall Artist");
            const created = await cloud.createPrivateStudio(state.user.uid, ownerName, name, state.studioCreateTone);
            if (!state.myStudios.some((s) => s.id === created.id)) {
              state.myStudios = [created, ...state.myStudios];
            }
            state.studioCreateName = "";
            closeModal();
            enterPrivateStudio(created.id, true);
          } catch (err) {
            showNotice(err?.message || "Unable to create private studio.");
          } finally {
            state.studioBusy = false;
            if (state.activeModal === "private_studios") renderModal();
          }
        };
      }

      const joinInput = document.getElementById("ps-join-code");
      if (joinInput) {
        joinInput.oninput = (e) => { state.studioJoinCode = e.target.value.toUpperCase(); };
      }

      const joinBtn = document.getElementById("btn-ps-join");
      if (joinBtn) {
        joinBtn.onclick = async () => {
          if (!state.user) return;
          const code = (state.studioJoinCode || "").trim();
          if (!code) {
            showNotice("Enter an 8-character invite code.");
            return;
          }
          state.studioBusy = true;
          renderModal();
          try {
            const artistName = sanitizeCustomArtistName(activeProfile().artistName, "Wall Artist");
            const joined = await cloud.joinStudioByInviteCode(state.user.uid, artistName, code);
            if (!state.myStudios.some((s) => s.id === joined.id)) {
              state.myStudios = [...state.myStudios, joined];
            }
            state.studioJoinCode = "";
            state.pendingStudioInviteCode = "";
            closeModal();
            enterPrivateStudio(joined.id, true);
          } catch (err) {
            showNotice(err?.message || "Unable to join studio with that code.");
          } finally {
            state.studioBusy = false;
            if (state.activeModal === "private_studios") renderModal();
          }
        };
      }
    }
  } else if (state.activeModal === "postcard") {
    const previewCanvas = document.getElementById("postcard-preview-canvas");
    const refreshPreview = () => {
      if (previewCanvas) renderPostcardToCanvas(previewCanvas, getPostcardOptions());
    };
    refreshPreview();

    modalRoot.querySelectorAll("[data-postcard-frame]").forEach((btn) => {
      btn.onclick = () => {
        state.postcardFrame = btn.dataset.postcardFrame || "archival";
        savePostcardPreferences();
        renderModal();
      };
    });

    modalRoot.querySelectorAll("[data-postcard-preset]").forEach((btn) => {
      btn.onclick = () => {
        const preset = btn.dataset.postcardPreset;
        if (preset === "full") {
          state.postcardShowBrand = true;
          state.postcardShowCoords = true;
          state.postcardShowDate = true;
          state.postcardShowArtists = true;
        } else if (preset === "minimal") {
          state.postcardShowBrand = true;
          state.postcardShowCoords = true;
          state.postcardShowDate = false;
          state.postcardShowArtists = false;
        } else {
          state.postcardShowBrand = false;
          state.postcardShowCoords = false;
          state.postcardShowDate = false;
          state.postcardShowArtists = false;
        }
        savePostcardPreferences();
        renderModal();
      };
    });

    const bindPcToggle = (id, key) => {
      const el = document.getElementById(id);
      if (el) {
        el.onchange = (e) => {
          state[key] = Boolean(e.target.checked);
          savePostcardPreferences();
          renderModal();
        };
      }
    };
    bindPcToggle("pc-toggle-brand", "postcardShowBrand");
    bindPcToggle("pc-toggle-coords", "postcardShowCoords");
    bindPcToggle("pc-toggle-date", "postcardShowDate");
    bindPcToggle("pc-toggle-artists", "postcardShowArtists");

    const exportNowBtn = document.getElementById("btn-postcard-export");
    if (exportNowBtn) {
      exportNowBtn.onclick = () => {
        const opts = getPostcardOptions();
        closeModal();
        exportViewportPostcard(opts, { preferShare: false });
      };
    }
    const shareNowBtn = document.getElementById("btn-postcard-share");
    if (shareNowBtn) {
      shareNowBtn.onclick = () => {
        const opts = getPostcardOptions();
        closeModal();
        exportViewportPostcard(opts, { preferShare: true });
      };
    }
  } else if (state.activeModal === "svg_export" && state.svgExportData) {
    const data = state.svgExportData;
    const dlLink = document.getElementById("btn-svg-download-link");
    if (dlLink) {
      dlLink.onclick = () => {
        showNotice(`Downloading ${data.filename}…`);
      };
    }
    const saveAsBtn = document.getElementById("btn-svg-save-as");
    if (saveAsBtn && typeof window.showSaveFilePicker === "function") {
      saveAsBtn.onclick = async () => {
        try {
          const handle = await window.showSaveFilePicker({
            suggestedName: data.filename,
            types: [{ description: "Scalable Vector Graphics (.svg)", accept: { "image/svg+xml": [".svg"] } }]
          });
          const writable = await handle.createWritable();
          await writable.write(data.blob);
          await writable.close();
          showNotice(`Saved ${handle.name || data.filename}!`);
        } catch (err) {
          if (err?.name !== "AbortError") {
            showNotice("Save canceled — you can also click Download .SVG or Copy SVG.");
          }
        }
      };
    }
    const copyBtn = document.getElementById("btn-svg-copy");
    if (copyBtn) {
      copyBtn.onclick = async () => {
        try {
          await navigator.clipboard.writeText(data.svg);
          showNotice("Copied raw SVG vector code to clipboard!");
        } catch {
          showNotice("Unable to access clipboard — use Download .SVG instead.");
        }
      };
    }
  }
}

function locateArtist(entry) {
  closeModal();
  state.mode = state.wallGazer ? "pan" : "select";
  state.inspectedIsSelf = false;
  const anchorStroke = entry.previewStrokes.length ? entry.previewStrokes[entry.previewStrokes.length - 1] : null;
  state.inspectedStroke = anchorStroke;
  state.inspectedToolName = anchorStroke ? toolById(anchorStroke.toolId).displayName : "";
  state.inspectedArtist = entry;
  glideCameraTo(entry.focusCenterX, entry.focusCenterY, 1.25);
}

// --- Optional Cloud Sign-In & Sync ---
async function autoJoinPendingStudioInvite() {
  const code = String(state.pendingStudioInviteCode || "").trim().toUpperCase();
  if (!code || !state.user || state.studioBusy) return;
  state.pendingStudioInviteCode = "";
  state.studioBusy = true;
  try {
    const cleanUrl = new URL(window.location.href);
    cleanUrl.searchParams.delete("studioInvite");
    cleanUrl.searchParams.delete("invite");
    history.replaceState(null, "", cleanUrl.toString());
  } catch { /* ignore */ }
  try {
    const artistName = sanitizeCustomArtistName(activeProfile().artistName, "Wall Artist");
    const joined = await cloud.joinStudioByInviteCode(state.user.uid, artistName, code);
    if (!state.myStudios.some((s) => s.id === joined.id)) {
      state.myStudios = [...state.myStudios, joined];
    }
    state.studioJoinCode = "";
    if (state.activeModal === "private_studios") closeModal();
    enterPrivateStudio(joined.id, true);
    showNotice(`Stepped into Private Studio "${joined.name}"!`);
  } catch (err) {
    state.studioJoinCode = code;
    openModal("private_studios");
    showNotice(err?.message || "Unable to join studio with that invite code.");
  } finally {
    state.studioBusy = false;
  }
}

function openSignInModal(reason = "default") {
  if (state.user) return;
  state.authModalReason = reason;
  state.authTab = "signin";
  state.authPassword = "";
  state.authShowPassword = false;
  state.authBusy = false;
  state.authError = "";
  state.authInfo = "";
  if (!state.authArtistName) {
    const localName = sanitizeCustomArtistName(localStore.profile?.artistName, "");
    if (localName && localName !== "Local Artist" && localName !== "Wall Artist") {
      state.authArtistName = localName;
    }
  }
  openModal("auth");
}

async function triggerGoogleSignIn() {
  if (!cloud.configured) {
    const msg = "Local cookie mode active. Add your Firebase Web config in docs/firebase-web-config.js to enable live sync.";
    if (state.activeModal === "auth") {
      state.authError = msg;
      renderModal();
    } else {
      showNotice(msg);
    }
    return;
  }
  if (state.authBusy) return;
  state.authBusy = true;
  state.authError = "";
  state.authInfo = "";
  if (state.activeModal === "auth") renderModal();
  try {
    const res = await cloud.signInWithGoogle({ allowRedirectFallback: true });
    if (res?.redirected) {
      state.authInfo = "Redirecting to Google Sign-In…";
      if (state.activeModal === "auth") renderModal();
      return;
    }
    state.authBusy = false;
  } catch (err) {
    state.authBusy = false;
    const msg = formatFriendlyAuthError(err);
    if (msg) {
      if (state.activeModal === "auth") {
        state.authError = msg;
        renderModal();
      } else {
        showNotice(msg);
      }
    } else if (state.activeModal === "auth") {
      renderModal();
    }
  }
}

async function syncUnpublishedLocalStrokes() {
  if (!state.user || !state.cloudProfile || !state.cloudProfile.guidelinesAccepted) return;
  const pending = localStore.strokes.filter((s) => !localStore.publishedIds.includes(s.id));
  if (!pending.length) return;

  let synced = 0;
  let runningProfile = { ...state.cloudProfile };
  for (const s of pending) {
    const bucket = currentHourBucket();
    const used = runningProfile.hourBucket === bucket ? Number(runningProfile.strokesThisHour || 0) : 0;
    if (used >= maxStrokesPerHour(runningProfile)) break;
    try {
      await cloud.commitStroke(state.user.uid, runningProfile, s, bucket, utcDateString(), yesterdayUtcDateString());
      localStore.publishedIds.push(s.id);
      synced += 1;
      runningProfile.hourBucket = bucket;
      runningProfile.strokesThisHour = used + 1;
      runningProfile.totalStrokes = Number(runningProfile.totalStrokes || 0) + 1;
    } catch {
      break;
    }
  }
  if (synced > 0) {
    saveLocalStore(localStore);
    showNotice(`Synced ${synced} local stroke${synced === 1 ? "" : "s"} to the live wall!`);
  }
}

const SERVER_QUOTA_BANNER_MESSAGE =
  "Today's server usage has reached its limit. Wait until midnight Pacific time or contact me to discuss expanding server capacity.";

function isServerQuotaError(err) {
  const code = String(err?.code || "").toLowerCase();
  const msg = String(err?.message || "");
  if (code.includes("resource-exhausted")) return true;
  // Distinguish Firestore daily server quota from our own hourly drawing stroke limit
  return /quota\s+exceeded|resource[_ -]?exhausted|daily\s+limit/i.test(msg);
}

function handlePotentialServerQuotaError(err) {
  if (isServerQuotaError(err)) {
    state.serverQuotaExceeded = true;
    state.serverQuotaDismissed = false;
    renderHUD();
    return true;
  }
  return false;
}

function formatCloudError(err, fallback) {
  if (handlePotentialServerQuotaError(err)) {
    return SERVER_QUOTA_BANNER_MESSAGE;
  }
  return err?.message || fallback;
}

if (elDismissServerQuotaBtn) {
  elDismissServerQuotaBtn.onclick = () => {
    state.serverQuotaDismissed = true;
    renderHUD();
  };
}

function ensureStrokeAdmireLoaded(stroke, force = false) {
  if (!cloud.configured || !cloud.initialized || !stroke || !stroke.id) return;
  if (isInPrivateStudio()) return;
  const strokeId = String(stroke.id);
  if (!strokeId || strokeId.startsWith("loc_")) return;
  if (!perfSettings().liveAdmiresStream) {
    clearAdmireCachesAndState();
    return;
  }
  const uid = state.user ? state.user.uid : null;
  const strokeAuthorId = stroke.userId || null;
  const needsMineCheck = Boolean(uid && strokeAuthorId !== uid);
  const now = Date.now();
  const cached = state.strokeAdmireCache.get(strokeId);
  if (
    !force &&
    cached &&
    (now - cached.fetchedAtMs) < ADMIRES_REFRESH_MS &&
    (!needsMineCheck || cached.uid === uid)
  ) {
    state.admireCountByStroke.set(strokeId, cached.count);
    if (uid && cached.admiredByMe) {
      state.admiredStrokeIds.add(strokeId);
    } else {
      state.admiredStrokeIds.delete(strokeId);
    }
    return;
  }
  if (state.strokeAdmireInFlight.has(strokeId)) return;
  state.strokeAdmireInFlight.add(strokeId);
  cloud.fetchStrokeAdmireSummary(strokeId, uid, strokeAuthorId)
    .then((summary) => {
      // Guard against toggling liveAdmiresStream off or signing out mid-flight
      if (!perfSettings().liveAdmiresStream) return;
      const currentUid = state.user ? state.user.uid : null;
      const admiredByCurrentUser = Boolean(currentUid && currentUid === uid && summary.admiredByMe);
      state.strokeAdmireCache.set(strokeId, {
        count: summary.count,
        admiredByMe: admiredByCurrentUser,
        uid: currentUid === uid ? uid : null,
        fetchedAtMs: Date.now()
      });
      state.admireCountByStroke.set(strokeId, summary.count);
      if (admiredByCurrentUser) {
        state.admiredStrokeIds.add(strokeId);
      } else {
        state.admiredStrokeIds.delete(strokeId);
      }
      if (state.inspectedStroke && state.inspectedStroke.id === strokeId) {
        renderHUD();
      }
    })
    .catch((err) => {
      handlePotentialServerQuotaError(err);
    })
    .finally(() => {
      state.strokeAdmireInFlight.delete(strokeId);
    });
}

function ensureArtistAdmiresLoaded(artistUid, force = false) {
  if (!cloud.configured || !cloud.initialized || !artistUid) return;
  const cleanUid = String(artistUid);
  if (!perfSettings().liveAdmiresStream) {
    clearAdmireCachesAndState();
    return;
  }
  const now = Date.now();
  const cached = state.artistAdmireCache.get(cleanUid);
  if (!force && cached && (now - cached.fetchedAtMs) < ADMIRES_REFRESH_MS) {
    if (state.user && state.user.uid === cleanUid) {
      state.totalAdmiresReceived = cached.count;
    }
    return;
  }
  if (state.artistAdmireInFlight.has(cleanUid)) return;
  state.artistAdmireInFlight.add(cleanUid);
  cloud.fetchArtistReceivedAdmireCount(cleanUid)
    .then((count) => {
      if (!perfSettings().liveAdmiresStream) return;
      state.artistAdmireCache.set(cleanUid, { count, fetchedAtMs: Date.now() });
      if (state.user && state.user.uid === cleanUid) {
        state.totalAdmiresReceived = count;
        if (state.activeModal === "studio") renderModal({ liveUpdate: true });
      }
    })
    .catch((err) => {
      handlePotentialServerQuotaError(err);
    })
    .finally(() => {
      state.artistAdmireInFlight.delete(cleanUid);
    });
}

function syncWallSubscription() {
  if (!cloud.configured || !cloud.initialized) return;
  const uid = state.user ? state.user.uid : null;
  if (perfSettings().liveWallStream) {
    cloud.subscribeWallDelta(
      state.wallWatermarkMs,
      uid,
      (delta) => {
        ingestCloudStrokeDelta(delta);
        renderCanvas();
        renderHUD();
      },
      (err) => {
        if (!handlePotentialServerQuotaError(err) && state.user) {
          showNotice(err?.message || "Unable to sync live wall.");
        }
      }
    );
  } else {
    cloud.detachWallListener();
    state.activeSectorStrokes = [];
    rebuildMergedCloudStrokes();
    if (state.cloudStrokes.length === 0) {
      cloud.fetchPublicWallDeltaOnce(state.wallWatermarkMs, uid)
        .then(({ strokes, removedIds = [], isBootstrap }) => {
          ingestCloudStrokeDelta({ addedOrModified: strokes, removedIds, isBootstrap });
          renderCanvas();
          renderHUD();
        })
        .catch((err) => {
          handlePotentialServerQuotaError(err);
        });
    }
  }
  if (state.wallIsCapped) {
    scheduleViewportSectorLoad();
  }
}

function syncAdmiresSubscription() {
  // Never keep an eager startup Firestore listener or global 250-doc fetch on wall_admires.
  // Admires are fetched strictly scoped to the inspected stroke or open Artist Studio profile.
  if (!cloud.configured || !cloud.initialized) return;
  cloud.detachAdmiresListener();
  if (!perfSettings().liveAdmiresStream) {
    clearAdmireCachesAndState();
    return;
  }
  if (state.activeModal === "studio" && state.user) {
    ensureArtistAdmiresLoaded(state.user.uid);
  }
  if (state.inspectedStroke && !isInPrivateStudio() && !state.inspectedIsSelf) {
    ensureStrokeAdmireLoaded(state.inspectedStroke);
  }
}

function resetSignedOutUserState() {
  const wasPrivateStudio = isInPrivateStudio();
  if (state.cloudPrefSyncTimer) {
    clearTimeout(state.cloudPrefSyncTimer);
    state.cloudPrefSyncTimer = null;
  }
  state.pendingCloudPrefs = null;
  state.lastSyncedCloudViewport = null;
  cloud.detachUserListeners();
  cloud.detachStudioListeners();
  state.user = null;
  state.cloudProfile = null;
  state.cloudBookmarks = [];
  state.staffRole = "none";
  state.adminReports = [];
  state.adminArtists = [];
  state.staffMembers = [];
  state.adminAllStudios = [];
  state.artistAlertStatus = null;
  state.myStudios = [];
  state.activeSpace = "public";
  state.studioStrokes = [];
  state.studioBookmarks = [];
  state.studioWatermarkMs = 0;
  optimisticPublicStrokes = [];
  optimisticStudioStrokes = [];
  activeStrokesCache = { key: "", list: [] };
  hasMyStrokeCache = { ref: null, len: -1, lastId: "", myId: "", value: false };
  state.redoStack = [];
  state.managingStudioId = null;
  state.confirmDeleteStudioId = null;
  state.inspectedArtist = null;
  state.inspectedStroke = null;
  state.newlyUnlockedTool = null;
  state.newlyUnlockedMasterPigments = false;
  if (wasPrivateStudio) {
    wallTileCache.clear();
    clearPresenceOverlay();
    clearCanvasSelection();
  }
  clampPublicSelectionIfNeeded();
  if (state.savedPublicCamera) {
    state.camera = { ...state.savedPublicCamera };
  }
  resetUserAdmireStateOnSignOut();
  syncWallSubscription();
  syncAdmiresSubscription();
  renderCanvas();
  renderHUD();
}

function resumeForegroundResources() {
  if (state.bgSleepTimer) {
    clearTimeout(state.bgSleepTimer);
    state.bgSleepTimer = null;
  }
  if (state.listenersSleeping) {
    state.listenersSleeping = false;
    if (isInPrivateStudio()) {
      attachActiveStudioListeners(state.activeSpace);
    } else {
      syncWallSubscription();
      syncAdmiresSubscription();
    }
  }
  const perf = perfSettings();
  if (perf.animationsEnabled && perf.liveWallStream) {
    if (perf.floatingNibsEnabled !== false && presenceOverlay.hasActiveNibs()) {
      ensurePresenceLoop();
    }
    if (state.freshPulses.length > 0) {
      ensureFreshPulseLoop();
    }
  }
}

document.addEventListener("visibilitychange", () => {
  perfDiagnostics.onVisibilityChange(document.hidden);
  if (document.hidden) {
    adaptiveFidelity.setPhase("hidden");
    if (state.galleryStroll) {
      stopGalleryStroll(false);
    }
    cancelCameraGlide();
    cancelIdleTilePrewarm();
    if (state.presenceRaf != null) {
      cancelAnimationFrame(state.presenceRaf);
      state.presenceRaf = null;
    }
    if (state.freshPulseRaf != null) {
      cancelAnimationFrame(state.freshPulseRaf);
      state.freshPulseRaf = null;
    }
    studioAudio.suspend();
    flushPendingCloudPrefs();
    saveStrokeCacheNow();
    if (!state.bgSleepTimer && cloud.configured && cloud.initialized) {
      state.bgSleepTimer = setTimeout(() => {
        state.bgSleepTimer = null;
        if (!document.hidden) return;
        state.listenersSleeping = true;
        cloud.detachWallListener();
        cloud.detachAdmiresListener();
        cloud.detachStudioStrokesListener();
      }, BG_TAB_LISTENER_SLEEP_MS);
    }
  } else {
    adaptiveFidelity.setPhase(state.wallGazer ? "gazing" : "idle");
    resumeForegroundResources();
  }
});
window.addEventListener("pagehide", () => {
  resetAllCanvasPointers();
  cancelCameraGlide();
  cancelIdleTilePrewarm();
  if (state.presenceRaf != null) {
    cancelAnimationFrame(state.presenceRaf);
    state.presenceRaf = null;
  }
  if (state.freshPulseRaf != null) {
    cancelAnimationFrame(state.freshPulseRaf);
    state.freshPulseRaf = null;
  }
  if (state.bgSleepTimer) {
    clearTimeout(state.bgSleepTimer);
    state.bgSleepTimer = null;
  }
  studioAudio.suspend();
  flushPendingCloudPrefs();
  saveStrokeCacheNow();
  if (cloud.configured && cloud.initialized) {
    state.listenersSleeping = true;
    cloud.detachWallListener();
    cloud.detachAdmiresListener();
    cloud.detachStudioListeners();
  }
});
window.addEventListener("pageshow", (e) => {
  if (e.persisted && !document.hidden) {
    resumeForegroundResources();
  }
});

async function initOptionalFirebase() {
  if (state.restoringSession) {
    startRestoringSessionTimeout();
  }
  // 1. Instant 0-read hydration from browser IndexedDB stroke cache
  if (await loadStrokeCacheFromStorage()) {
    tryApplyPendingFrontierSpawn(state.cloudStrokes);
    renderCanvas();
    renderHUD();
  }
  // 2. Refresh from zero-read CDN archive index / wall-seed.json BEFORE attaching Firestore delta listener
  await fetchCdnWallSeedIfNeeded(false);

  if (!cloud.configured) {
    clearRestoringSession();
    renderHUD();
    return;
  }
  try {
    await cloud.init(async (user) => {
      state.user = user;
      if (!user) {
        setCloudSessionHint(false);
        clearRestoringSession();
        resetSignedOutUserState();
        tvPainters.onAuthChanged();
        if (state.pendingStudioInviteCode && !state.pendingStudioInvitePrompted) {
          state.pendingStudioInvitePrompted = true;
          openSignInModal("studio_invite");
        }
        return;
      }
      setCloudSessionHint(true);
      if (!state.cloudProfile) {
        state.restoringSession = true;
        startRestoringSessionTimeout();
        renderHUD();
      }
      const signedInForTvPainters = state.authModalReason === "tv_painters";
      if (state.activeModal === "local_signin_nudge" || state.activeModal === "auth") {
        closeModal();
      }
      state.authBusy = false;
      state.authPassword = "";
      state.sessionLocalStrokes = 0;
      tvPainters.onAuthChanged();
      if (signedInForTvPainters && tvPainters.isOpen()) {
        state.authModalReason = "default";
        tvPainters.openEaselOrSetup();
      }
      try {
        await cloud.ensureProfile(user);
      } catch (err) {
        if (!handlePotentialServerQuotaError(err)) {
          showNotice(err?.message || "Unable to initialize artist profile.");
        }
      }
      let hydrated = false;
      cloud.subscribeProfile(
        user.uid,
        (profile) => {
          state.cloudProfile = profile;
          if (state.restoringSession) {
            clearRestoringSession();
          }
          if (!hydrated) {
            hydrated = true;
            state.selectedTool = toolById(profile.selectedTool);
            const hydratedColor = Number(profile.selectedColor || ATELIER_PIGMENTS[0].argb);
            state.selectedColor =
              isMasterPigment(hydratedColor) && !isMasterPaletteUnlocked(Number(profile.totalStrokes || 0), Number(profile.activeDays || 0))
                ? ATELIER_PIGMENTS[0].argb
                : hydratedColor;
            applyMediumSettings(state.selectedTool);
            const isFreshProfile =
              Number(profile.totalStrokes || 0) === 0 &&
              Math.abs(Number(profile.lastViewportX || 0)) < 1 &&
              Math.abs(Number(profile.lastViewportY || 0)) < 1 &&
              Math.abs(Number(profile.lastViewportZoom || 1) - 1) < 0.01;
            const wantsFrontier =
              !state.hasUrlSpot &&
              !state.hasUserMovedCamera &&
              !state.hasAppliedFrontierSpawn &&
              (isFreshProfile || perfSettings().frontierSpawnEveryVisit);
            if (wantsFrontier) {
              state.pendingFrontierSpawn = true;
              tryApplyPendingFrontierSpawn(state.cloudStrokes);
            } else if (!state.hasUrlSpot && !state.hasAppliedFrontierSpawn) {
              state.camera = {
                centerX: Number(profile.lastViewportX || 0),
                centerY: Number(profile.lastViewportY || 0),
                zoom: Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Number(profile.lastViewportZoom || 1)))
              };
              state.lastSyncedCloudViewport = {
                x: state.camera.centerX,
                y: state.camera.centerY,
                zoom: state.camera.zoom
              };
              if (state.wallIsCapped) scheduleViewportSectorLoad();
            }
            if (!profile.guidelinesAccepted) {
              openModal("guidelines");
            } else {
              syncUnpublishedLocalStrokes();
              if (state.pendingStudioInviteCode) {
                autoJoinPendingStudioInvite();
              }
            }
          }
          renderCanvas();
          renderHUD();
          if (state.activeModal === "studio" || state.activeModal === "private_studios") {
            renderModal({ liveUpdate: true });
          }
        },
        (err) => {
          if (state.restoringSession) {
            clearRestoringSession();
            renderHUD();
          }
          showNotice(formatCloudError(err, "Unable to sync artist profile."));
        }
      );
      cloud.subscribeBookmarks(
        user.uid,
        (bookmarks) => {
          state.cloudBookmarks = bookmarks;
          if (state.activeModal === "atlas") renderModal({ liveUpdate: true });
        },
        () => {}
      );
      cloud.subscribeMyStudios(
        user.uid,
        (studios) => {
          state.myStudios = studios;
          if (state.activeSpace !== "public" && !studios.some((s) => s.id === state.activeSpace)) {
            enterPublicWall(false);
            showNotice("Returned to the Public Wall — studio is no longer available.");
          } else {
            if (state.activeSpace !== "public" && isCurrentSpaceReadOnly()) {
              if (state.mode === "draw") state.mode = "pan";
              state.draftPoints = [];
              state.activeStencil = null;
              state.activeGuide = null;
              activeGuideSnap = null;
            }
            renderCanvas();
            renderHUD();
          }
          if (state.activeModal === "private_studios") {
            renderModal({ liveUpdate: true });
          }
        },
        () => {}
      );
      cloud.subscribeMyStaffRole(user, (role) => {
        const changed = state.staffRole !== role;
        state.staffRole = role;
        if (role !== "admin" && role !== "moderator") {
          cloud.detachStaffListeners();
          state.adminReports = [];
          state.adminArtists = [];
          state.staffMembers = [];
          state.adminAllStudios = [];
          state.artistAlertStatus = null;
        } else if (state.activeModal === "admin") {
          // Only stream reports/users/staff when the Admin Console modal is open
          syncAdminConsoleListeners(true);
        }
        if (changed) {
          renderHUD();
          if (state.activeModal === "studio" || state.activeModal === "atlas" || state.activeModal === "admin" || state.activeModal === "private_studios") {
            renderModal({ liveUpdate: true });
          }
        }
      });
      syncWallSubscription();
      syncAdmiresSubscription();
    }, (redirectErr) => {
      const msg = formatFriendlyAuthError(redirectErr);
      if (msg) showNotice(msg);
    });
  } catch (err) {
    clearRestoringSession();
    renderHUD();
    console.warn("Firebase Web optional init skipped:", err);
  }
}

// --- Static Control Wiring ---
if (elSpaceSwitcherBtn) {
  elSpaceSwitcherBtn.onclick = () => {
    state.managingStudioId = null;
    state.confirmDeleteStudioId = null;
    openModal("private_studios");
  };
}
if (elReadonlyExportBtn) {
  elReadonlyExportBtn.onclick = openPostcardStudio;
}
elQuotaBtn.onclick = () => openModal("studio");
if (elAdminTopBtn) {
  elAdminTopBtn.onclick = () => {
    if (!canModerate()) return;
    state.adminTab = state.adminReports.length > 0 ? "reports" : "artists";
    if (isAdminUser()) refreshArtistAlertStatus();
    openModal("admin");
  };
}
elAtlasBtn.onclick = () => {
  state.showPinComposer = false;
  state.showAtlasWarp = false;
  state.atlasWarpX = "";
  state.atlasWarpY = "";
  state.atlasWarpError = "";
  openModal("atlas");
};
if (elRefreshWallBtn) elRefreshWallBtn.onclick = manualRefreshWall;
elUndoBtn.onclick = undoLastStroke;
if (elRedoBtn) elRedoBtn.onclick = redoLastStroke;
if (elResetMediumBtn) elResetMediumBtn.onclick = resetCurrentMediumDefaults;
elSignInBtn.onclick = () => openSignInModal(countUnpublishedLocalStrokes() > 0 ? "publish" : "default");
function dismissLocalSignInNudge(nowMs = Date.now()) {
  state.signInNudgeDismissedAtMs = nowMs;
  try {
    localStorage.setItem(SIGNIN_NUDGE_DISMISSED_AT_KEY, String(nowMs));
    localStorage.removeItem(SIGNIN_NUDGE_DISMISSED_KEY);
  } catch { /* ignore */ }
}
function dismissNavTip() {
  state.showNavTip = false;
  try { localStorage.setItem(NAV_TIP_KEY, "1"); } catch { /* ignore */ }
}

document.getElementById("btn-nav-tip-pan").onclick = () => {
  dismissNavTip();
  state.mode = "select";
  showNotice("Select mode — click a drawing or drag a box to select an area.");
  renderCanvas();
  renderHUD();
};
document.getElementById("btn-nav-tip-dismiss").onclick = () => {
  dismissNavTip();
  renderHUD();
};

function showGazerHudHintToast() {
  if (!elGazerHudHint) return;
  if (state.gazerHudHintTimer != null) {
    clearTimeout(state.gazerHudHintTimer);
    state.gazerHudHintTimer = null;
  }
  elGazerHudHint.classList.remove("hidden");
  state.gazerHudHintTimer = setTimeout(() => {
    state.gazerHudHintTimer = null;
    elGazerHudHint.classList.add("hidden");
  }, 2800);
}

function hideGazerHudHintToast() {
  if (state.gazerHudHintTimer != null) {
    clearTimeout(state.gazerHudHintTimer);
    state.gazerHudHintTimer = null;
  }
  if (elGazerHudHint) {
    elGazerHudHint.classList.add("hidden");
  }
}

function setGazerHudHidden(hidden, showHint = true) {
  const nextHidden = Boolean(hidden && state.wallGazer && !state.activeModal);
  const prevHidden = Boolean(state.gazerHudHidden);
  state.gazerHudHidden = nextHidden;
  document.body.classList.toggle("gazer-hud-hidden", nextHidden);
  if (nextHidden && !prevHidden && showHint) {
    showGazerHudHintToast();
  } else if (!nextHidden) {
    hideGazerHudHintToast();
  }
  renderHUD();
}

let lastGazerCanvasTapTs = 0;
let lastGazerCanvasTapPos = null;
function handleGazerHiddenTap(clientX, clientY) {
  const nowTs = performance.now();
  const prev = lastGazerCanvasTapPos;
  if (
    nowTs - lastGazerCanvasTapTs <= 360 &&
    prev &&
    Math.hypot(clientX - prev.x, clientY - prev.y) <= 36
  ) {
    lastGazerCanvasTapTs = 0;
    lastGazerCanvasTapPos = null;
    setGazerHudHidden(false, false);
    return true;
  }
  lastGazerCanvasTapTs = nowTs;
  lastGazerCanvasTapPos = { x: clientX, y: clientY };
  return false;
}

elGazerBtn.onclick = () => {
  state.wallGazer = !state.wallGazer;
  if (state.wallGazer) {
    dismissNavTip();
    state.draftPoints = [];
    state.showPigments = false;
    state.mode = "pan";
    showNotice("Wall Gazer active — roam freely, tap Stroll to drift, or tap any drawing to inspect.");
  } else {
    stopGalleryStroll(false);
    setGazerHudHidden(false, false);
    state.mode = "draw";
    showNotice("Back to Draw mode — sketch on the wall.");
  }
  renderCanvas();
  renderHUD();
};
if (elGazerStrollBtn) {
  elGazerStrollBtn.onclick = () => toggleGalleryStroll();
}
if (elGazerHideHudBtn) {
  elGazerHideHudBtn.onclick = () => {
    if (!state.wallGazer) return;
    setGazerHudHidden(!state.gazerHudHidden, true);
  };
}
if (elGazerHudRestoreBtn) {
  elGazerHudRestoreBtn.onclick = () => {
    setGazerHudHidden(false, false);
  };
}
document.getElementById("btn-exit-gazer").onclick = () => {
  stopGalleryStroll(false);
  state.wallGazer = false;
  setGazerHudHidden(false, false);
  state.mode = "draw";
  showNotice("Back to Draw mode — sketch on the wall.");
  renderHUD();
};
document.getElementById("btn-zoom-in").onclick = () => queueSmoothWheelZoom(1.35, 0, 0);
document.getElementById("btn-zoom-out").onclick = () => queueSmoothWheelZoom(0.74, 0, 0);
elZoomReadout.onclick = () => {
  glideCameraTo(state.camera.centerX, state.camera.centerY, 1);
};
function gridStyleSvg(styleId) {
  if (styleId === "dots") {
    return `<svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><circle cx="5" cy="5" r="1.8"/><circle cx="12" cy="5" r="1.8"/><circle cx="19" cy="5" r="1.8"/><circle cx="5" cy="12" r="1.8"/><circle cx="12" cy="12" r="1.8"/><circle cx="19" cy="12" r="1.8"/><circle cx="5" cy="19" r="1.8"/><circle cx="12" cy="19" r="1.8"/><circle cx="19" cy="19" r="1.8"/></svg>`;
  }
  if (styleId === "triangles") {
    return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="12 3 21.5 19.5 2.5 19.5"/><line x1="7.25" y1="11.25" x2="16.75" y2="11.25"/><line x1="7.25" y1="11.25" x2="12" y2="19.5"/><line x1="16.75" y1="11.25" x2="12" y2="19.5"/></svg>`;
  }
  if (styleId === "none") {
    return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M9 3h11a1 1 0 0 1 1 1v11"/><path d="M15 21H4a1 1 0 0 1-1-1V9"/><line x1="9" y1="3" x2="9" y2="9"/><line x1="15" y1="3" x2="15" y2="15"/><line x1="3" y1="15" x2="15" y2="15"/><line x1="2" y1="2" x2="22" y2="22"/></svg>`;
  }
  return `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="3" width="18" height="18" rx="1"/><line x1="9" y1="3" x2="9" y2="21"/><line x1="15" y1="3" x2="15" y2="21"/><line x1="3" y1="9" x2="21" y2="9"/><line x1="3" y1="15" x2="21" y2="15"/></svg>`;
}

elMinimapToggle.onclick = () => {
  state.showMinimap = !state.showMinimap;
  if (state.showMinimap && !minimapView.initialized) {
    initializeDefaultMinimapView(state.camera.centerX, state.camera.centerY);
  }
  renderCanvas();
  renderHUD();
  if (state.showMinimap) {
    restoreMinimapCardPosition();
    clampActiveMinimapPosition();
  }
};
if (elGridToggle) {
  elGridToggle.onclick = () => {
    const idx = GRID_STYLES.findIndex((g) => g.id === state.gridStyle);
    const next = GRID_STYLES[(idx + 1) % GRID_STYLES.length];
    state.gridStyle = next.id;
    try { localStorage.setItem(GRID_STYLE_KEY, next.id); } catch {}
    renderCanvas();
    showNotice(`Grid: ${next.label}`, 1800);
    renderHUD();
  };
}
if (elSoundToggle) {
  elSoundToggle.onclick = () => {
    const cur = perfSettings();
    const nextOn = !cur.studioSoundEnabled;
    applyPerformanceSettings({ ...cur, studioSoundEnabled: nextOn });
    showNotice(nextOn ? "Studio Sound (Stereo ASMR) on — headphones recommended" : "Studio Sound muted", 2200);
  };
}
document.getElementById("minimap-close").onclick = () => {
  state.showMinimap = false;
  renderHUD();
};
document.getElementById("minimap-origin").onclick = () => {
  initializeDefaultMinimapView(0, 0);
  glideCameraTo(0, 0, 1);
};
document.getElementById("minimap-center").onclick = () => {
  centerOnArtwork();
  initializeDefaultMinimapView(state.camera.centerX, state.camera.centerY);
  renderCanvas();
};
document.getElementById("minimap-random").onclick = () => {
  jumpToRandomArtwork();
  initializeDefaultMinimapView(state.camera.centerX, state.camera.centerY);
  renderCanvas();
};
elPigmentToggle.onclick = () => {
  state.showPigments = !state.showPigments;
  renderHUD();
};
if (elShortcutsKbdBtn) {
  elShortcutsKbdBtn.onclick = () => {
    if (state.activeModal === "shortcuts") {
      closeModal();
    } else if (!state.activeModal) {
      openModal("shortcuts");
    }
  };
}
elTipSlider.oninput = (e) => {
  applyBrushWidth(Number(e.target.value));
};
if (elOpacitySlider && elOpacityLabel) {
  elOpacitySlider.oninput = (e) => {
    applyBrushOpacity(Number(e.target.value));
  };
}
function setInteractionMode(nextMode, announce = true) {
  let resolved = nextMode;
  if (nextMode === "zoom" && state.mode === "zoom") {
    resolved = state.wallGazer ? "pan" : "draw";
  }
  if (state.wallGazer && (resolved === "draw" || resolved === "select")) {
    stopGalleryStroll(false);
    state.wallGazer = false;
    state.gazerHudHidden = false;
    state.strollHudAutoHidden = false;
    clearStrollHudIdleTimer();
    document.body.classList.remove("gazer-hud-hidden");
    hideGazerHudHintToast();
  }
  const changed = state.mode !== resolved;
  state.mode = resolved;
  if (state.mode === "draw") {
    state.inspectedArtist = null;
    state.inspectedStroke = null;
    state.selectedArea = null;
    state.selectionBox = null;
  }
  if (changed && announce) {
    if (resolved === "pan") {
      dismissNavTip();
      showNotice("Pan mode — drag freely to explore without selecting strokes.");
    } else if (resolved === "select") {
      dismissNavTip();
      showNotice("Select mode — click a drawing or drag a box to select an area.");
    } else if (resolved === "zoom") {
      showNotice("Zoom Box — drag a rectangle to zoom right into a spot.");
    } else if (resolved === "draw") {
      showNotice("Draw mode — sketch on the wall (hold Space to pan).");
    }
  }
  renderCanvas();
  renderHUD();
}

document.querySelectorAll("[data-mode]").forEach((btn) => {
  btn.onclick = () => setInteractionMode(btn.dataset.mode, true);
});

let spaceReturnMode = null;

function isTypingTarget(el) {
  if (!el) return false;
  if (el.isContentEditable) return true;
  const tag = el.tagName;
  if (tag === "TEXTAREA" || tag === "SELECT") return true;
  if (tag === "INPUT") {
    const type = (el.type || "text").toLowerCase();
    return type !== "range" && type !== "checkbox" && type !== "radio" && type !== "button" && type !== "submit" && type !== "color";
  }
  return false;
}

function updateSwatchRowFade(rowEl) {
  if (!rowEl) return;
  const maxScroll = Math.max(0, rowEl.scrollWidth - rowEl.clientWidth);
  const canLeft = maxScroll > 2 && rowEl.scrollLeft > 2;
  const canRight = maxScroll > 2 && rowEl.scrollLeft < maxScroll - 2;
  rowEl.classList.toggle("can-scroll-left", canLeft);
  rowEl.classList.toggle("can-scroll-right", canRight);
}

function updatePigmentDrawerScrollFade() {
  if (!elPigmentDrawer || elPigmentDrawer.classList.contains("hidden")) {
    if (elPigmentDrawer) elPigmentDrawer.classList.remove("can-scroll-down");
    return;
  }
  const remaining = elPigmentDrawer.scrollHeight - elPigmentDrawer.clientHeight - elPigmentDrawer.scrollTop;
  elPigmentDrawer.classList.toggle("can-scroll-down", remaining > 4);
}

function updateAllSwatchRowFades() {
  updateSwatchRowFade(elSwatchRow);
  updateSwatchRowFade(elMasterSwatchRow);
  updatePigmentDrawerScrollFade();
}

function attachPigmentDrawerSwipeDismiss(drawerEl) {
  if (!drawerEl || drawerEl.dataset.swipeBound === "1") return;
  drawerEl.dataset.swipeBound = "1";

  let tracking = false;
  let dragging = false;
  let dismissing = false;
  let startX = 0;
  let startY = 0;
  let lastY = 0;
  let startTime = 0;
  let dismissTimer = null;
  let activePointerCleanup = null;

  const isInteractiveTarget = (target) => {
    if (!(target instanceof Element)) return false;
    return Boolean(
      target.closest(
        "button, input, textarea, select, a, .swatch-pad-frame, #swatch-pad-canvas, [role='button'], [role='radio'], [role='tab']"
      )
    );
  };

  const applyDragVisuals = (clampedY) => {
    const p = Math.min(1, clampedY / 260);
    const opacity = 1 - p * 0.22;
    const bgAlpha = 0.83 - p * 0.16;
    const blurPx = 14 + p * 6;
    const useBlur = !document.body.classList.contains("no-frosted-blur");
    drawerEl.style.transform = `translateY(${clampedY}px)`;
    drawerEl.style.opacity = opacity.toFixed(3);
    drawerEl.style.backgroundColor = `rgba(36, 32, 29, ${bgAlpha.toFixed(3)})`;
    if (useBlur) {
      drawerEl.style.backdropFilter = `blur(${blurPx.toFixed(1)}px)`;
      drawerEl.style.webkitBackdropFilter = `blur(${blurPx.toFixed(1)}px)`;
    }
  };

  const resetVisuals = () => {
    drawerEl.classList.remove("dragging");
    drawerEl.style.transform = "";
    drawerEl.style.opacity = "";
    drawerEl.style.backgroundColor = "";
    drawerEl.style.backdropFilter = "";
    drawerEl.style.webkitBackdropFilter = "";
  };

  drawerEl._cleanupSwipeDrag = () => {
    if (dismissTimer) {
      clearTimeout(dismissTimer);
      dismissTimer = null;
    }
    if (activePointerCleanup) {
      activePointerCleanup();
      activePointerCleanup = null;
    }
    tracking = false;
    dragging = false;
    dismissing = false;
    resetVisuals();
  };

  const finishDrag = () => {
    if (!tracking) return;
    tracking = false;
    if (!dragging) return;
    dragging = false;
    const dy = Math.max(0, lastY - startY);
    const dt = Math.max(1, performance.now() - startTime);
    const velocity = dy / dt;
    drawerEl.classList.remove("dragging");

    if (dy >= 68 || (dy >= 32 && velocity >= 0.42)) {
      dismissing = true;
      drawerEl.style.transform = "translateY(100%)";
      drawerEl.style.opacity = "0";
      drawerEl.style.backdropFilter = "blur(6px)";
      drawerEl.style.webkitBackdropFilter = "blur(6px)";
      if (dismissTimer) clearTimeout(dismissTimer);
      dismissTimer = setTimeout(() => {
        dismissTimer = null;
        dismissing = false;
        if (state.showPigments) {
          state.showPigments = false;
          renderHUD();
        }
        resetVisuals();
      }, 160);
    } else {
      resetVisuals();
    }
  };

  drawerEl.addEventListener("touchstart", (e) => {
    if (dismissing || !state.showPigments) return;
    if (e.touches.length !== 1) {
      tracking = false;
      if (dragging) {
        dragging = false;
        resetVisuals();
      }
      return;
    }
    if (isInteractiveTarget(e.target)) return;
    if (drawerEl.scrollTop > 2) return;
    const t = e.touches[0];
    tracking = true;
    dragging = false;
    startX = t.clientX;
    startY = t.clientY;
    lastY = t.clientY;
    startTime = performance.now();
  }, { passive: true });

  drawerEl.addEventListener("touchmove", (e) => {
    if (!tracking || dismissing || e.touches.length !== 1) return;
    const t = e.touches[0];
    const dx = t.clientX - startX;
    const dy = t.clientY - startY;
    lastY = t.clientY;

    if (!dragging) {
      if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy)) {
        tracking = false;
        return;
      }
      if (dy < -6) {
        tracking = false;
        return;
      }
      if (dy > 8 && drawerEl.scrollTop <= 1) {
        dragging = true;
        drawerEl.classList.add("dragging");
      } else {
        return;
      }
    }

    if (e.cancelable) e.preventDefault();
    applyDragVisuals(Math.max(0, dy));
  }, { passive: false });

  drawerEl.addEventListener("touchend", finishDrag, { passive: true });
  drawerEl.addEventListener("touchcancel", () => {
    tracking = false;
    dragging = false;
    if (!dismissing) resetVisuals();
  }, { passive: true });

  // Also support dragging down from empty space with mouse / pen
  drawerEl.addEventListener("pointerdown", (e) => {
    if (e.pointerType === "touch" || e.button !== 0 || dismissing || !state.showPigments) return;
    if (isInteractiveTarget(e.target)) return;
    // Ignore clicks on the native vertical scrollbar track on the right edge
    if (drawerEl.scrollHeight > drawerEl.clientHeight) {
      const rect = drawerEl.getBoundingClientRect();
      if (e.clientX >= rect.right - 14) return;
    }
    if (activePointerCleanup) {
      activePointerCleanup();
      activePointerCleanup = null;
    }
    tracking = true;
    dragging = false;
    startX = e.clientX;
    startY = e.clientY;
    lastY = e.clientY;
    startTime = performance.now();

    const onMove = (ev) => {
      if (!tracking || dismissing) return;
      const dx = ev.clientX - startX;
      const dy = ev.clientY - startY;
      lastY = ev.clientY;
      if (!dragging) {
        if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy)) {
          cleanup();
          tracking = false;
          return;
        }
        if (dy < -6) {
          cleanup();
          tracking = false;
          return;
        }
        if (dy > 7) {
          dragging = true;
          drawerEl.classList.add("dragging");
        } else {
          return;
        }
      }
      applyDragVisuals(Math.max(0, dy));
    };
    const cleanup = () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      window.removeEventListener("pointercancel", onUp);
      window.removeEventListener("blur", onUp);
      activePointerCleanup = null;
    };
    const onUp = () => {
      cleanup();
      finishDrag();
    };
    activePointerCleanup = cleanup;
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
    window.addEventListener("pointercancel", onUp);
    window.addEventListener("blur", onUp);
  });
}

if (elPigmentDrawer) {
  elPigmentDrawer.addEventListener("scroll", updatePigmentDrawerScrollFade, { passive: true });
  attachPigmentDrawerSwipeDismiss(elPigmentDrawer);
}
if (elSwatchRow) {
  elSwatchRow.addEventListener("scroll", () => updateSwatchRowFade(elSwatchRow), { passive: true });
}
if (elMasterSwatchRow) {
  elMasterSwatchRow.addEventListener("scroll", () => updateSwatchRowFade(elMasterSwatchRow), { passive: true });
}
if (elFrontierPill) {
  elFrontierPill.addEventListener("click", () => {
    const res = checkStrokeFrontier(state.camera.centerX, state.camera.centerY);
    const target = res.nearest || { centerX: 0, centerY: 0 };
    const targetZoom = state.camera.zoom < 0.75 ? 1 : state.camera.zoom;
    glideCameraTo(target.centerX, target.centerY, targetZoom, 520);
  });
}

window.addEventListener("resize", () => {
  resizeCanvas();
  clampActiveMinimapPosition();
  updateAllSwatchRowFades();
});

window.addEventListener("keydown", (e) => {
  if (e.key === "Tab" && state.activeModal) {
    const sheet = document.getElementById("modal-sheet");
    if (sheet) {
      const focusables = Array.from(
        sheet.querySelectorAll(
          'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
        )
      ).filter((el) => el.offsetParent !== null);
      if (focusables.length > 0) {
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        if (e.shiftKey && (document.activeElement === first || document.activeElement === sheet)) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first.focus();
        }
      }
    }
    return;
  }

  if (state.wallGazer && state.galleryStroll && !state.activeModal) {
    noteStrollUserActivity(e.key !== "Escape" && e.key.toLowerCase() !== "h");
  }

  if (e.key === "Escape") {
    if (state.activeModal && state.activeModal !== "guidelines") {
      e.preventDefault();
      closeModal();
    } else if (tvPainters.isOpen()) {
      tvPainters.handleKeyDown(e);
    } else if (state.wallGazer && (state.gazerHudHidden || state.strollHudAutoHidden)) {
      e.preventDefault();
      if (state.gazerHudHidden) setGazerHudHidden(false, false);
      if (state.strollHudAutoHidden) noteStrollUserActivity(true);
    } else if (state.showPigments) {
      e.preventDefault();
      state.showPigments = false;
      renderHUD();
    } else if (state.inspectedArtist || state.selectedArea || state.selectionBox) {
      e.preventDefault();
      clearCanvasSelection();
      renderCanvas();
      renderHUD();
    }
    return;
  }

  if (tvPainters.isOpen() && !state.activeModal) {
    tvPainters.handleKeyDown(e);
    return;
  }

  if (isTypingTarget(e.target)) return;

  // ? (or Shift + /) -> Toggle Keyboard Shortcuts guide
  const isQuestionKey = e.key === "?" || (e.code === "Slash" && e.shiftKey);
  if (isQuestionKey && !e.ctrlKey && !e.metaKey && !e.altKey) {
    e.preventDefault();
    if (e.repeat) return;
    if (state.activeModal === "shortcuts") {
      closeModal();
    } else if (!state.activeModal) {
      openModal("shortcuts");
    }
    return;
  }

  if (state.activeModal) return;

  // Cmd+Z / Ctrl+Z -> Undo last stroke; Cmd+Shift+Z / Ctrl+Shift+Z / Cmd+Y / Ctrl+Y -> Redo
  const isZKey = e.key.toLowerCase() === "z" || e.code === "KeyZ";
  const isYKey = e.key.toLowerCase() === "y" || e.code === "KeyY";
  if ((e.metaKey || e.ctrlKey) && !e.altKey && ((e.shiftKey && isZKey) || (!e.shiftKey && isYKey))) {
    e.preventDefault();
    if (!e.repeat && !state.wallGazer) {
      redoLastStroke();
    }
    return;
  }
  if ((e.metaKey || e.ctrlKey) && !e.shiftKey && !e.altKey && isZKey) {
    e.preventDefault();
    if (!e.repeat && !state.wallGazer) {
      undoLastStroke();
    }
    return;
  }

  // Alt+Shift+P -> Hidden developer-only performance diagnostics overlay
  if (e.altKey && e.shiftKey && !e.ctrlKey && !e.metaKey && (e.code === "KeyP" || e.key.toLowerCase() === "p")) {
    e.preventDefault();
    if (!e.repeat) {
      perfDiagnostics.toggle();
    }
    return;
  }

  if (e.ctrlKey || e.metaKey || e.altKey) return;

  // Hold Spacebar -> temporary Pan tool, snap back on release (never interrupt an active stroke or drag)
  if (e.code === "Space") {
    e.preventDefault();
    if (
      !e.repeat &&
      !state.wallGazer &&
      !drawingActive &&
      !pendingTouchStroke &&
      !state.zoomBox &&
      !state.selectionBox &&
      !activeStencilHandle &&
      !activeGuideHandle &&
      spaceReturnMode === null &&
      state.mode !== "pan"
    ) {
      spaceReturnMode = state.mode;
      state.mode = "pan";
      canvasCursorHover = "";
      wheelGestureController.reset();
      renderHUD();
      syncBrushCursorRing();
    }
    return;
  }

  if (e.repeat) return;
  const k = e.key.toLowerCase();
  if (k === "b" || e.code === "KeyB") {
    e.preventDefault();
    if (state.wallGazer) {
      stopGalleryStroll(false);
      state.wallGazer = false;
      state.gazerHudHidden = false;
      state.strollHudAutoHidden = false;
      clearStrollHudIdleTimer();
      document.body.classList.remove("gazer-hud-hidden");
      hideGazerHudHintToast();
      state.mode = "draw";
      state.showPigments = true;
    } else {
      state.showPigments = !state.showPigments;
    }
    renderHUD();
  } else if (k === "d") {
    e.preventDefault();
    spaceReturnMode = null;
    setInteractionMode("draw", false);
  } else if (k === "h") {
    e.preventDefault();
    spaceReturnMode = null;
    if (state.wallGazer) {
      if (state.strollHudAutoHidden && !state.gazerHudHidden) {
        noteStrollUserActivity(true);
      } else {
        setGazerHudHidden(!state.gazerHudHidden, true);
      }
    } else {
      setInteractionMode("pan", false);
    }
  } else if (k === "s" || k === "v") {
    e.preventDefault();
    spaceReturnMode = null;
    setInteractionMode("select", false);
  } else if (k === "z") {
    e.preventDefault();
    spaceReturnMode = null;
    setInteractionMode("zoom", false);
  } else if (k === "g") {
    e.preventDefault();
    spaceReturnMode = null;
    elGazerBtn.click();
  }
});

window.addEventListener("keyup", (e) => {
  if (e.code === "Space" && spaceReturnMode !== null) {
    const prev = spaceReturnMode;
    spaceReturnMode = null;
    wheelGestureController.reset();
    if (!state.wallGazer) {
      state.mode = prev;
      renderHUD();
      syncBrushCursorRing();
    } else {
      syncCanvasCursorState();
    }
  }
});

window.addEventListener("pointermove", (e) => {
  if (!state.wallGazer || !state.galleryStroll || state.activeModal) {
    lastStrollPointerPos = { x: e.clientX, y: e.clientY };
    return;
  }
  const prev = lastStrollPointerPos;
  if (prev && Math.hypot(e.clientX - prev.x, e.clientY - prev.y) < 1.5) return;
  lastStrollPointerPos = { x: e.clientX, y: e.clientY };
  noteStrollUserActivity(true);
}, { passive: true });

window.addEventListener("pointerdown", () => {
  if (state.wallGazer && state.galleryStroll && !state.activeModal) {
    noteStrollUserActivity(true);
  }
}, { passive: true });

window.addEventListener("touchstart", () => {
  if (state.wallGazer && state.galleryStroll && !state.activeModal) {
    noteStrollUserActivity(true);
  }
}, { passive: true });

window.addEventListener("wheel", () => {
  if (state.wallGazer && state.galleryStroll && !state.activeModal) {
    noteStrollUserActivity(true);
  }
}, { passive: true });

window.addEventListener("blur", () => {
  clearCanvasCursorHover();
  hideBrushCursor();
  wheelGestureController.reset();
  if (spaceReturnMode !== null) {
    const prev = spaceReturnMode;
    spaceReturnMode = null;
    if (!state.wallGazer) {
      state.mode = prev;
      renderHUD();
      syncBrushCursorRing();
    } else {
      syncCanvasCursorState();
    }
  } else {
    syncCanvasCursorState();
  }
});
let lastHudHourBucket = currentHourBucket();
let quietCourtyardTickCounter = 0;
setInterval(() => {
  if (document.hidden) return;
  const nowBucket = currentHourBucket();
  if (nowBucket !== lastHudHourBucket) {
    lastHudHourBucket = nowBucket;
    courtyardDelights.syncCourtyardLight(activeSurfaceTone());
    courtyardDelights.onHourChanged();
    renderHUD();
    if (state.activeModal === "studio") {
      renderModal({ liveUpdate: true });
    }
    return;
  }
  quietCourtyardTickCounter = (quietCourtyardTickCounter + 1) % 15;
  if (quietCourtyardTickCounter === 0) {
    courtyardDelights.tickQuietMoments({
      isDrawing: drawingActive,
      hasModal: Boolean(state.activeModal),
      isStrolling: Boolean(state.galleryStroll),
      animationsEnabled: perfSettings().animationsEnabled !== false,
      viewW,
      viewH
    });
  }
  const inPrivate = isInPrivateStudio();
  if (!inPrivate && !isRestoringSession() && strokesRemaining() <= 0) {
    const maxHr = maxStrokesPerHour();
    const countdown = formatCountdown(secondsUntilNextHour());
    const quotaText = `0/${maxHr} · ${countdown}`;
    if (elQuotaLabel) {
      elQuotaLabel.textContent = quotaText;
    } else if (elQuotaBtn) {
      elQuotaBtn.textContent = quotaText;
    }
    if (!state.notice && !state.wallGazer && elBanner) {
      const msg = `Hourly limit reached (${maxHr}/${maxHr}). Explore freely while strokes recharge in ${countdown}.`;
      elBanner.dataset.renderKey = `${msg}::${msg}::`;
      elBanner.textContent = msg;
    }
  }
}, 1000);

function formatWebVersionLabel() {
  return `PubWall™ Web · v${APP_VERSION_NAME} (${APP_VERSION_CODE}) · ${WEB_BUNDLE_REV}`;
}

function buildWebSupportInfo() {
  const ua = navigator.userAgent || "";
  let browser = "Browser";
  if (/Edg\//.test(ua)) browser = "Edge";
  else if (/Firefox\//.test(ua)) browser = "Firefox";
  else if (/Chrome\//.test(ua) && !/Edg\//.test(ua)) browser = "Chrome";
  else if (/Safari\//.test(ua) && !/Chrome\//.test(ua)) browser = "Safari";
  const touchCapable = (navigator.maxTouchPoints || 0) > 0 ? "Touch" : "Pointer";
  const syncMode = state.user ? "Cloud" : "On-Device";
  const slowMode = isSlowConnectionMode(perfSettings()) ? "On" : "Off";
  return `PubWall Web v${APP_VERSION_NAME} (${APP_VERSION_CODE}) ${WEB_BUNDLE_REV} | ${browser} | ${window.innerWidth}x${window.innerHeight} | ${touchCapable} | Sync: ${syncMode} | SlowMode: ${slowMode}`;
}

async function copyWebSupportInfo() {
  const info = buildWebSupportInfo();
  const hintEl = document.getElementById("studio-version-hint");
  try {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      await navigator.clipboard.writeText(info);
    } else {
      const ta = document.createElement("textarea");
      ta.value = info;
      ta.setAttribute("readonly", "");
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      ta.remove();
    }
    if (hintEl) {
      hintEl.textContent = "Support info copied";
      setTimeout(() => {
        if (hintEl.isConnected) hintEl.textContent = "Tap to copy support info";
      }, 2400);
    }
    showNotice("Support info copied to clipboard");
  } catch {
    showNotice(info);
  }
}

document.body.classList.toggle("no-animations", !perfSettings().animationsEnabled);
document.body.classList.toggle("no-frosted-blur", perfSettings().frostedOverlays === false);
courtyardDelights.syncCourtyardLight(activeSurfaceTone());
courtyardDelights.bindColophonLedger(document.querySelector(".wall-colophon"));
hudTooltipController.bind();
resizeCanvas();
renderHUD();
if (urlSpot) {
  showNotice(`Opened shared spot (X ${Math.round(urlSpot.centerX)}, Y ${Math.round(urlSpot.centerY)})`);
}
initOptionalFirebase();
