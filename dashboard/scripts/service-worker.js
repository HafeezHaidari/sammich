/* global VERSION, FILES */
/*
 * The service worker of the dashboard, see "Installation and offline use" in docs/ARCHITECTURE.md. After "next build",
 * make-service-worker.mjs puts the two constants before this text and writes both to out/sw.js.
 */

const CACHE_PREFIX = "sammich-";
const CACHE = CACHE_PREFIX + VERSION;

/** Next.js puts a hash into the names of all files in this folder, so they never change. */
const HASHED = "/_next/static/";

/** How long the server may take before the stored page is used. */
const TIMEOUT_MS = 5000;

/** Without /connect, the 404 page, the API and everything else, which are never answered here. */
const paths = new Set(FILES.map(([path]) => path));

self.addEventListener("install", (event) => event.waitUntil(storeFiles()));
self.addEventListener("activate", (event) => event.waitUntil(removeOtherVersions()));

self.addEventListener("fetch", (event) => {
  const { request } = event;
  const { origin, pathname } = new URL(request.url);
  if (request.method !== "GET" || origin !== self.location.origin || !paths.has(pathname)) {
    return;
  }
  event.respondWith(pathname.startsWith(HASHED) ? storedFirst(request, pathname) : serverFirst(request, pathname));
});

/**
 * "addAll" stores either all files or none. The browser refuses a file whose content does not have the hash, so none can
 * be from another version, for example during an update of the server.
 */
async function storeFiles() {
  try {
    const cache = await caches.open(CACHE);
    await cache.addAll(
      FILES.map(
        ([path, integrity]) =>
          new Request(path, { integrity, cache: path.startsWith(HASHED) ? "default" : "no-cache" }),
      ),
    );
  } catch (error) {
    await caches.delete(CACHE);
    throw error;
  }
  // Open pages have already loaded their files, and new ones come from the server first.
  await self.skipWaiting();
}

async function removeOtherVersions() {
  const names = await caches.keys();
  await Promise.all(
    names.filter((name) => name.startsWith(CACHE_PREFIX) && name !== CACHE).map((name) => caches.delete(name)),
  );
}

async function storedFirst(request, path) {
  return (await stored(path)) ?? fetch(request);
}

async function serverFirst(request, path) {
  const answer = fetch(request);
  // It may still fail when nobody waits for it any more.
  answer.catch(() => {});
  let timer;
  const timeout = new Promise((resolve) => {
    timer = setTimeout(resolve, TIMEOUT_MS);
  });
  try {
    const response = await Promise.race([answer, timeout]);
    if (response && response.status < 500) {
      return response;
    }
  } catch {
    // There is no connection.
  } finally {
    clearTimeout(timer);
  }
  return (await stored(path)) ?? answer;
}

/** By the path alone, because the parameters of an address are only for the page. Never from another version. */
async function stored(path) {
  try {
    return await (await caches.open(CACHE)).match(path);
  } catch {
    return undefined;
  }
}
