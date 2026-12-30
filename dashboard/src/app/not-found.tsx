import type { Metadata } from "next";
import { Brand } from "@/components/Brand";

export const metadata: Metadata = { title: "Page not found – Sammich" };

export default function NotFound() {
  return (
    <main className="narrow">
      <Brand />
      <div className="card">
        <h1>Page not found</h1>
        <p>There is nothing at this address.</p>
        <p>
          {/* A normal link, because the page is also shown for addresses the router does not know. */}
          {/* eslint-disable-next-line @next/next/no-html-link-for-pages */}
          <a className="button" href="/">
            Go to today
          </a>
        </p>
      </div>
    </main>
  );
}
