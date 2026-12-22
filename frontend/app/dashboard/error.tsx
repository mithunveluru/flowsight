"use client";

import { ErrorState } from "@/components/ui/states";

// Keeps the navigation when a page throws while rendering.
export default function DashboardError({ reset }: { error: Error; reset: () => void }) {
  return (
    <ErrorState
      title="This page hit a problem"
      description="Your data is safe. Try again, or open another page."
      onRetry={reset}
    />
  );
}
