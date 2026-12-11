// Firebase server steps for Superfit.
//
// onFeedbackCreated: each piece of feedback the app saves (users/{uid}/feedback/{id}) is emailed to
// the support inbox, with the screenshot attached and Reply-To set to the person's email when they
// allowed it. Sent through Gmail with an app password kept as a Firebase secret, never in the code:
//   firebase functions:secrets:set GMAIL_APP_PASSWORD
// The document keeps a status: "emailed", "email_failed" (kept for reading in the Firebase console)
// or "too_many" (more than MAX_PER_DAY from one account in a day are kept but not emailed).

const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const logger = require("firebase-functions/logger");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const nodemailer = require("nodemailer");
const { buildFeedbackEmail } = require("./feedbackEmail");

initializeApp();

const SUPPORT_INBOX = "ntlabssupport@gmail.com";
const GMAIL_APP_PASSWORD = defineSecret("GMAIL_APP_PASSWORD");
const MAX_PER_DAY = 10;
const DAY_MS = 24 * 60 * 60 * 1000;

exports.onFeedbackCreated = onDocumentCreated(
  {
    document: "users/{uid}/feedback/{feedbackId}",
    secrets: [GMAIL_APP_PASSWORD],
    // Must match the Firestore database's location; check with `firebase firestore:databases:list`.
    region: process.env.FEEDBACK_REGION || "us-central1",
    retry: false,
    memory: "256MiB",
  },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;
    const data = snapshot.data();
    const { uid, feedbackId } = event.params;

    const since = Date.now() - DAY_MS;
    const recent = await getFirestore()
      .collection(`users/${uid}/feedback`)
      .where("createdAt", ">", since)
      .count()
      .get();
    if (recent.data().count > MAX_PER_DAY) {
      logger.warn("Too much feedback from one account today; kept but not emailed", { uid });
      await snapshot.ref.update({ status: "too_many" });
      return;
    }

    const transport = nodemailer.createTransport({
      service: "gmail",
      auth: { user: SUPPORT_INBOX, pass: GMAIL_APP_PASSWORD.value() },
    });
    try {
      await transport.sendMail(buildFeedbackEmail(data, { from: SUPPORT_INBOX, to: SUPPORT_INBOX, uid, docId: feedbackId }));
      await snapshot.ref.update({ status: "emailed", emailedAt: Date.now() });
    } catch (error) {
      logger.error("Couldn't email feedback", { uid, feedbackId, message: error.message });
      await snapshot.ref.update({ status: "email_failed" });
    }
  }
);
