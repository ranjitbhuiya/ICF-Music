const admin = require('firebase-admin');
const { onDocumentCreated, onDocumentWritten } = require('firebase-functions/v2/firestore');
const { onSchedule } = require('firebase-functions/v2/scheduler');
const { getFirestore } = require('firebase-admin/firestore');

admin.initializeApp();

const DATABASE_ID = 'ai-studio-android-icfmusic-9055fec4-de07-428a-8506-12c5fc82ad62';
const OWNER_EMAIL = 'care.ranjitbhuiya@gmail.com';
const BROADCAST_TOPIC = 'icf_music_all_users';

function db() {
  return getFirestore(DATABASE_ID);
}

async function isAuthorizedOwner(authorUid, authorEmail) {
  if (authorEmail && authorEmail.toLowerCase() === OWNER_EMAIL) {
    return true;
  }
  if (!authorUid) {
    return false;
  }
  const adminSnap = await db().collection('admins').doc(authorUid).get();
  return adminSnap.exists;
}

function buildDataPayload(notificationId, data) {
  return {
    notificationId,
    title: String(data.title || ''),
    message: String(data.message || ''),
    category: String(data.category || 'IMPORTANT_ANNOUNCEMENT'),
    imageUrl: String(data.imageUrl || ''),
    releaseVersion: String(data.releaseVersion || ''),
    updateInfo: String(data.updateInfo || ''),
    updateUrl: String(data.updateUrl || ''),
    createdAtMs: String(Date.now()),
  };
}

async function dispatchAnnouncement(docRef, notificationId, data) {
  const authorized = await isAuthorizedOwner(data.authorUid, data.authorEmail);
  if (!authorized) {
    await docRef.update({
      deliveryStatus: 'FAILED',
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    return;
  }

  const messaging = admin.messaging();
  const payloadData = buildDataPayload(notificationId, data);

  try {
    const topicMessage = {
      topic: data.targetTopic || BROADCAST_TOPIC,
      notification: {
        title: String(data.title || 'ICF Music'),
        body: String(data.message || ''),
        ...(data.imageUrl ? { imageUrl: String(data.imageUrl) } : {}),
      },
      android: {
        priority: 'high',
        notification: {
          channelId: 'icf_music_announcements',
          tag: notificationId,
        },
      },
      data: payloadData,
    };

    await messaging.send(topicMessage);

    const tokenSnapshots = await db()
      .collectionGroup('fcmTokens')
      .where('notificationsEnabled', '==', true)
      .get();

    const uniqueTokens = new Map();
    for (const snap of tokenSnapshots.docs) {
      const tokenVal = snap.get('token');
      if (typeof tokenVal === 'string' && tokenVal.length >= 16) {
        if (!uniqueTokens.has(tokenVal)) {
          uniqueTokens.set(tokenVal, []);
        }
        uniqueTokens.get(tokenVal).push(snap.ref);
      }
    }

    let deliveredCount = Math.max(1, uniqueTokens.size);
    let failedTokenCount = 0;

    const allTokenStrings = Array.from(uniqueTokens.keys());
    const batchSize = 500;
    for (let i = 0; i < allTokenStrings.length; i += batchSize) {
      const chunk = allTokenStrings.slice(i, i + batchSize);
      const response = await messaging.sendEachForMulticast(
        {
          tokens: chunk,
          data: payloadData,
        },
        true
      );
      const deletePromises = [];
      response.responses.forEach((res, idx) => {
        if (!res.success && res.error) {
          const code = res.error.code;
          if (
            code === 'messaging/registration-token-not-registered' ||
            code === 'messaging/invalid-registration-token'
          ) {
            failedTokenCount += 1;
            const staleRefs = uniqueTokens.get(chunk[idx]) || [];
            staleRefs.forEach((ref) => deletePromises.push(ref.delete()));
          }
        }
      });
      if (deletePromises.length > 0) {
        await Promise.allSettled(deletePromises);
      }
      deliveredCount = Math.max(0, uniqueTokens.size - failedTokenCount);
    }

    await docRef.update({
      deliveryStatus: 'SENT',
      published: true,
      deliveredCount,
      failedTokenCount,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  } catch (err) {
    console.error('Failed to dispatch announcement', notificationId, err);
    await docRef.update({
      deliveryStatus: 'FAILED',
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }
}

exports.onAnnouncementCreated = onDocumentCreated(
  {
    document: 'announcements/{notificationId}',
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    const notificationId = event.params.notificationId;

    if (data.deliveryStatus === 'SCHEDULED' && data.scheduledAtMs > Date.now()) {
      return;
    }

    await dispatchAnnouncement(snap.ref, notificationId, data);
  }
);

exports.dispatchScheduledAnnouncements = onSchedule(
  {
    schedule: 'every 5 minutes',
  },
  async () => {
    const nowMs = Date.now();
    const dueSnap = await db()
      .collection('announcements')
      .where('deliveryStatus', '==', 'SCHEDULED')
      .where('scheduledAtMs', '<=', nowMs)
      .get();

    for (const doc of dueSnap.docs) {
      await dispatchAnnouncement(doc.ref, doc.id, doc.data());
    }
  }
);

// Server-side verification & publish timestamp enforcement for ICF Music Play CMS
exports.onPlayContentWritten = onDocumentWritten(
  {
    document: 'playContent/{contentId}',
    database: DATABASE_ID,
  },
  async (event) => {
    const afterSnap = event.data?.after;
    if (!afterSnap || !afterSnap.exists) return;

    const after = afterSnap.data();
    const before = event.data?.before?.exists ? event.data.before.data() : null;

    const authorized = await isAuthorizedOwner(after.authorUid, after.authorEmail);
    if (!authorized) {
      console.error('Unauthorized Play content write detected; quarantining:', event.params.contentId);
      await afterSnap.ref.delete();
      return;
    }

    const justPublished = after.published === true && (!before || before.published !== true);
    if (justPublished && (!after.publishedAtMs || after.publishedAtMs <= 0)) {
      await afterSnap.ref.update({
        publishedAtMs: Date.now(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
  }
);
