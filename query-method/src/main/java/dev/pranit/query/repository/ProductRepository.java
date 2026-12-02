package dev.pranit.query.repository;

import dev.pranit.query.model.Product;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

@Repository
public class ProductRepository {

    private static final List<String> CATEGORIES = List.of("books", "electronics", "toys", "clothing", "sports");
    private static final List<String> TAGS = List.of("new", "sale", "popular", "premium", "eco", "limited");

    private List<Product> products = List.of();

    @Value("${app.data.size:80}")
    private int dataSize;

    private static String capitalize(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    @PostConstruct
    void init() {
        Random rnd = new Random(42);
        List<Product> data = new ArrayList<>(dataSize);
        IntStream.rangeClosed(1, dataSize).forEach(i -> {
            String category = CATEGORIES.get(rnd.nextInt(CATEGORIES.size()));
            double price = Math.round((5 + rnd.nextDouble() * 495) * 100.0) / 100.0;
            Set<String> tags = new LinkedHashSet<>();
            int tagCount = 1 + rnd.nextInt(3);
            while (tags.size() < tagCount) {
                tags.add(TAGS.get(rnd.nextInt(TAGS.size())));
            }
            data.add(Product.builder()
                    .id(i)
                    .name(capitalize(category) + " Item " + i)
                    .category(category)
                    .price(price)
                    .tags(List.copyOf(tags))
                    .inStock(rnd.nextInt(10) > 2)
                    .build());
        });
        this.products = Collections.unmodifiableList(data);
    }

    public List<Product> findAll() {
        return products;
    }
}