package com.splitgraph.dto;

public record TransactionDto(
        UserDto from,
        UserDto to,
        double amount,
        String upiLink
) {
}
