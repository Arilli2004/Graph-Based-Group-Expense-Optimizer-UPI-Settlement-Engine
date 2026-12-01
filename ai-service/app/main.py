from typing import Any, Dict, List, Optional

from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from pydantic import BaseModel

from app.config import settings
from app.llm_assistant import generate_assistant_reply
from app.ocr_engine import OcrExtractionError, scan_receipt_bytes

app = FastAPI(title="SplitGraph V2 AI Microservice", version="2.0.0")

ALLOWED_MIME_TYPES = {"image/png", "image/jpeg", "image/jpg", "image/webp", "application/pdf"}


def verify_internal_token(x_internal_token: Optional[str]) -> None:
    if x_internal_token != settings.internal_token:
        raise HTTPException(status_code=401, detail="Invalid internal service token")


class AssistantRequest(BaseModel):
    question: str
    group_name: str
    verified_context: Dict[str, Any]


@app.get("/health")
def health() -> Dict[str, str]:
    return {"status": "ok", "service": "splitgraph-ai"}


@app.post("/ocr/scan")
async def ocr_scan(
    file: UploadFile = File(...),
    content_type: Optional[str] = Form(default=None),
    x_internal_token: Optional[str] = Header(default=None),
) -> Dict[str, Any]:
    verify_internal_token(x_internal_token)
    effective_ct = (content_type or file.content_type or "").lower()
    if effective_ct not in ALLOWED_MIME_TYPES:
        raise HTTPException(status_code=400, detail=f"Unsupported file type: {effective_ct}")

    data = await file.read()
    if not data:
        raise HTTPException(status_code=400, detail="Uploaded file is empty")
    if len(data) > settings.max_upload_bytes:
        raise HTTPException(status_code=413, detail="Uploaded file exceeds 10 MB limit")

    try:
        parsed = scan_receipt_bytes(data, effective_ct)
    except OcrExtractionError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc

    return {
        "merchant_name": parsed.merchant_name,
        "purchase_date": parsed.purchase_date,
        "subtotal_paise": parsed.subtotal_paise,
        "tax_paise": parsed.tax_paise,
        "total_paise": parsed.total_paise,
        "ocr_confidence": parsed.ocr_confidence,
        "raw_text": parsed.raw_text,
        "warnings": parsed.warnings,
        "items": [
            {
                "name": item.name,
                "quantity": item.quantity,
                "unit_price_paise": item.unit_price_paise,
                "line_total_paise": item.line_total_paise,
            }
            for item in parsed.items
        ],
    }


@app.post("/assistant/chat")
async def assistant_chat(
    request: AssistantRequest,
    x_internal_token: Optional[str] = Header(default=None),
) -> Dict[str, Any]:
    verify_internal_token(x_internal_token)
    answer, provider_mode = await generate_assistant_reply(
        request.question, request.group_name, request.verified_context
    )
    return {
        "answer": answer,
        "provider_mode": provider_mode,
    }
