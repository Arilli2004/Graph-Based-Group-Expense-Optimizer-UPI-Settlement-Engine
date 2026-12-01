package com.splitgraph.dto;

import java.util.List;

public record SimplifyResponse(
        Long groupId,
        String groupName,
        List<DebtEdgeDto> rawDebtEdges,
        List<DebtCycleDto> detectedCycles,
        List<MemberBalanceDto> netBalances,
        List<TransactionDto> simplifiedTransactions,
        int rawTransactionCount,
        int simplifiedTransactionCount,
        int transactionsSaved,
        double totalGroupSpend
) {
}
