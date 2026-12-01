package com.splitgraph.dto;

public record MemberBalanceDto(
        UserDto user,
        double netBalance,
        String status
) {
}
