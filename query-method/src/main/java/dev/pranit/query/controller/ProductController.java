package dev.pranit.query.controller;

import dev.pranit.query.annotation.QueryMapping;
import dev.pranit.query.model.PageResponse;
import dev.pranit.query.model.Product;
import dev.pranit.query.model.ProductFilter;
import dev.pranit.query.service.ProductService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * One search endpoint exposed through three HTTP methods, backed by the same
 * service, filter type and paging rules, so GET, POST and QUERY can be
 * compared like for like.
 *
 * <h2>Why QUERY?</h2>
 * <p>{@code GET} puts the filter in the URL: safe and cacheable, but limited in
 * size and visible in logs and history. {@code POST} takes a body, but is neither
 * safe nor idempotent, so intermediaries will not retry or cache it.
 * {@code QUERY} takes a body and is safe and idempotent, which makes it a good
 * fit for large or structured read-only searches. See {@link QueryMapping}
 * for the full guidance.
 */
@RestController
@RequestMapping("/api/v1/products")
@Validated
@RequiredArgsConstructor
public class ProductController {

    private static final int MAX_PAGE_SIZE = 50;

    private final ProductService service;

    /**
     * Filter as query-string parameters: {@code ?category=books&tags=sale&tags=new}.
     */
    @GetMapping(path = "/search", produces = "application/json")
    public PageResponse<Product> searchGet(
            @Valid @ModelAttribute ProductFilter filter,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size
    ) {
        return run(filter, page, size);
    }

    /**
     * Filter as a JSON body. Neither safe nor idempotent by definition.
     */
    @PostMapping(path = "/search", consumes = "application/json", produces = "application/json")
    public PageResponse<Product> searchPost(
            @Valid @RequestBody ProductFilter filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return run(filter, page, size);
    }

    /**
     * Filter as a JSON body. Safe and idempotent: clients may retry it.
     */
    @QueryMapping(path = "/search", consumes = "application/json", produces = "application/json")
    public PageResponse<Product> searchQuery(
            @Valid @RequestBody ProductFilter filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return run(filter, page, size);
    }

    private PageResponse<Product> run(ProductFilter filter, int page, int size) {
        return service.search(filter, Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok().body(Map.of(
                "status", "UP",
                "message", "Product service is up!"
        ));
    }
}