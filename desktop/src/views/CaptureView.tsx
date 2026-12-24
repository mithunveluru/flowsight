import { useEffect, useRef, useState } from "react";
import { readImage } from "@tauri-apps/plugin-clipboard-manager";
import {
  PlusCircle,
  Receipt as ReceiptIcon,
  UploadCloud,
  Clipboard,
  Loader2,
  CheckCircle2,
} from "lucide-react";
import { TabPanel, Tabs } from "@/components/ui/tabs";
import { Button } from "@/components/ui/button";
import { Field, FieldControl } from "@/components/ui/field";
import { ConfidenceBadge } from "@/components/ui/signals";
import {
  CATEGORY_OPTIONS,
  type TransactionCategory,
} from "@/features/transactions/types";
import type { Receipt } from "@/features/receipts/types";
import { DEFAULT_CURRENCY, normalizeCurrency } from "@/features/transactions/currency";
import { cn } from "~/lib/utils";
import { useDensity } from "~/lib/density";
import { ApiError } from "~/lib/api";
import { transactionApi } from "~/api/transactions";
import { receiptApi } from "~/api/receipts";
import { bumpRefresh } from "~/lib/refresh";
import { toast } from "~/components/Toaster";
import { TextField } from "~/components/ui";
import { formatINR, todayISO } from "~/lib/format";

export type CaptureTab = "transaction" | "receipt";

const TABS = [
  { value: "transaction" as const, label: <TabLabel icon={<PlusCircle className="h-4 w-4" />}>Transaction</TabLabel> },
  { value: "receipt" as const, label: <TabLabel icon={<ReceiptIcon className="h-4 w-4" />}>Receipt</TabLabel> },
];

export function CaptureView({
  active,
  tab,
  onTabChange,
}: {
  active: boolean;
  tab: CaptureTab;
  onTabChange: (tab: CaptureTab) => void;
}) {
  const density = useDensity();
  return (
    <div
      className={cn(
        "flex h-full flex-col px-4 pb-4",
        density === "large" && "mx-auto w-full max-w-xl"
      )}
    >
      <Tabs items={TABS} value={tab} onValueChange={onTabChange} label="Add" idPrefix="capture" dense className="mb-4 shrink-0 border-b border-border" />
      <TabPanel idPrefix="capture" value="transaction" active={tab === "transaction"} keepMounted className="flex-1">
        <QuickTxnForm active={active && tab === "transaction"} />
      </TabPanel>
      <TabPanel idPrefix="capture" value="receipt" active={tab === "receipt"} keepMounted className="flex-1">
        <ReceiptCapture active={active && tab === "receipt"} />
      </TabPanel>
    </div>
  );
}

function TabLabel({ icon, children }: { icon: React.ReactNode; children: React.ReactNode }) {
  return (
    <span className="inline-flex items-center gap-1.5">
      {icon}
      {children}
    </span>
  );
}

// Quick transaction

function CategorySelect({
  value,
  onChange,
}: {
  value: string;
  onChange: (v: TransactionCategory | "") => void;
}) {
  return (
    <Field label="Category">
      <FieldControl>
        <select
          className="input-base no-drag"
          value={value}
          onChange={(e) => onChange(e.target.value as TransactionCategory | "")}
        >
          <option value="">Auto-detect</option>
          {CATEGORY_OPTIONS.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label}
            </option>
          ))}
        </select>
      </FieldControl>
    </Field>
  );
}

function QuickTxnForm({ active }: { active: boolean }) {
  const merchantRef = useRef<HTMLInputElement>(null);
  const [merchant, setMerchant] = useState("");
  const [amount, setAmount] = useState("");
  const [category, setCategory] = useState<TransactionCategory | "">("");
  const [notes, setNotes] = useState("");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (active) merchantRef.current?.focus();
  }, [active]);

  const amountNum = Number(amount);
  const valid = merchant.trim().length > 0 && amount.trim().length > 0 && amountNum > 0;

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!valid) return;
    setSaving(true);
    try {
      await transactionApi.create({
        amount: amountNum,
        transactionDate: todayISO(),
        description: merchant.trim(),
        merchant: merchant.trim(),
        type: "DEBIT",
        category: category || undefined,
        notes: notes.trim() || undefined,
      });
      toast.success(`Saved ${formatINR(amountNum)}`);
      setMerchant("");
      setAmount("");
      setCategory("");
      setNotes("");
      bumpRefresh();
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Could not save");
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <TextField
        label="Merchant"
        placeholder="e.g. Blue Tokai Coffee"
        value={merchant}
        onChange={(e) => setMerchant(e.target.value)}
        inputRef={merchantRef}
      />
      <TextField
        label="Amount (₹)"
        type="number"
        inputMode="decimal"
        min="0"
        step="0.01"
        placeholder="0"
        value={amount}
        onChange={(e) => setAmount(e.target.value)}
      />
      <CategorySelect value={category} onChange={setCategory} />
      <TextField
        label="Notes (optional)"
        placeholder="Add a note"
        value={notes}
        onChange={(e) => setNotes(e.target.value)}
      />
      <Button type="submit" disabled={!valid || saving} className="no-drag w-full">
        {saving && <Loader2 className="animate-spin" />}
        Save transaction
      </Button>
    </form>
  );
}

// Receipt OCR capture

type ReceiptStage = "idle" | "uploading" | "processing" | "review" | "blocked";

function ReceiptCapture({ active }: { active: boolean }) {
  const [stage, setStage] = useState<ReceiptStage>("idle");
  const [dragging, setDragging] = useState(false);
  const [receipt, setReceipt] = useState<Receipt | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  // Review form fields (prefilled from OCR extraction).
  const [merchant, setMerchant] = useState("");
  const [amount, setAmount] = useState("");
  const [currency, setCurrency] = useState(DEFAULT_CURRENCY);
  const [date, setDate] = useState(todayISO());
  const [category, setCategory] = useState<TransactionCategory | "">("");
  const [confirming, setConfirming] = useState(false);

  async function pollUntilDone(id: string): Promise<Receipt> {
    for (let i = 0; i < 25; i++) {
      const r = await receiptApi.getById(id);
      if (r.status === "COMPLETED" || r.status === "FAILED") return r;
      await new Promise((res) => setTimeout(res, 1200));
    }
    return receiptApi.getById(id);
  }

  async function handleFile(file: File | Blob, fileName = "receipt.png") {
    setErrorMsg(null);
    setStage("uploading");
    try {
      const uploaded = await receiptApi.upload(file, fileName);
      setStage("processing");
      const done =
        uploaded.status === "COMPLETED" || uploaded.status === "FAILED"
          ? uploaded
          : await pollUntilDone(uploaded.id);
      setReceipt(done);
      if (done.status === "FAILED") {
        setErrorMsg(done.errorMessage || "Could not read this receipt. Enter the details manually.");
      }
      const ex = done.extraction;
      setMerchant(ex?.merchant ?? "");
      setAmount(ex?.amount != null ? String(ex.amount) : "");
      setCurrency(normalizeCurrency(ex?.currency ?? done.currency) ?? DEFAULT_CURRENCY);
      setDate(ex?.date ?? todayISO());
      setCategory("");
      setStage("review");
    } catch (err) {
      if (err instanceof ApiError && err.status === 402) {
        setErrorMsg(err.message || "Receipt quota reached. Increase your limit to scan more.");
        setStage("blocked");
      } else {
        setErrorMsg(err instanceof Error ? err.message : "Upload failed");
        setStage("idle");
      }
    }
  }

  // Paste image from the clipboard via the OS clipboard (screenshots etc.).
  async function pasteFromClipboard() {
    try {
      const img = await readImage();
      const size = await img.size();
      const rgba = await img.rgba();
      const canvas = document.createElement("canvas");
      canvas.width = size.width;
      canvas.height = size.height;
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable");
      ctx.putImageData(new ImageData(new Uint8ClampedArray(rgba), size.width, size.height), 0, 0);
      const blob = await new Promise<Blob | null>((res) => canvas.toBlob(res, "image/png"));
      if (!blob) throw new Error("Empty clipboard image");
      await handleFile(blob, "clipboard.png");
    } catch {
      toast.error("No image found on the clipboard");
    }
  }

  // Also accept a standard web paste (Ctrl/Cmd+V) of an image, but never over a receipt in progress.
  const acceptsPaste = active && stage === "idle";
  useEffect(() => {
    if (!acceptsPaste) return;
    const onPaste = (e: ClipboardEvent) => {
      const item = Array.from(e.clipboardData?.items ?? []).find((i) =>
        i.type.startsWith("image/")
      );
      const file = item?.getAsFile();
      if (file) {
        e.preventDefault();
        void handleFile(file, file.name || "pasted.png");
      }
    };
    window.addEventListener("paste", onPaste);
    return () => window.removeEventListener("paste", onPaste);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [acceptsPaste]);

  function reset() {
    setStage("idle");
    setReceipt(null);
    setErrorMsg(null);
  }

  async function confirm(e: React.FormEvent) {
    e.preventDefault();
    if (!receipt) return;
    const amountNum = Number(amount);
    if (!merchant.trim() || !(amountNum > 0)) {
      toast.error("Merchant and a valid amount are required");
      return;
    }
    setConfirming(true);
    try {
      await receiptApi.confirm(receipt.id, {
        merchant: merchant.trim(),
        amount: amountNum,
        currency,
        date,
        category: category || undefined,
      });
      toast.success("Receipt saved");
      bumpRefresh();
      reset();
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "Could not confirm");
    } finally {
      setConfirming(false);
    }
  }

  if (stage === "uploading" || stage === "processing") {
    return (
      <div className="flex h-full flex-col items-center justify-center gap-3 text-center">
        <Loader2 className="h-6 w-6 animate-spin text-primary" />
        <p className="text-sm font-medium text-ink">
          {stage === "uploading" ? "Uploading receipt…" : "Reading receipt…"}
        </p>
        <p className="text-xs text-ink-meta">Running the OCR pipeline</p>
      </div>
    );
  }

  if (stage === "blocked") {
    return (
      <div className="flex h-full flex-col items-center justify-center gap-3 px-6 text-center">
        <ReceiptIcon className="h-7 w-7 text-warning" />
        <p className="text-sm font-medium text-ink">Receipt quota reached</p>
        <p className="text-xs text-ink-meta">{errorMsg}</p>
        <Button variant="secondary" className="no-drag" onClick={reset}>
          Back
        </Button>
      </div>
    );
  }

  if (stage === "review" && receipt) {
    const conf = receipt.extraction?.confidence;
    const sev = receipt.requiresConfirmation ? "MEDIUM" : "LOW";
    return (
      <form onSubmit={confirm} className="space-y-3">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-1.5">
            <CheckCircle2 className="h-4 w-4 text-positive" />
            <p className="text-sm font-medium text-ink">Review &amp; save</p>
          </div>
          {conf != null && (
            <ConfidenceBadge severity={sev} label={`${Math.round(conf * 100)}% confident`} />
          )}
        </div>
        {errorMsg && (
          <p role="alert" className="rounded-md bg-caution-soft px-3 py-2 text-xs text-caution">
            {errorMsg}
          </p>
        )}
        <TextField label="Merchant" value={merchant} onChange={(e) => setMerchant(e.target.value)} />
        <TextField
          label={`Amount (${currency})`}
          type="number"
          min="0"
          step="0.01"
          value={amount}
          onChange={(e) => setAmount(e.target.value)}
        />
        <TextField label="Date" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        <CategorySelect value={category} onChange={setCategory} />
        <div className="flex gap-2">
          <Button type="button" variant="secondary" onClick={reset} className="no-drag flex-1">
            Discard
          </Button>
          <Button type="submit" disabled={confirming} className="no-drag flex-1">
            {confirming && <Loader2 className="animate-spin" />}
            Save
          </Button>
        </div>
      </form>
    );
  }

  // idle — drop zone
  return (
    <div className="flex h-full flex-col gap-3">
      <button
        type="button"
        onDragOver={(e) => {
          e.preventDefault();
          setDragging(true);
        }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragging(false);
          const file = e.dataTransfer.files?.[0];
          if (file) void handleFile(file, file.name);
        }}
        onClick={() => fileInput.current?.click()}
        className={cn(
          "no-drag flex flex-1 cursor-pointer flex-col items-center justify-center gap-2 rounded-lg border border-dashed px-6 text-center transition-colors duration-fast ease-standard",
          dragging ? "border-primary bg-band-blue" : "border-input bg-chrome hover:bg-band-blue"
        )}
      >
        <UploadCloud className={cn("h-7 w-7", dragging ? "text-primary" : "text-ink-meta")} />
        <span className="text-sm font-medium text-ink">Drop a receipt</span>
        <span className="text-xs text-ink-meta">or click to browse · paste with ⌘/Ctrl+V</span>
      </button>
      {errorMsg && <p role="alert" className="text-center text-xs text-warning">{errorMsg}</p>}
      <Button variant="secondary" onClick={pasteFromClipboard} className="no-drag w-full">
        <Clipboard />
        Paste image from clipboard
      </Button>
      <input
        ref={fileInput}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={(e) => {
          const file = e.target.files?.[0];
          if (file) void handleFile(file, file.name);
          e.target.value = "";
        }}
      />
    </div>
  );
}
