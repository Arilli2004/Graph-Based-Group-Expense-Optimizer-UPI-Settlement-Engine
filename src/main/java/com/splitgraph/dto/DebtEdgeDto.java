package com.splitgraph.dto;

public record DebtEdgeDto(
        UserDto from,
        UserDto to,
        double amount
) {
}
