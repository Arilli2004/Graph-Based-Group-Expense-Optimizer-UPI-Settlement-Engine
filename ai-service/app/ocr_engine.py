import io
from typing import List, Tuple

from PIL import Image
from pypdf import PdfReader

from app.ocr_parser import ParsedReceipt, parse_receipt_lines


class OcrExtractionError(RuntimeError):
    pass


def extract_text_from_bytes(file_bytes: bytes, content_type: str) -> Tuple[List[str], float]:
    ct = (content_type or "").lower()
    if ct == "application/pdf":
        reader = PdfReader(io.BytesIO(file_bytes))
        lines: List[str] = []
        for page in reader.pages[:5]:
            text = page.extract_text() or ""
            lines.extend(text.splitlines())
        if any(line.strip() for line in lines):
            return lines, 0.92
        raise OcrExtractionError("PDF contains no embedded text; scanned PDF requires PaddleOCR image rendering.")

    # Validate image integrity via Pillow before passing to OCR
    try:
        img = Image.open(io.BytesIO(file_bytes))
        img.verify()
    except Exception as exc:
        raise OcrExtractionError(f"Corrupted or unsupported image file: {exc}") from exc

    try:
        from paddleocr import PaddleOCR  # type: ignore
        import numpy as np  # type: ignore
    except ImportError as exc:
        raise OcrExtractionError(
            "PaddleOCR runtime is not installed in this Python environment. "
            "Run via Docker Compose or install requirements-ocr.txt."
        ) from exc

    pil_image = Image.open(io.BytesIO(file_bytes)).convert("RGB")
    ocr = PaddleOCR(use_angle_cls=True, lang="en", show_log=False)
    raw = ocr.ocr(np.array(pil_image), cls=True)

    lines: List[str] = []
    confidences: List[float] = []
    if raw and raw[0]:
        for entry in raw[0]:
            text, score = entry[1]
            if text and text.strip():
                lines.append(text.strip())
                confidences.append(float(score))

    avg_conf = sum(confidences) / len(confidences) if confidences else 0.0
    return lines, avg_conf


def scan_receipt_bytes(file_bytes: bytes, content_type: str) -> ParsedReceipt:
    lines, confidence = extract_text_from_bytes(file_bytes, content_type)
    return parse_receipt_lines(lines, confidence)
