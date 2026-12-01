import re
from dataclasses import dataclass, field
from decimal import Decimal, InvalidOperation, ROUND_HALF_UP
from typing import List, Optional


@dataclass(frozen=True)
class ParsedReceiptItem:
    name: str
    quantity: float
    unit_price_paise: int
    line_total_paise: int


@dataclass
class ParsedReceipt:
    merchant_name: Optional[str] = None
    purchase_date: Optional[str] = None
    items: List[ParsedReceiptItem] = field(default_factory=list)
    subtotal_paise: Optional[int] = None
    tax_paise: Optional[int] = None
    total_paise: Optional[int] = None
    ocr_confidence: float = 0.0
    raw_text: str = ""
    warnings: List[str] = field(default_factory=list)


DATE_PATTERN = re.compile(
    r"\b(\d{4}[-/]\d{1,2}[-/]\d{1,2}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4})\b"
)
MONEY_END_PATTERN = re.compile(
    r"^(?P<label>.+?)\s+(?:₹|Rs\.?|INR)?\s*(?P<amount>\d[\d,]*\.\d{1,2}|\d[\d,]+)\s*$",
    re.IGNORECASE,
)
QTY_ITEM_PATTERN = re.compile(
    r"^(?P<name>.+?)\s+(?P<qty>\d+(?:\.\d+)?)\s*[xX*]\s*(?:₹|Rs\.?)?\s*(?P<unit>\d[\d,]*(?:\.\d{1,2})?)\s+(?:₹|Rs\.?)?\s*(?P<total>\d[\d,]*(?:\.\d{1,2})?)\s*$"
)


def to_paise(amount_str: str) -> Optional[int]:
    cleaned = amount_str.replace(",", "").strip()
    try:
        dec = Decimal(cleaned)
        if dec < 0:
            return None
        return int((dec * 100).quantize(Decimal("1"), rounding=ROUND_HALF_UP))
    except (InvalidOperation, ValueError):
        return None


def parse_receipt_lines(lines: List[str], confidence: float) -> ParsedReceipt:
    cleaned_lines = [line.strip() for line in lines if line and line.strip()]
    result = ParsedReceipt(
        ocr_confidence=round(confidence, 4),
        raw_text="\n".join(cleaned_lines),
    )

    if not cleaned_lines:
        result.warnings.append("No readable text detected in receipt.")
        return result

    for line in cleaned_lines[:4]:
        if not any(kw in line.lower() for kw in ("invoice", "receipt", "gstin", "tax", "bill no")):
            result.merchant_name = line[:180]
            break

    for line in cleaned_lines:
        date_match = DATE_PATTERN.search(line)
        if date_match and not result.purchase_date:
            result.purchase_date = date_match.group(1)

        lower = line.lower()
        qty_match = QTY_ITEM_PATTERN.match(line)
        if qty_match and not any(k in lower for k in ("subtotal", "sub total", "tax", "gst", "total")):
            unit_p = to_paise(qty_match.group("unit")) or 0
            total_p = to_paise(qty_match.group("total")) or 0
            qty_val = float(qty_match.group("qty"))
            if total_p > 0:
                result.items.append(
                    ParsedReceiptItem(
                        name=qty_match.group("name").strip()[:180],
                        quantity=qty_val,
                        unit_price_paise=unit_p,
                        line_total_paise=total_p,
                    )
                )
            continue

        money_match = MONEY_END_PATTERN.match(line)
        if not money_match:
            continue

        label = money_match.group("label").strip()
        label_lower = label.lower()
        amount_paise = to_paise(money_match.group("amount"))
        if amount_paise is None:
            continue

        if any(k in label_lower for k in ("grand total", "net total", "amount payable", "total payable")) or label_lower == "total":
            result.total_paise = amount_paise
        elif any(k in label_lower for k in ("sub total", "subtotal", "item total")):
            result.subtotal_paise = amount_paise
        elif any(k in label_lower for k in ("cgst", "sgst", "igst", "gst", "tax", "vat")):
            result.tax_paise = (result.tax_paise or 0) + amount_paise
        elif "total" in label_lower and result.total_paise is None:
            result.total_paise = amount_paise
        elif amount_paise > 0 and not any(k in label_lower for k in ("discount", "change", "cash", "upi", "card")):
            result.items.append(
                ParsedReceiptItem(
                    name=label[:180],
                    quantity=1.0,
                    unit_price_paise=amount_paise,
                    line_total_paise=amount_paise,
                )
            )

    if result.total_paise is None:
        result.warnings.append("Total amount was not detected by OCR; do not guess—enter manually.")
    if result.subtotal_paise is not None and result.tax_paise is not None and result.total_paise is not None:
        if abs((result.subtotal_paise + result.tax_paise) - result.total_paise) > 200:
            result.warnings.append("Extracted subtotal + tax differs from total.")
    if result.ocr_confidence < 0.7:
        result.warnings.append(f"Low OCR confidence ({round(result.ocr_confidence * 100)}%).")

    return result
