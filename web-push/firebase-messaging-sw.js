// Firebase Cloud Messaging Web Push Service Worker (for separate HTTPS Web deployment)
// Replace placeholder values with your Firebase Web App config from Firebase Console -> Project Settings -> General.
importScripts("https://www.gstatic.com/firebasejs/11.0.0/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/11.0.0/firebase-messaging-compat.js");

firebase.initializeApp({
  apiKey: "REPLACE_WITH_FIREBASE_WEB_API_KEY",
  authDomain: "gen-lang-client-0141992384.firebaseapp.com",
  projectId: "gen-lang-client-0141992384",
  storageBucket: "gen-lang-client-0141992384.firebasestorage.app",
  messagingSenderId: "351436803252",
  appId: "REPLACE_WITH_FIREBASE_WEB_APP_ID",
});

const messaging = firebase.messaging();

messaging.onBackgroundMessage((payload) => {
  const title = payload.notification?.title || payload.data?.title || "DGGO Task Manager";
  const body =
    payload.notification?.body ||
    payload.data?.body ||
    "You have a new official notification. Click to view.";
  const deepLink = payload.data?.deepLink || "/";

  self.registration.showNotification(title, {
    body,
    data: { deepLink },
    tag: payload.data?.idempotencyKey || undefined,
  });
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const targetUrl = event.notification.data?.deepLink || "/";
  event.waitUntil(
    clients.matchAll({ type: "window", includeUncontrolled: true }).then((windowClients) => {
      for (const client of windowClients) {
        if ("focus" in client) {
          return client.focus();
        }
      }
      if (clients.openWindow) {
        return clients.openWindow(targetUrl);
      }
    })
  );
});
