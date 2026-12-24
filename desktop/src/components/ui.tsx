import { Loader2 } from "lucide-react";
import { Field } from "@/components/ui/field";
import { Input } from "@/components/ui/input";
import { cn } from "~/lib/utils";

export function Spinner({ className }: { className?: string }) {
  return <Loader2 className={cn("h-4 w-4 animate-spin text-muted-foreground", className)} />;
}

// Shown over the last loaded data when a refresh fails.
export function StaleNotice() {
  return (
    <p role="status" className="bg-caution-soft px-4 py-2 text-xs text-caution">
      Could not refresh. Showing the last update.
    </p>
  );
}

export function TextField({
  label,
  className,
  inputRef,
  ...props
}: React.InputHTMLAttributes<HTMLInputElement> & { label: string; inputRef?: React.RefObject<HTMLInputElement | null> }) {
  return (
    <Field label={label}>
      <Input ref={inputRef} className={cn("no-drag", className)} {...props} />
    </Field>
  );
}
