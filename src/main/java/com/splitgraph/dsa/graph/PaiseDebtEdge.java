package com.splitgraph.dsa.graph;

import com.splitgraph.model.User;

public record PaiseDebtEdge(
        User from,
        User to,
        long amountPaise
) {
}
