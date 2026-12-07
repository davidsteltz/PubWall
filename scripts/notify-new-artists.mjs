#!/usr/bin/env node
/**
 * PubWall New-Artist Live Wall Email Alert
 *
 * Scans public strokes in Firestore (`wall_strokes`), tracks previously seen
 * artist UIDs in `/wall_meta/artist_alerts`, and sends a personal email alert
 * whenever a brand-new artist adds to the live wall.
 *
 * On the very first run (when `/wall_meta/artist_alerts` does not exist yet),
 * it records all existing artists as the baseline so you aren't flooded with
 * historical alerts.
 *
 * Required GitHub Secret / environment variable:
 *   FIREBASE_SERVICE_ACCOUNT_JSON  - Full JSON contents of your Firebase service account key
 *
 * Email delivery — configure EITHER Resend (recommended) OR Gmail/SMTP:
 *   Option A (Resend — zero dependencies, free tier):
 *     RESEND_API_KEY               - Your Resend API key (re_...)
 *     ALERT_EMAIL_FROM             - Optional sender (default: "PubWall Alerts <onboarding@resend.dev>")
 *
 *   Option B (Gmail App Password / SMTP):
 *     SMTP_USER                    - Your Gmail address (e.g. davidsteltz@gmail.com)
 *     SMTP_PASS                    - 16-character Google App Password
 *     SMTP_HOST                    - Optional (default: smtp.gmail.com)
 *     SMTP_PORT                    - Optional (default: 465)
 *
 * Optional:
 *   ALERT_EMAIL_TO                 - Recipient email (default: davidsteltz@gmail.com)
 *   PUBWALL_WEB_URL                - Public web viewer URL (default: https://davidsteltz.github.io/PubWall/)
 *   SEND_TEST_EMAIL                - "true" to send a test alert even if no new artists joined
 */

import crypto from "node:crypto";
import path from "node:path";
import { createRequire } from "node:module";

import { FIREBASE_WEB_CONFIG } from "../docs/firebase-web-config.js";

const DEFAULT_RECIPIENT = "davidsteltz@gmail.com";
const DEFAULT_WEB_URL = "https://davidsteltz.github.io/PubWall/";
const SEND_TEST_EMAIL = String(process.env.SEND_TEST_EMAIL || "false").toLowerCase() === "true";

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function base64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

async function getGoogleAccessToken(serviceAccount) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claimSet = base64Url(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: "https://www.googleapis.com/auth/datastore",
      aud: serviceAccount.token_uri || "https://oauth2.googleapis.com/token",
      iat: now,
      exp: now + 3600
    })
  );
  const unsigned = `${header}.${claimSet}`;
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(unsigned);
  signer.end();
  const signature = base64Url(signer.sign(serviceAccount.private_key));
  const assertion = `${unsigned}.${signature}`;

  const tokenUrl = serviceAccount.token_uri || "https://oauth2.googleapis.com/token";
  const res = await fetch(tokenUrl, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Failed to obtain Google OAuth token (${res.status}): ${errText}`);
  }
  const json = await res.json();
  return json.access_token;
}

function decodeFirestoreValue(val) {
  if (!val || typeof val !== "object") return null;
  if ("stringValue" in val) return val.stringValue;
  if ("integerValue" in val) return Number(val.integerValue);
  if ("doubleValue" in val) return Number(val.doubleValue);
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("timestampValue" in val) return val.timestampValue;
  if ("nullValue" in val) return null;
  if ("arrayValue" in val) {
    return (val.arrayValue.values || []).map(decodeFirestoreValue);
  }
  if ("mapValue" in val) {
    const out = {};
    for (const [k, v] of Object.entries(val.mapValue.fields || {})) {
      out[k] = decodeFirestoreValue(v);
    }
    return out;
  }
  return null;
}

function decodeDocument(doc) {
  const fields = doc.fields || {};
  const obj = { id: String(doc.name || "").split("/").pop() || "" };
  for (const [k, v] of Object.entries(fields)) {
    obj[k] = decodeFirestoreValue(v);
  }
  return obj;
}

function encodeStringArray(items) {
  return {
    arrayValue: {
      values: items.map((item) => ({ stringValue: String(item) }))
    }
  };
}

function firestoreDocumentsBase(projectId, databaseId) {
  return `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents`;
}

async function fetchPublicArtists(accessToken, projectId, databaseId) {
  const artistsByUid = new Map();
  let pageToken = "";
  const baseUrl = `${firestoreDocumentsBase(projectId, databaseId)}/wall_strokes`;

  while (true) {
    const url = new URL(baseUrl);
    url.searchParams.set("pageSize", "300");
    if (pageToken) url.searchParams.set("pageToken", pageToken);

    const res = await fetch(url.toString(), {
      headers: { Authorization: `Bearer ${accessToken}` }
    });
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`Firestore wall_strokes read failed (${res.status}): ${errText}`);
    }
    const json = await res.json();
    for (const doc of json.documents || []) {
      const parsed = decodeDocument(doc);
      if (parsed.visibility !== "public") continue;
      const userId = String(parsed.userId || "").trim();
      if (!userId) continue;

      const pointsX = Array.isArray(parsed.pointsX) ? parsed.pointsX.map(Number).filter(Number.isFinite) : [];
      const pointsY = Array.isArray(parsed.pointsY) ? parsed.pointsY.map(Number).filter(Number.isFinite) : [];
      const midIdx = pointsX.length > 0 ? Math.floor(pointsX.length / 2) : -1;
      const cx = midIdx >= 0 && Number.isFinite(pointsX[midIdx]) ? pointsX[midIdx] : 0;
      const cy = midIdx >= 0 && Number.isFinite(pointsY[midIdx]) ? pointsY[midIdx] : 0;

      const tsMs = parsed.createdAt ? Date.parse(String(parsed.createdAt)) : 0;
      const safeTs = Number.isFinite(tsMs) ? tsMs : 0;
      const authorName = String(parsed.authorName || "").trim() || "Artist";
      const chunkId = String(parsed.chunkId || "0_0").trim();

      const existing = artistsByUid.get(userId);
      if (!existing) {
        artistsByUid.set(userId, {
          userId,
          authorName,
          strokeCount: 1,
          latestChunkId: chunkId,
          centerX: cx,
          centerY: cy,
          firstSeenAtMs: safeTs,
          lastSeenAtMs: safeTs
        });
      } else {
        existing.strokeCount += 1;
        if (safeTs > 0 && (existing.firstSeenAtMs === 0 || safeTs < existing.firstSeenAtMs)) {
          existing.firstSeenAtMs = safeTs;
        }
        if (safeTs >= existing.lastSeenAtMs) {
          existing.lastSeenAtMs = safeTs;
          existing.authorName = authorName;
          existing.latestChunkId = chunkId;
          existing.centerX = cx;
          existing.centerY = cy;
        }
      }
    }

    if (!json.nextPageToken) break;
    pageToken = json.nextPageToken;
  }

  return Array.from(artistsByUid.values()).sort((a, b) => a.lastSeenAtMs - b.lastSeenAtMs);
}

async function readAlertMeta(accessToken, projectId, databaseId) {
  const url = `${firestoreDocumentsBase(projectId, databaseId)}/wall_meta/artist_alerts`;
  const res = await fetch(url, {
    headers: { Authorization: `Bearer ${accessToken}` }
  });
  if (res.status === 404) {
    return null;
  }
  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Firestore wall_meta/artist_alerts read failed (${res.status}): ${errText}`);
  }
  const doc = await res.json();
  const parsed = decodeDocument(doc);
  return {
    notifiedUserIds: Array.isArray(parsed.notifiedUserIds)
      ? parsed.notifiedUserIds.map((u) => String(u).trim()).filter(Boolean)
      : [],
    lastCheckedAt: String(parsed.lastCheckedAt || ""),
    lastNotifiedArtistName: String(parsed.lastNotifiedArtistName || ""),
    alertRecipient: String(parsed.alertRecipient || DEFAULT_RECIPIENT)
  };
}

async function writeAlertMeta(accessToken, projectId, databaseId, payload) {
  const url = `${firestoreDocumentsBase(projectId, databaseId)}/wall_meta/artist_alerts`;
  const body = {
    fields: {
      notifiedUserIds: encodeStringArray(payload.notifiedUserIds),
      lastCheckedAt: { stringValue: String(payload.lastCheckedAt || new Date().toISOString()) },
      lastNotifiedArtistName: { stringValue: String(payload.lastNotifiedArtistName || "") },
      alertRecipient: { stringValue: String(payload.alertRecipient || DEFAULT_RECIPIENT) }
    }
  };
  const res = await fetch(url, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify(body)
  });
  if (!res.ok) {
    const errText = await res.text();
    throw new Error(`Firestore wall_meta/artist_alerts write failed (${res.status}): ${errText}`);
  }
}

function buildWallSpotUrl(baseUrl, artist) {
  const safeBase = baseUrl.endsWith("/") ? baseUrl : `${baseUrl}/`;
  const x = Math.round(Number.isFinite(artist.centerX) ? artist.centerX : 0);
  const y = Math.round(Number.isFinite(artist.centerY) ? artist.centerY : 0);
  return `${safeBase}?x=${x}&y=${y}&z=1.2`;
}

function buildEmailPayload(newArtists, totalArtistCount, webUrl, isTestEmail) {
  const count = newArtists.length;
  const subject = isTestEmail && count === 0
    ? "PubWall Alert Test — Live Wall Watcher is Active"
    : count === 1
      ? `PubWall: New artist "${newArtists[0].authorName}" just drew on the live wall`
      : `PubWall: ${count} new artists just drew on the live wall`;

  const artistRowsHtml = count > 0
    ? newArtists.map((artist) => {
        const spotUrl = buildWallSpotUrl(webUrl, artist);
        const safeName = escapeHtml(artist.authorName);
        const safeUid = escapeHtml(artist.userId.slice(0, 10));
        const safeChunk = escapeHtml(artist.latestChunkId);
        const strokeLabel = `${artist.strokeCount} stroke${artist.strokeCount === 1 ? "" : "s"}`;
        return `
          <tr>
            <td style="padding:14px 16px;border-bottom:1px solid #E5DED2;">
              <div style="font-size:16px;font-weight:700;color:#2C2621;">${safeName}</div>
              <div style="font-size:13px;color:#6E6459;margin-top:4px;">
                ${escapeHtml(strokeLabel)} &middot; Sector ${safeChunk} &middot; ID ${safeUid}&hellip;
              </div>
              <div style="margin-top:10px;">
                <a href="${escapeHtml(spotUrl)}" style="display:inline-block;padding:8px 14px;background:#2C2621;color:#F7F3EC;text-decoration:none;border-radius:8px;font-size:13px;font-weight:600;">
                  Jump to Their Spot on the Wall
                </a>
              </div>
            </td>
          </tr>
        `;
      }).join("")
    : `
      <tr>
        <td style="padding:16px;color:#2C2621;font-size:14px;line-height:1.5;">
          This is a test confirmation from your PubWall Live Wall Watcher. Currently tracking
          <strong>${totalArtistCount}</strong> unique artist${totalArtistCount === 1 ? "" : "s"} on the shared wall.
        </td>
      </tr>
    `;

  const html = `
<!DOCTYPE html>
<html lang="en">
<body style="margin:0;padding:24px;background:#F3EFE7;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#2C2621;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="max-width:560px;margin:0 auto;background:#FFFDF9;border:1px solid #DFD7C8;border-radius:16px;overflow:hidden;">
    <tr>
      <td style="padding:20px 22px;background:#2C2621;color:#F7F3EC;">
        <div style="font-size:12px;letter-spacing:0.08em;text-transform:uppercase;opacity:0.8;">PubWall Live Alert</div>
        <div style="font-size:20px;font-weight:700;margin-top:4px;">
          ${count > 0 ? `${count} New Artist${count === 1 ? "" : "s"} Joined the Wall` : "Live Wall Alert Test"}
        </div>
      </td>
    </tr>
    ${artistRowsHtml}
    <tr>
      <td style="padding:14px 22px;background:#F7F3EC;font-size:12px;color:#6E6459;">
        Total unique artists on PubWall: <strong>${totalArtistCount}</strong> &middot;
        <a href="${escapeHtml(webUrl)}" style="color:#2C2621;">Open PubWall Web</a>
      </td>
    </tr>
  </table>
</body>
</html>`.trim();

  const textLines = count > 0
    ? [
        `PubWall Live Alert — ${count} new artist${count === 1 ? "" : "s"} added to the shared wall:`,
        "",
        ...newArtists.map((artist) => {
          const spotUrl = buildWallSpotUrl(webUrl, artist);
          return `- ${artist.authorName} (${artist.strokeCount} stroke${artist.strokeCount === 1 ? "" : "s"}, sector ${artist.latestChunkId})\n  View spot: ${spotUrl}`;
        }),
        "",
        `Total unique artists on PubWall: ${totalArtistCount}`
      ]
    : [
        "PubWall Live Wall Alert Test",
        "",
        `Your alert watcher is active and tracking ${totalArtistCount} unique artist${totalArtistCount === 1 ? "" : "s"}.`,
        `Open PubWall: ${webUrl}`
      ];

  return { subject, html, text: textLines.join("\n") };
}

function loadNodemailer() {
  const require = createRequire(import.meta.url);
  const candidates = [
    "nodemailer",
    path.join(process.env.SMTP_MODULE_DIR || "/tmp/pubwall-mailer", "node_modules", "nodemailer")
  ];
  for (const candidate of candidates) {
    try {
      return require(candidate);
    } catch {
      // try next path
    }
  }
  throw new Error(
    "SMTP credentials were provided, but nodemailer is not installed. Install with: npm install --prefix /tmp/pubwall-mailer nodemailer"
  );
}

async function sendEmail({ to, subject, html, text }) {
  const resendApiKey = (process.env.RESEND_API_KEY || "").trim();
  if (resendApiKey) {
    const from = (process.env.ALERT_EMAIL_FROM || "PubWall Alerts <onboarding@resend.dev>").trim();
    const res = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${resendApiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        from,
        to: [to],
        subject,
        html,
        text
      })
    });
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`Resend API error (${res.status}): ${errText}`);
    }
    return "resend";
  }

  const smtpUser = (process.env.SMTP_USER || "").trim();
  const smtpPass = (process.env.SMTP_PASS || "").trim();
  if (smtpUser && smtpPass) {
    const nodemailer = loadNodemailer();
    const host = (process.env.SMTP_HOST || "smtp.gmail.com").trim();
    const port = Number.parseInt(process.env.SMTP_PORT || "465", 10) || 465;
    const transporter = nodemailer.createTransport({
      host,
      port,
      secure: port === 465,
      auth: {
        user: smtpUser,
        pass: smtpPass
      }
    });
    const from = (process.env.ALERT_EMAIL_FROM || `PubWall Alerts <${smtpUser}>`).trim();
    await transporter.sendMail({
      from,
      to,
      subject,
      html,
      text
    });
    return "smtp";
  }

  return null;
}

async function main() {
  const rawSa = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!rawSa || !rawSa.trim()) {
    throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON secret is required.");
  }

  const serviceAccount = JSON.parse(rawSa);
  const projectId = FIREBASE_WEB_CONFIG.projectId || serviceAccount.project_id;
  const databaseId = FIREBASE_WEB_CONFIG.databaseId || "(default)";
  const alertRecipient = (process.env.ALERT_EMAIL_TO || DEFAULT_RECIPIENT).trim();
  const webUrl = (process.env.PUBWALL_WEB_URL || DEFAULT_WEB_URL).trim();
  const nowIso = new Date().toISOString();

  const accessToken = await getGoogleAccessToken(serviceAccount);
  const allArtists = await fetchPublicArtists(accessToken, projectId, databaseId);
  const existingMeta = await readAlertMeta(accessToken, projectId, databaseId);

  // First run: record existing artists as baseline so we don't spam for historical drawings
  if (!existingMeta && !SEND_TEST_EMAIL) {
    const baselineIds = allArtists.map((a) => a.userId);
    await writeAlertMeta(accessToken, projectId, databaseId, {
      notifiedUserIds: baselineIds,
      lastCheckedAt: nowIso,
      lastNotifiedArtistName: "",
      alertRecipient
    });
    console.log(
      `[PubWall Alerts] Initialized baseline with ${baselineIds.length} existing artist(s). Future new artists will trigger email alerts to ${alertRecipient}.`
    );
    return;
  }

  const knownIds = new Set(existingMeta?.notifiedUserIds || []);
  const newArtists = existingMeta
    ? allArtists.filter((artist) => !knownIds.has(artist.userId))
    : [];

  if (newArtists.length === 0 && !SEND_TEST_EMAIL) {
    await writeAlertMeta(accessToken, projectId, databaseId, {
      notifiedUserIds: Array.from(knownIds),
      lastCheckedAt: nowIso,
      lastNotifiedArtistName: existingMeta?.lastNotifiedArtistName || "",
      alertRecipient
    });
    console.log(
      `[PubWall Alerts] No new artists since last check (${allArtists.length} total tracked).`
    );
    return;
  }

  const emailPayload = buildEmailPayload(newArtists, allArtists.length, webUrl, SEND_TEST_EMAIL);
  const provider = await sendEmail({
    to: alertRecipient,
    ...emailPayload
  });

  if (!provider) {
    console.log(
      `[PubWall Alerts] Detected ${newArtists.length} new artist(s), but no email provider secret is configured yet.`
    );
    console.log(
      "[PubWall Alerts] Add either RESEND_API_KEY (recommended) or SMTP_USER + SMTP_PASS in GitHub Repository Secrets to activate email delivery. Pending artists will remain queued until configured."
    );
    if (existingMeta) {
      await writeAlertMeta(accessToken, projectId, databaseId, {
        notifiedUserIds: Array.from(knownIds),
        lastCheckedAt: nowIso,
        lastNotifiedArtistName: existingMeta.lastNotifiedArtistName || "",
        alertRecipient
      });
    }
    return;
  }

  const updatedIds = existingMeta
    ? Array.from(new Set([...knownIds, ...newArtists.map((a) => a.userId)]))
    : allArtists.map((a) => a.userId);
  const latestAlertedName = newArtists.length > 0
    ? newArtists[newArtists.length - 1].authorName
    : (existingMeta?.lastNotifiedArtistName || "");

  await writeAlertMeta(accessToken, projectId, databaseId, {
    notifiedUserIds: updatedIds,
    lastCheckedAt: nowIso,
    lastNotifiedArtistName: latestAlertedName,
    alertRecipient
  });

  console.log(
    `[PubWall Alerts] Sent email via ${provider} to ${alertRecipient} (${newArtists.length} new artist(s); test=${SEND_TEST_EMAIL}).`
  );
}

main().catch((err) => {
  console.error("[PubWall Alerts] Error:", err);
  process.exit(1);
});
