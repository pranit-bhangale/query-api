package dev.pranit.query.model;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.List;

@Builder
public record ProductFilter(
        @Size(max = 64) String category,
        @Size(max = 64) String keyword,
        @PositiveOrZero Double minPrice,
        @PositiveOrZero Double maxPrice,
        @Size(max = 20) List<@Size(max = 32) String> tags,
        Boolean inStock) {
}