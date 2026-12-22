"use client";

import Link from "next/link";
import { ErrorState } from "@/components/ui/states";

export default function AppError({ reset }: { error: Error; reset: () => void }) {
  return (
    <main className="mx-auto max-w-xl px-4 py-sp-page">
      <ErrorState title="This page hit a problem" description="Your data is safe." onRetry={reset} />
      <Link href="/" className="mt-sp-wide inline-block text-sm text-primary underline">
        Back to home
      </Link>
    </main>
  );
}
