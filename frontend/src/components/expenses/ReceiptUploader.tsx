import { Upload } from "lucide-react";
import { useState } from "react";

export function ReceiptUploader({
  uploading,
  onUpload,
}: {
  uploading: boolean;
  onUpload: (file: File) => Promise<void>;
}) {
  const [selectedFile, setSelectedFile] = useState<File | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedFile) return;
    await onUpload(selectedFile);
    setSelectedFile(null);
  };

  return (
    <form onSubmit={handleSubmit} className="bg-card border border-line rounded-xl p-5 space-y-3">
      <div className="flex items-center gap-2">
        <Upload className="w-4 h-4 text-indigo-400" />
        <h3 className="text-sm font-semibold text-ink">Upload Receipt for PaddleOCR</h3>
      </div>
      <p className="text-xs text-muted">Supports PNG, JPG, WEBP, or PDF up to 10 MB.</p>
      <input
        type="file"
        aria-label="Upload receipt image or PDF"
        accept="image/png,image/jpeg,image/webp,application/pdf"
        onChange={(e) => setSelectedFile(e.target.files?.[0] ?? null)}
        className="block w-full text-xs text-muted file:mr-3 file:py-2 file:px-3 file:rounded-lg file:border-0 file:text-xs file:font-semibold file:bg-indigo-600 file:text-white hover:file:bg-indigo-500"
      />
      <button
        type="submit"
        disabled={!selectedFile || uploading}
        className="w-full py-2 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50"
      >
        {uploading ? "Scanning Receipt..." : "Scan Receipt via AI OCR"}
      </button>
    </form>
  );
}
