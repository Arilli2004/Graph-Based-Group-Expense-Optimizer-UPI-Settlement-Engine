package com.splitgraph.dsa.strategy;

import com.splitgraph.model.User;

public record PaiseTransfer(
        User from,
        User to,
        long amountPaise
) {
}
