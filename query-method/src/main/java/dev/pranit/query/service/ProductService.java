package dev.pranit.query.service;

import dev.pranit.query.model.PageResponse;
import dev.pranit.query.model.Product;
import dev.pranit.query.model.ProductFilter;
import dev.pranit.query.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository repository;

    public PageResponse<Product> search(ProductFilter f, int page, int size) {
        long start = System.nanoTime();
        List<Product> all = repository.findAll();
        List<Product> filtered = all.stream()
                .filter(p -> f.category() == null
                        || p.category().equalsIgnoreCase(f.category()))
                .filter(p -> f.keyword() == null
                        || p.name().toLowerCase().contains(f.keyword().toLowerCase()))
                .filter(p -> f.minPrice() == null
                        || p.price() >= f.minPrice())
                .filter(p -> f.maxPrice() == null
                        || p.price() <= f.maxPrice())
                .filter(p -> f.inStock() == null
                        || p.inStock() == f.inStock())
                .filter(p -> f.tags() == null
                        || f.tags().isEmpty()
                        || p.tags().stream().anyMatch(f.tags()::contains))
                .toList();

        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);
        int from = (int) Math.min((long) safePage * safeSize, filtered.size());
        int to = Math.min(from + safeSize, filtered.size());
        int totalPages = (int) Math.ceil(filtered.size() / (double) safeSize);

        PageResponse<Product> response = PageResponse.<Product>builder()
                .content(List.copyOf(filtered.subList(from, to)))
                .page(safePage)
                .size(safeSize)
                .totalElements(filtered.size())
                .totalPages(totalPages)
                .build();

        if (log.isDebugEnabled()) {
            log.debug("""
                            search scanned:     {}
                            matched:            {}
                            returned:           {}
                            page:               {}
                            size:               {}
                            took:               {}µs
                            """,
                    all.size(), filtered.size(), response.content().size(),
                    safePage, safeSize, (System.nanoTime() - start) / 1_000);
        }
        return response;
    }
}