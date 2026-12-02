import { useOutletContext } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { AppOutletContext } from "../components/layout/AppShell";
import { aiApi } from "../api/endpoints";
import { useToast } from "../context/ToastContext";
import { ReceiptUploader } from "../components/expenses/ReceiptUploader";
import { ReceiptScanner } from "../components/ai/ReceiptScanner";
import { EmptyState, SpinnerBanner } from "../components/common/StateViews";

export function ReceiptScannerPage() {
  const { groups, activeGroupId } = useOutletContext<AppOutletContext>();
  const { pushToast } = useToast();
  const queryClient = useQueryClient();

  const activeGroup = groups.find((g) => g.id === activeGroupId) ?? null;

  const { data: receipts = [], isLoading } = useQuery({
    queryKey: ["receipts", activeGroupId],
    queryFn: () => aiApi.listGroupReceipts(activeGroupId!),
    enabled: Boolean(activeGroupId),
  });

  const scanMutation = useMutation({
    mutationFn: (file: File) => aiApi.scanReceipt(activeGroupId!, file),
    onSuccess: (res) => {
      pushToast(
        res.status === "FAILED"
          ? "OCR extraction fell back to manual review."
          : `Scanned "${res.originalFilename}" successfully.`
      );
      void queryClient.invalidateQueries({ queryKey: ["receipts", activeGroupId] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const approveMutation = useMutation({
    mutationFn: ({ receiptId, payload }: { receiptId: number; payload: Parameters<typeof aiApi.approveReceipt>[1] }) =>
      aiApi.approveReceipt(receiptId, payload),
    onSuccess: () => {
      pushToast("Receipt approved and expense recorded.");
      void queryClient.invalidateQueries({ queryKey: ["receipts", activeGroupId] });
      void queryClient.invalidateQueries({ queryKey: ["expenses", activeGroupId] });
      void queryClient.invalidateQueries({ queryKey: ["optimization", activeGroupId] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  if (!activeGroup) {
    return <EmptyState title="Select a Group" description="Select a group to scan and approve receipts." />;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-ink">AI Receipt Scanner (PaddleOCR)</h1>
        <p className="text-xs text-muted">
          Upload an image or PDF receipt, verify extracted totals, and approve explicitly before saving an expense.
        </p>
      </div>

      <ReceiptUploader
        uploading={scanMutation.isPending}
        onUpload={async (file) => {
          await scanMutation.mutateAsync(file);
        }}
      />

      {isLoading ? (
        <SpinnerBanner label="Loading scanned receipts..." />
      ) : receipts.length === 0 ? (
        <EmptyState
          title="No Scanned Receipts Yet"
          description="Upload a receipt above to extract merchant, date, line items, and totals."
        />
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          {receipts.map((r) => (
            <ReceiptScanner
              key={r.id}
              receipt={r}
              members={activeGroup.members}
              approving={approveMutation.isPending}
              onApprove={async (payload) => {
                await approveMutation.mutateAsync({ receiptId: r.id, payload });
              }}
            />
          ))}
        </div>
      )}
    </div>
  );
}
