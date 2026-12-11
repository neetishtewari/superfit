const test = require("node:test");
const assert = require("node:assert");
const { buildFeedbackEmail, replyAddress } = require("../feedbackEmail");

const base = {
  text: "Could the coach remind me to drink water? <b>please</b>",
  kind: "idea",
  platform: "Android",
  appVersion: "1.0.65",
  versionCode: 69,
  model: "Samsung SM-S921B",
  os: "Android 15",
  locale: "en-IN",
  coachStyle: "ROAST",
  createdAt: Date.UTC(2026, 11, 12, 5, 0),
};
const opts = { from: "support@example.com", to: "support@example.com", uid: "u1", docId: "d1" };

test("subject names the kind, version and phone", () => {
  const mail = buildFeedbackEmail(base, opts);
  assert.strictEqual(mail.subject, "Superfit feedback: Idea · 1.0.65 · Android");
});

test("words are escaped in the html part", () => {
  const mail = buildFeedbackEmail(base, opts);
  assert.ok(mail.html.includes("&lt;b&gt;please&lt;/b&gt;"));
  assert.ok(!mail.html.includes("<b>please"));
});

test("reply goes to the person only when they left an email", () => {
  assert.strictEqual(buildFeedbackEmail(base, opts).replyTo, undefined);
  const withEmail = buildFeedbackEmail({ ...base, email: "priya@example.com" }, opts);
  assert.strictEqual(withEmail.replyTo, "priya@example.com");
  assert.strictEqual(withEmail.from, "Superfit feedback <support@example.com>");
});

test("odd addresses are not used for replies", () => {
  assert.strictEqual(replyAddress("a@b.co\nBcc: x@y.z"), null);
  assert.strictEqual(replyAddress("not an email"), null);
  assert.strictEqual(replyAddress(" ok@mail.com "), "ok@mail.com");
});

test("screenshot is attached as a jpeg", () => {
  const mail = buildFeedbackEmail({ ...base, screenshot: "AAAA" }, opts);
  assert.strictEqual(mail.attachments.length, 1);
  assert.strictEqual(mail.attachments[0].filename, "screenshot.jpg");
  assert.strictEqual(buildFeedbackEmail(base, opts).attachments, undefined);
});

test("no kind still reads well", () => {
  const mail = buildFeedbackEmail({ ...base, kind: "none" }, opts);
  assert.ok(mail.subject.startsWith("Superfit feedback: Feedback"));
});
