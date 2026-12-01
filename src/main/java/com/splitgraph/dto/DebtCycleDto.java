package com.splitgraph.dto;

import java.util.List;

public record DebtCycleDto(
        List<Long> cycleNodeIds,
        List<String> cycleNodeNames,
        String cyclePath,
        double bottleneckAmount
) {
}
