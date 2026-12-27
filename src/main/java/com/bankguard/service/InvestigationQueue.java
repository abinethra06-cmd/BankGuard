package com.bankguard.service;

import com.bankguard.model.FraudAlert;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * Orders open alerts: highest risk score first, then the oldest. A PriorityQueue is a heap,
 * so adding and taking one alert cost O(log n), and looking at the most urgent one costs O(1).
 */
public final class InvestigationQueue {
    public static final Comparator<FraudAlert> ORDER = Comparator.comparingInt(FraudAlert::riskScore).reversed().thenComparing(FraudAlert::createdAt).thenComparingLong(FraudAlert::id);
    private final PriorityQueue<FraudAlert> heap = new PriorityQueue<>(ORDER);

    public InvestigationQueue(Collection<FraudAlert> alerts) { alerts.stream().filter(a -> a.status().isActive()).forEach(heap::add); }

    public Optional<FraudAlert> next() { return Optional.ofNullable(heap.poll()); }

    public List<FraudAlert> drain() {
        List<FraudAlert> out = new ArrayList<>(heap.size());
        while (!heap.isEmpty()) out.add(heap.poll());
        return out;
    }
}
