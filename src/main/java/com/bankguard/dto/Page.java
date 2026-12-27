package com.bankguard.dto;

import java.util.List;

/** One page of a long list, so large tables are never loaded completely. */
public record Page<T>(List<T> rows, long total, int number, int size) {
    public int pages() { return (int) Math.max(1, (total + size - 1) / size); }
}
