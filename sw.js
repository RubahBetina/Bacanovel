self.addEventListener("install", () => {
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const data = (event.notification && event.notification.data) || {};
  const novelId = data.novelId ? String(data.novelId) : "";
  const chapterId = data.chapterId ? String(data.chapterId) : "";

  const params = new URLSearchParams();
  if (novelId) params.set("openNovel", novelId);
  if (chapterId) params.set("openChapter", chapterId);
  const query = params.toString();
  const targetUrl = query ? `/?${query}` : "/";

  event.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((clientList) => {
      for (const client of clientList) {
        if ("focus" in client) {
          client.postMessage({
            type: "OPEN_NOVEL_UPDATE",
            novelId,
            chapterId
          });
          return client.focus();
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
      return undefined;
    })
  );
});
