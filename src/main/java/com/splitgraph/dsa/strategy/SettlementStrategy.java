package com.splitgraph.dsa.strategy;

import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;

import java.util.Comparator;
import java.util.Map;

/**
 * Strategy contract for debt settlement optimization algorithms operating in integer paise.
 */
public interface SettlementStrategy {

    SettlementStrategyType type();

    boolean isExactOptimal();

    StrategyExecutionResult settle(Map<User, Long> netBalancesPaise, Comparator<User> userOrder);
}
