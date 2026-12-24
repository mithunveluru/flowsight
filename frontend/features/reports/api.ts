import { api } from "@/lib/api";
import type {
  GenerateReportRequest,
  MonthlyReport,
  ReportJob,
  ReportJobPage,
  TaxSummary,
} from "./types";

// Saves a protected file, under the server's suggested name when it sends one.
async function saveFile(path: string, fallbackName: string): Promise<void> {
  const { blob, filename } = await api.download(path);
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = filename ?? fallbackName;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  URL.revokeObjectURL(url);
}

export const reportsApi = {
  // triggers a browser download of the transactions CSV
  downloadCsv: (from: string, to: string, category?: string): Promise<void> => {
    const params = new URLSearchParams({ from, to });
    if (category) params.set("category", category);
    return saveFile(`/api/v1/reports/transactions.csv?${params.toString()}`, `flowsight-transactions-${from}-${to}.csv`);
  },

  getMonthlyReport: (from: string, to: string) =>
    api.get<MonthlyReport>(
      `/api/v1/reports/monthly?from=${from}&to=${to}`,
      { auth: true }
    ),

  getTaxSummary: () =>
    api.get<TaxSummary>("/api/v1/reports/tax-summary", { auth: true }),

  createIntelligenceReport: (req: GenerateReportRequest) =>
    api.post<ReportJob>("/api/v1/intelligence-reports", req, { auth: true }),

  getReportJob: (id: string) =>
    api.get<ReportJob>(`/api/v1/intelligence-reports/${id}`, { auth: true }),

  listReportJobs: (page = 0, size = 25) =>
    api.get<ReportJobPage>(
      `/api/v1/intelligence-reports?page=${page}&size=${size}`,
      { auth: true }
    ),

  deleteReportJob: (id: string) =>
    api.delete<void>(`/api/v1/intelligence-reports/${id}`, { auth: true }),

  // streams the generated PDF and triggers a browser download
  downloadIntelligenceReport: (id: string, suggestedFilename: string): Promise<void> =>
    saveFile(`/api/v1/intelligence-reports/${id}/download`, suggestedFilename),
};
