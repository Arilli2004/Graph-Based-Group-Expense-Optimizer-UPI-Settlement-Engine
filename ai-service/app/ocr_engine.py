import io
import shutil
import subprocess
import threading
from typing import List, Optional, Tuple

from PIL import Image
from pypdf import PdfReader

from app.ocr_parser import ParsedReceipt, parse_receipt_lines


class OcrExtractionError(RuntimeError):
    pass


_paddle_ocr = None
_paddle_lock = threading.Lock()
_paddle_warming = False
_paddle_failed = False


def _warm_paddle_background() -> None:
    global _paddle_ocr, _paddle_warming, _paddle_failed
    try:
        from paddleocr import PaddleOCR  # type: ignore

        instance = PaddleOCR(use_angle_cls=True, lang="en", show_log=False)
        with _paddle_lock:
            _paddle_ocr = instance
    except Exception:
        _paddle_failed = True
    finally:
        _paddle_warming = False


def _get_ready_paddle_ocr():
    global _paddle_warming
    with _paddle_lock:
        if _paddle_ocr is not None:
            return _paddle_ocr
        if not _paddle_warming and not _paddle_failed:
            _paddle_warming = True
            t = threading.Thread(target=_warm_paddle_background, daemon=True)
            t.start()
    return None


def _extract_via_tesseract(pil_image: Image.Image) -> Optional[Tuple[List[str], float]]:
    if not shutil.which("tesseract"):
        return None
    buf = io.BytesIO()
    pil_image.save(buf, format="PNG")
    proc = subprocess.run(
        ["tesseract", "stdin", "stdout", "--psm", "6"],
        input=buf.getvalue(),
        capture_output=True,
        timeout=20,
        check=False,
    )
    if proc.returncode != 0:
        return None
    lines = [line.strip() for line in proc.stdout.decode("utf-8", errors="ignore").splitlines() if line.strip()]
    return (lines, 0.78) if lines else None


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
        raise OcrExtractionError("PDF contains no embedded text; scanned PDF requires image upload.")

    # Validate image integrity via Pillow before passing to OCR
    try:
        img = Image.open(io.BytesIO(file_bytes))
        img.verify()
    except Exception as exc:
        raise OcrExtractionError(f"Corrupted or unsupported image file: {exc}") from exc

    pil_image = Image.open(io.BytesIO(file_bytes)).convert("RGB")

    paddle_err: Optional[Exception] = None
    ocr = _get_ready_paddle_ocr()
    if ocr is not None:
        try:
            import numpy as np  # type: ignore

            raw = ocr.ocr(np.array(pil_image), cls=True)
            lines = []
            confidences: List[float] = []
            if raw and raw[0]:
                for entry in raw[0]:
                    text, score = entry[1]
                    if text and text.strip():
                        lines.append(text.strip())
                        confidences.append(float(score))
            if lines:
                return lines, sum(confidences) / len(confidences)
        except Exception as exc:
            paddle_err = exc

    tess = _extract_via_tesseract(pil_image)
    if tess is not None:
        return tess

    if paddle_err is not None:
        raise OcrExtractionError(f"OCR extraction failed: {paddle_err}") from paddle_err
    return [], 0.0


def scan_receipt_bytes(file_bytes: bytes, content_type: str) -> ParsedReceipt:
    lines, confidence = extract_text_from_bytes(file_bytes, content_type)
    return parse_receipt_lines(lines, confidence)
