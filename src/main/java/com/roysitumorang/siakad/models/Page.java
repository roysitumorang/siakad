package com.roysitumorang.siakad.models;

import java.util.List;
import java.util.function.UnaryOperator;

/** One page of a list. {@code pages} and {@code total} count the whole list. */
public record Page<T>(List<T> rows, int page, int limit, long pages, long total) {
    public static <T> Page<T> of(List<T> rows, long total, PageRequest request) {
        long pages = Math.ceilDiv(total, (long) request.limit());
        return new Page<>(rows, request.page(), request.limit(), pages, total);
    }

    public Page<T> map(UnaryOperator<T> change) {
        return new Page<>(rows.stream().map(change).toList(), page, limit, pages, total);
    }
}
