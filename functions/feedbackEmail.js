// Builds the email for one piece of app feedback. Kept apart from index.js so it can be tested
// without Firebase.

const KINDS = {
  problem: "Something's not working",
  idea: "Idea",
  other: "Other",
  none: "Feedback",
};

function escapeHtml(value) {
  return String(value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

// A plain email address, or null. Only used as Reply-To, never as the sender.
function replyAddress(email) {
  if (typeof email !== "string") return null;
  const trimmed = email.trim();
  return /^[^\s@<>,;]+@[^\s@<>,;]+\.[^\s@<>,;]+$/.test(trimmed) ? trimmed : null;
}

function when(ms) {
  const date = new Date(typeof ms === "number" ? ms : Date.now());
  return date.toLocaleString("en-IN", { timeZone: "Asia/Kolkata", dateStyle: "medium", timeStyle: "short" }) + " IST";
}

/**
 * The email for [data] (the saved feedback document), from [from] to [to].
 * Returns nodemailer message options.
 */
function buildFeedbackEmail(data, { from, to, uid, docId }) {
  const kind = KINDS[data.kind] || KINDS.none;
  const text = String(data.text || "").slice(0, 3000);
  const version = data.appVersion ? `${data.appVersion} (${data.versionCode || "?"})` : "?";
  const platform = data.platform || "?";
  const reply = replyAddress(data.email);
  const details = [
    `Superfit ${version}`,
    data.model,
    data.os,
    data.locale,
    data.coachStyle ? `Coach: ${data.coachStyle}` : null,
    `Sent ${when(data.createdAt)}`,
  ].filter(Boolean);
  const replyLine = reply
    ? `Press Reply to answer ${reply}.`
    : "They didn't leave an email, so this can't be answered.";
  const ref = `User ${uid} · feedback ${docId}`;

  const message = {
    from: `Superfit feedback <${from}>`,
    to,
    subject: `Superfit feedback: ${kind} · ${data.appVersion || "?"} · ${platform}`,
    text: `${text}\n\n${details.join(" · ")}\n${replyLine}\n${ref}\n`,
    html:
      `<p style="font-size:15px;white-space:pre-wrap">${escapeHtml(text)}</p>` +
      `<p style="color:#55645e;font-size:13px">${details.map(escapeHtml).join(" · ")}</p>` +
      `<p style="color:#55645e;font-size:13px">${escapeHtml(replyLine)}</p>` +
      `<p style="color:#8a9a94;font-size:12px">${escapeHtml(ref)}</p>`,
  };
  if (reply) message.replyTo = reply;
  if (typeof data.screenshot === "string" && data.screenshot.length > 0) {
    message.attachments = [
      { filename: "screenshot.jpg", content: data.screenshot, encoding: "base64", contentType: "image/jpeg" },
    ];
  }
  return message;
}

module.exports = { buildFeedbackEmail, escapeHtml, replyAddress };
