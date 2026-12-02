package com.splitgraph.dsa.strategy;

public record AlgorithmStep(
        int stepNumber,
        SettlementStepType phase,
        String title,
        String description,
        Long actorFromId,
        String actorFromName,
        Long actorToId,
        String actorToName,
        Long amountPaise
) {
}
