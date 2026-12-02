package dev.pranit.query.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * Tunables for request guarding and performance logging.
 *
 * @param maxBodySize   largest accepted request body for POST and QUERY
 * @param slowThreshold handler duration above which a WARN line is logged
 */
@ConfigurationProperties("app.query")
public record QueryProperties(
        @DefaultValue("64KB") DataSize maxBodySize,
        @DefaultValue("2s") Duration slowThreshold) {
}