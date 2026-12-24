import type { Metadata, Viewport } from "next";
import { Instrument_Sans, Inter } from "next/font/google";
import { GeistMono } from "geist/font/mono";
import { Providers } from "@/components/providers";
import { THEME_INIT_SCRIPT } from "@/components/ui/theme-core";
import { SITE_URL } from "@/lib/site";
import "./globals.css";

// Variable weight axis (no weight option) so 350 renders as 350, not 300 or 400.
const inter = Inter({ subsets: ["latin", "latin-ext"], variable: "--font-sans", display: "swap" });

const display = Instrument_Sans({ subsets: ["latin", "latin-ext"], variable: "--font-display", display: "swap" });

const description =
  "Import a bank statement or scan a receipt to see what repeats, what leaks, and what a big purchase would do to your savings.";

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: {
    default: "FlowSight",
    template: "%s - FlowSight",
  },
  description,
  openGraph: { type: "website", siteName: "FlowSight", title: "FlowSight", description },
  twitter: { card: "summary_large_image" },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html
      lang="en"
      className={`${inter.variable} ${display.variable} ${GeistMono.variable}`}
      suppressHydrationWarning
    >
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_INIT_SCRIPT }} />
      </head>
      <body className="min-h-screen font-sans antialiased">
        <div aria-hidden="true" className="ambient" />
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
