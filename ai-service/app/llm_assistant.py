import json
from typing import Any, Dict, Tuple

import httpx

from app.config import settings


SYSTEM_PROMPT = (
    "You are SplitGraph AI Financial Assistant. Answer the user's question concisely using ONLY "
    "the verified financial numbers provided in verified_context. Never invent figures, never guess missing data, "
    "and never output SQL queries."
)


async def generate_assistant_reply(
    question: str,
    group_name: str,
    verified_context: Dict[str, Any],
) -> Tuple[str, str]:
    payload = {
        "model": settings.llm_model,
        "temperature": 0.1,
        "max_tokens": 450,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {
                "role": "user",
                "content": (
                    f"Group: {group_name}\n"
                    f"Question: {question}\n"
                    f"Verified Context (JSON):\n{json.dumps(verified_context, indent=2)}"
                ),
            },
        ],
    }
    headers = {"Authorization": f"Bearer {settings.llm_api_key}"}

    try:
        async with httpx.AsyncClient(timeout=settings.llm_timeout_seconds) as client:
            resp = await client.post(
                f"{settings.llm_base_url.rstrip('/')}/chat/completions",
                json=payload,
                headers=headers,
            )
            resp.raise_for_status()
            data = resp.json()
            content = data["choices"][0]["message"]["content"].strip()
            if content:
                return content, "LLM_FASTAPI"
    except Exception:
        pass

    return build_deterministic_fallback(question, group_name, verified_context), "FASTAPI_VERIFIED_FALLBACK"


def build_deterministic_fallback(question: str, group_name: str, ctx: Dict[str, Any]) -> str:
    q = question.lower()
    if "above" in q or "over" in q or "greater" in q:
        matches = ctx.get("expensesAboveThreshold") or []
        if not matches:
            return f"No expenses in {group_name} exceed {ctx.get('thresholdInr', 'that threshold')}."
        lines = [
            f"- {m.get('description')}: {m.get('amountInr')} (paid by {m.get('paidBy')})"
            for m in matches
        ]
        return f"Expenses above {ctx.get('thresholdInr', '')} in {group_name}:\n" + "\n".join(lines)

    if "summary" in q or "settle" in q:
        txs = ctx.get("simplifiedTransactions") or []
        return (
            f"In {group_name}, total group spend is {ctx.get('totalSpendInr', '₹0.00')} "
            f"across {ctx.get('expenseCount', 0)} expense(s). "
            f"Settlement requires {len(txs)} minimized transfer(s). "
            f"Your net balance is {ctx.get('currentUserNetInr', '₹0.00')}."
        )

    balances = ctx.get("netBalances") or []
    bal_summary = ", ".join(f"{b.get('name')}: {b.get('netBalanceInr')}" for b in balances)
    return (
        f"{group_name} verified balances: {bal_summary}. "
        f"Total spend: {ctx.get('totalSpendInr', '₹0.00')}; "
        f"Top category: {ctx.get('topCategory', 'N/A')}; "
        f"Highest spender: {ctx.get('highestSpender', 'N/A')}."
    )
