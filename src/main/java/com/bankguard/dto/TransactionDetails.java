package com.bankguard.dto;

import com.bankguard.model.Transaction;
import java.util.List;

/** A transaction with everything the fraud engine found. */
public record TransactionDetails(Transaction transaction, List<RuleResult> rules, String recommendedAction) {}
