from fastapi.testclient import TestClient

from app.config import settings
from app.main import app
from app.ocr_parser import parse_receipt_lines

client = TestClient(app)


def test_parse_receipt_extracts_totals_and_flags_mismatch():
    lines = [
        "DMART SUPERMARKET",
        "Date: 2026-11-28",
        "Cold Coffee 2 x 75.00 150.00",
        "Snacks Pack 100.00",
        "Subtotal 250.00",
        "GST 12.50",
        "Grand Total 300.00",  # intentional mismatch vs 262.50
    ]
    parsed = parse_receipt_lines(lines, confidence=0.88)
    assert parsed.merchant_name == "DMART SUPERMARKET"
    assert parsed.purchase_date == "2026-11-28"
    assert parsed.subtotal_paise == 25000
    assert parsed.tax_paise == 1250
    assert parsed.total_paise == 30000
    assert len(parsed.items) == 2
    assert any("differs from total" in w for w in parsed.warnings)


def test_assistant_rejects_unauthorized_internal_token():
    resp = client.post(
        "/assistant/chat",
        headers={"X-Internal-Token": "wrong-token"},
        json={"question": "Summary?", "group_name": "Hostel", "verified_context": {}},
    )
    assert resp.status_code == 401


def test_assistant_returns_verified_fallback_when_llm_offline():
    resp = client.post(
        "/assistant/chat",
        headers={"X-Internal-Token": settings.internal_token},
        json={
            "question": "Generate a settlement summary",
            "group_name": "Hostel Room 304",
            "verified_context": {
                "totalSpendInr": "₹4700.00",
                "expenseCount": 5,
                "simplifiedTransactions": [{"amount": 300.0}, {"amount": 100.0}, {"amount": 100.0}],
                "currentUserNetInr": "₹100.00",
            },
        },
    )
    assert resp.status_code == 200
    body = resp.json()
    assert "4700.00" in body["answer"]
    assert "3 minimized transfer" in body["answer"]
