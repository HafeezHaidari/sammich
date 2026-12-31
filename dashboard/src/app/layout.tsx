import { readFileSync } from "node:fs";
import path from "node:path";
import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { fontVariables } from "./fonts";
import "./globals.css";

/** Next.js adds icon.svg and, for iOS, apple-icon.png by the names of the files. */
export const metadata: Metadata = {
  title: "Sammich",
  description: "Nutrition tracker",
  robots: { index: false, follow: false },
  manifest: "/manifest.json",
};

/** The colour of the page in the light and the dark mode. Read during the build, so that globals.css stays its only place. */
function pageColors(): [string, string] {
  const css = readFileSync(path.join(process.cwd(), "src/app/globals.css"), "utf8");
  const [light, dark, ...others] = [...css.matchAll(/--page: ([^;]+);/g)].map((match) => match[1]);
  if (light === undefined || dark === undefined || others.length > 0) {
    throw new Error("globals.css must have --page once for each mode");
  }
  return [light, dark];
}

const [light, dark] = pageColors();

export const viewport: Viewport = {
  colorScheme: "light dark",
  // The page also uses the area around the notch and the home indicator, and keeps its content out of them.
  viewportFit: "cover",
  // For the bar of the browser or of the installed app.
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: light },
    { media: "(prefers-color-scheme: dark)", color: dark },
  ],
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" className={fontVariables}>
      <body>{children}</body>
    </html>
  );
}
