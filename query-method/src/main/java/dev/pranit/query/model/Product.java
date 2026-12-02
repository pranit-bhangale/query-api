package dev.pranit.query.model;

import lombok.Builder;

import java.util.List;

@Builder
public record Product(
        long id,
        String name,
        String category,
        double price,
        List<String> tags,
        boolean inStock
) {
}