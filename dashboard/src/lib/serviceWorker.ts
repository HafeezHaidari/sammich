/**
 * Lets the browser store the files of the dashboard, so that it opens without a connection. Never call it on /connect.
 * Without HTTPS or in a private window, some browsers have no service workers, and then everything works as without.
 */
export async function registerServiceWorker(): Promise<void> {
  try {
    await navigator.serviceWorker.register("/sw.js");
  } catch {
    // The next visit tries again.
  }
}
