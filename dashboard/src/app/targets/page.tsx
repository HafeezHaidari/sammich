import type { Metadata } from "next";
import { Dashboard } from "@/components/Dashboard";

export const metadata: Metadata = { title: "Targets – Sammich" };

export default function Page() {
  return (
    <>
      <noscript>
        <p className="notice">Sammich needs JavaScript. Turn it on for this page and reload.</p>
      </noscript>
      <Dashboard page="targets" />
    </>
  );
}
