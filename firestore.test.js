const test = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'gen-lang-client-0257302300';
const DATABASE_ID = 'ai-studio-android-icfmusic-9055fec4-de07-428a-8506-12c5fc82ad62';
const OWNER_EMAIL = 'care.ranjitbhuiya@gmail.com';

let testEnv;

function validAnnouncement(authorUid, overrides = {}) {
  const now = new Date();
  return {
    title: 'ICF Music v1.4.0 Available',
    message: 'Owner-controlled push notifications and Notification Center are now live.',
    category: 'NEW_APP_UPDATE',
    imageUrl: 'https://icfmusic.app/banners/v140.png',
    releaseVersion: '1.4.0',
    updateInfo: 'Added push notifications, Notification Center, and stability improvements.',
    updateUrl: 'https://icfmusic.app/updates/1.4.0',
    targetTopic: 'icf_music_all_users',
    deliveryStatus: 'QUEUED',
    published: true,
    authorUid,
    authorEmail: OWNER_EMAIL,
    createdAt: now,
    updatedAt: now,
    scheduledAtMs: 0,
    deliveredCount: 0,
    failedTokenCount: 0,
    ...overrides,
  };
}

function validDeviceToken(userId, overrides = {}) {
  return {
    token: 'fcm_token_example_1234567890abcdef',
    userId,
    deviceId: 'device_pixel_9_001',
    appVersion: '1.4.0',
    platform: 'android',
    subscribedTopic: 'icf_music_all_users',
    notificationsEnabled: true,
    updatedAt: new Date(),
    ...overrides,
  };
}

test.before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync('firestore.rules', 'utf8'),
      host: '127.0.0.1',
      port: 8085,
    },
  });
});

test.beforeEach(async () => {
  await testEnv.clearFirestore();
});

test.after(async () => {
  await testEnv.cleanup();
});

test('Unauthenticated users are denied read and write on all collections', async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(unauthDb.collection('announcements').doc('notif_1').get());
  await assertFails(unauthDb.collection('announcements').where('published', '==', true).get());
  await assertFails(
    unauthDb.collection('announcements').doc('notif_1').set(validAnnouncement('anon'))
  );
  await assertFails(
    unauthDb.collection('users').doc('user_a').collection('fcmTokens').doc('dev_1').get()
  );
  await assertFails(unauthDb.collection('admins').doc('owner_uid').get());
});

test('Verified App Owner can create, update, list, and delete announcements', async () => {
  const ownerCtx = testEnv.authenticatedContext('owner_uid', {
    email: OWNER_EMAIL,
    email_verified: true,
  });
  const ownerDb = ownerCtx.firestore(DATABASE_ID);
  const docRef = ownerDb.collection('announcements').doc('update_140');

  await assertSucceeds(docRef.set(validAnnouncement('owner_uid')));
  await assertSucceeds(docRef.get());
  await assertSucceeds(ownerDb.collection('announcements').get());
  await assertSucceeds(
    docRef.update({
      deliveryStatus: 'SENT',
      deliveredCount: 42,
      updatedAt: new Date(),
    })
  );
  await assertSucceeds(docRef.delete());
});

test('Spoofed unverified owner email cannot create announcements', async () => {
  const spoofCtx = testEnv.authenticatedContext('attacker_uid', {
    email: OWNER_EMAIL,
    email_verified: false,
  });
  const spoofDb = spoofCtx.firestore(DATABASE_ID);
  await assertFails(
    spoofDb.collection('announcements').doc('spoof_1').set(validAnnouncement('attacker_uid'))
  );
});

test('Normal signed-in users can read published announcements but cannot publish or read drafts', async () => {
  const ownerDb = testEnv
    .authenticatedContext('owner_uid', { email: OWNER_EMAIL, email_verified: true })
    .firestore(DATABASE_ID);
  await assertSucceeds(
    ownerDb.collection('announcements').doc('pub_1').set(validAnnouncement('owner_uid', { published: true }))
  );
  await assertSucceeds(
    ownerDb.collection('announcements').doc('sched_1').set(
      validAnnouncement('owner_uid', {
        published: false,
        deliveryStatus: 'SCHEDULED',
        scheduledAtMs: Date.now() + 3600000,
      })
    )
  );

  const userDb = testEnv
    .authenticatedContext('listener_1', { email: 'listener1@example.com', email_verified: true })
    .firestore(DATABASE_ID);

  // Allowed: reading published notification and listing published notifications
  await assertSucceeds(userDb.collection('announcements').doc('pub_1').get());
  await assertSucceeds(userDb.collection('announcements').where('published', '==', true).get());

  // Denied: reading unpublished/scheduled draft or listing all announcements without published filter
  await assertFails(userDb.collection('announcements').doc('sched_1').get());
  await assertFails(userDb.collection('announcements').get());

  // Denied: creating, updating, or deleting announcements
  await assertFails(
    userDb.collection('announcements').doc('rogue_1').set(validAnnouncement('listener_1'))
  );
  await assertFails(userDb.collection('announcements').doc('pub_1').update({ title: 'Hacked' }));
  await assertFails(userDb.collection('announcements').doc('pub_1').delete());
});

test('Announcement schema rejects invalid category, non-https URLs, shadow fields, and future timestamps', async () => {
  const ownerDb = testEnv
    .authenticatedContext('owner_uid', { email: OWNER_EMAIL, email_verified: true })
    .firestore(DATABASE_ID);

  // Invalid category
  await assertFails(
    ownerDb.collection('announcements').doc('bad_cat').set(
      validAnnouncement('owner_uid', { category: 'SPAM_PROMO' })
    )
  );

  // Dangerous javascript: or http:// URL
  await assertFails(
    ownerDb.collection('announcements').doc('bad_url').set(
      validAnnouncement('owner_uid', { updateUrl: 'javascript:alert(1)' })
    )
  );
  await assertFails(
    ownerDb.collection('announcements').doc('bad_img').set(
      validAnnouncement('owner_uid', { imageUrl: 'http://insecure.example.com/a.png' })
    )
  );

  // Shadow extra field
  await assertFails(
    ownerDb.collection('announcements').doc('shadow_field').set(
      validAnnouncement('owner_uid', { injected: true })
    )
  );

  // Future timestamp forgery
  await assertFails(
    ownerDb.collection('announcements').doc('future_ts').set(
      validAnnouncement('owner_uid', { createdAt: new Date(Date.now() + 600000) })
    )
  );
});

test('Users can register and update their own FCM device tokens but cannot access another user tokens', async () => {
  const aliceDb = testEnv
    .authenticatedContext('alice_uid', { email: 'alice@example.com', email_verified: true })
    .firestore(DATABASE_ID);
  const bobDb = testEnv
    .authenticatedContext('bob_uid', { email: 'bob@example.com', email_verified: true })
    .firestore(DATABASE_ID);

  const aliceTokenRef = aliceDb
    .collection('users')
    .doc('alice_uid')
    .collection('fcmTokens')
    .doc('device_pixel_9_001');

  await assertSucceeds(aliceTokenRef.set(validDeviceToken('alice_uid')));
  await assertSucceeds(aliceTokenRef.get());
  await assertSucceeds(
    aliceTokenRef.update({
      token: 'fcm_refreshed_token_9876543210fedcba',
      notificationsEnabled: false,
      subscribedTopic: '',
      updatedAt: new Date(),
    })
  );

  // Cross-user isolation: Bob cannot read, list, write, or delete Alice's tokens
  const bobRefToAlice = bobDb
    .collection('users')
    .doc('alice_uid')
    .collection('fcmTokens')
    .doc('device_pixel_9_001');

  await assertFails(bobRefToAlice.get());
  await assertFails(bobDb.collection('users').doc('alice_uid').collection('fcmTokens').get());
  await assertFails(bobRefToAlice.set(validDeviceToken('alice_uid')));
  await assertFails(bobRefToAlice.delete());

  // User cannot forge another userId inside their own path
  await assertFails(
    aliceDb
      .collection('users')
      .doc('alice_uid')
      .collection('fcmTokens')
      .doc('forged_dev')
      .set(validDeviceToken('bob_uid'))
  );

  // Alice can delete her own token
  await assertSucceeds(aliceTokenRef.delete());
});

function validPlayContent(authorUid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    title: 'ICF Music Official Premiere Video',
    description: 'Watch the official premiere exclusively on ICF Music Play.',
    contentType: 'MUSIC_VIDEO',
    category: 'MUSIC_VIDEOS',
    streamUrl: 'https://cdn.icfmusic.app/streams/premiere.mp4',
    thumbnailUrl: 'https://cdn.icfmusic.app/thumbs/premiere.jpg',
    durationSec: 245,
    featured: true,
    trending: true,
    likesEnabled: true,
    likeCount: 0,
    viewCount: 0,
    published: true,
    authorUid,
    authorEmail: OWNER_EMAIL,
    createdAt: now,
    updatedAt: now,
    publishedAtMs: Date.now(),
    ...overrides,
  };
}

test('Play CMS: Unauthenticated users cannot read or write playContent', async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(unauthDb.collection('playContent').doc('vid_1').get());
  await assertFails(unauthDb.collection('playContent').where('published', '==', true).get());
  await assertFails(unauthDb.collection('playContent').doc('vid_1').set(validPlayContent('anon')));
});

test('Play CMS: Verified owner can create draft, publish, edit, unpublish, and delete content', async () => {
  const ownerDb = testEnv
    .authenticatedContext('owner_uid', { email: OWNER_EMAIL, email_verified: true })
    .firestore(DATABASE_ID);

  const docRef = ownerDb.collection('playContent').doc('video_001');
  // Save as private draft
  await assertSucceeds(docRef.set(validPlayContent('owner_uid', { published: false, publishedAtMs: 0 })));
  await assertSucceeds(docRef.get());
  await assertSucceeds(ownerDb.collection('playContent').get());

  // Publish globally & edit metadata
  await assertSucceeds(
    docRef.update({
      title: 'ICF Music Official Premiere (HD)',
      published: true,
      publishedAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unpublish back to private draft
  await assertSucceeds(
    docRef.update({
      published: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Delete content
  await assertSucceeds(docRef.delete());
});

test('Play CMS: Normal users can read published content and like it, but NEVER upload, edit, delete, or view drafts', async () => {
  const ownerDb = testEnv
    .authenticatedContext('owner_uid', { email: OWNER_EMAIL, email_verified: true })
    .firestore(DATABASE_ID);

  await assertSucceeds(
    ownerDb.collection('playContent').doc('pub_vid').set(validPlayContent('owner_uid', { published: true }))
  );
  await assertSucceeds(
    ownerDb.collection('playContent').doc('draft_vid').set(validPlayContent('owner_uid', { published: false }))
  );

  const userDb = testEnv
    .authenticatedContext('normal_user_1', { email: 'user1@example.com', email_verified: true })
    .firestore(DATABASE_ID);

  // Allowed: read published content & list published content
  await assertSucceeds(userDb.collection('playContent').doc('pub_vid').get());
  await assertSucceeds(userDb.collection('playContent').where('published', '==', true).get());

  // Denied: read draft OR list all without published==true filter
  await assertFails(userDb.collection('playContent').doc('draft_vid').get());
  await assertFails(userDb.collection('playContent').get());

  // Denied: normal user uploading, editing title/published, or deleting owner content
  await assertFails(userDb.collection('playContent').doc('user_upload').set(validPlayContent('normal_user_1')));
  await assertFails(userDb.collection('playContent').doc('pub_vid').update({ title: 'Hijacked Title' }));
  await assertFails(userDb.collection('playContent').doc('pub_vid').update({ published: false }));
  await assertFails(userDb.collection('playContent').doc('pub_vid').delete());

  // Allowed: normal user creates own like receipt & increments likeCount by 1
  const likeRef = userDb.collection('playContent').doc('pub_vid').collection('likes').doc('normal_user_1');
  await assertSucceeds(likeRef.set({ userId: 'normal_user_1', createdAt: new Date(Date.now() - 500) }));
  await assertSucceeds(userDb.collection('playContent').doc('pub_vid').update({ likeCount: 1 }));

  // Denied: tampering with likeCount by +10 or liking a private draft or forging another user's like
  await assertFails(userDb.collection('playContent').doc('pub_vid').update({ likeCount: 11 }));
  await assertFails(
    userDb
      .collection('playContent')
      .doc('draft_vid')
      .collection('likes')
      .doc('normal_user_1')
      .set({ userId: 'normal_user_1', createdAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    userDb
      .collection('playContent')
      .doc('pub_vid')
      .collection('likes')
      .doc('other_user')
      .set({ userId: 'other_user', createdAt: new Date(Date.now() - 500) })
  );
});

test('Play CMS: Rejects unverified spoofed owner email, non-HTTPS media URLs, and shadow fields', async () => {
  const spoofDb = testEnv
    .authenticatedContext('spoof_uid', { email: OWNER_EMAIL, email_verified: false })
    .firestore(DATABASE_ID);
  await assertFails(spoofDb.collection('playContent').doc('spoof_vid').set(validPlayContent('spoof_uid')));

  const ownerDb = testEnv
    .authenticatedContext('owner_uid', { email: OWNER_EMAIL, email_verified: true })
    .firestore(DATABASE_ID);
  await assertFails(
    ownerDb.collection('playContent').doc('bad_stream').set(
      validPlayContent('owner_uid', { streamUrl: 'javascript:alert(1)' })
    )
  );
  await assertFails(
    ownerDb.collection('playContent').doc('bad_thumb').set(
      validPlayContent('owner_uid', { thumbnailUrl: 'http://insecure.example.com/t.jpg' })
    )
  );
  await assertFails(
    ownerDb.collection('playContent').doc('shadow').set(
      validPlayContent('owner_uid', { extraAdminField: true })
    )
  );
});

function validUserProfile(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    uid,
    fullName: 'Ranjit Listener',
    username: 'ranjit_music',
    email: 'listener@example.com',
    googleAccountId: 'google_sub_1092837465',
    photoUrl: 'https://lh3.googleusercontent.com/a/avatar123',
    customPhotoUrl: '',
    city: 'Mumbai',
    dobEpochMs: 895104000000,
    accountType: 'GOOGLE',
    role: 'NORMAL_USER',
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test('User Profiles: Unauthenticated users cannot read or write /users/{uid}', async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(unauthDb.collection('users').doc('alice_uid').get());
  await assertFails(unauthDb.collection('users').get());
  await assertFails(unauthDb.collection('users').doc('alice_uid').set(validUserProfile('alice_uid')));
});

test('User Profiles: Normal user owns private profile (DOB/email/city), cannot escalate to OWNER, and cannot view others', async () => {
  const aliceDb = testEnv
    .authenticatedContext('alice_uid', { email: 'alice@example.com', email_verified: true })
    .firestore(DATABASE_ID);
  const bobDb = testEnv
    .authenticatedContext('bob_uid', { email: 'bob@example.com', email_verified: true })
    .firestore(DATABASE_ID);

  // Denied: Normal user attempting to self-assign OWNER role on creation
  await assertFails(
    aliceDb.collection('users').doc('alice_uid').set(
      validUserProfile('alice_uid', { email: 'alice@example.com', role: 'OWNER' })
    )
  );

  // Allowed: Normal user creating & reading their own NORMAL_USER profile
  const aliceRef = aliceDb.collection('users').doc('alice_uid');
  await assertSucceeds(
    aliceRef.set(validUserProfile('alice_uid', { email: 'alice@example.com', role: 'NORMAL_USER' }))
  );
  await assertSucceeds(aliceRef.get());

  // Allowed: Normal user updating their own display name, city, and photo URL
  await assertSucceeds(
    aliceRef.update({
      fullName: 'Alice Updated',
      city: 'Delhi',
      photoUrl: 'https://lh3.googleusercontent.com/a/updated_avatar',
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Denied: Normal user attempting to escalate role to OWNER on update
  await assertFails(
    aliceRef.update({
      role: 'OWNER',
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Denied: Cross-user PII isolation — Bob cannot read, list, update, or delete Alice's private profile
  await assertFails(bobDb.collection('users').doc('alice_uid').get());
  await assertFails(bobDb.collection('users').get());
  await assertFails(
    bobDb.collection('users').doc('alice_uid').update({ city: 'Hacked' })
  );
  await assertFails(bobDb.collection('users').doc('alice_uid').delete());

  // Allowed: Normal user deleting their own cloud account profile
  await assertSucceeds(aliceRef.delete());
});

test('User Profiles: Verified App Owner can store OWNER role while invalid URLs/usernames/DOB are rejected', async () => {
  const ownerDb = testEnv
    .authenticatedContext('owner_uid', { email: OWNER_EMAIL, email_verified: true })
    .firestore(DATABASE_ID);

  const ownerRef = ownerDb.collection('users').doc('owner_uid');
  await assertSucceeds(
    ownerRef.set(validUserProfile('owner_uid', { email: OWNER_EMAIL, role: 'OWNER' }))
  );
  await assertSucceeds(ownerRef.get());

  // Reject bad username format, out-of-range DOB, and non-HTTPS avatar URL
  await assertFails(
    ownerRef.update({
      username: 'BAD USER NAME!',
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    ownerRef.update({
      dobEpochMs: 99999999999999,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    ownerRef.update({
      photoUrl: 'http://insecure.example.com/pic.png',
      updatedAt: new Date(Date.now() - 200),
    })
  );
});


