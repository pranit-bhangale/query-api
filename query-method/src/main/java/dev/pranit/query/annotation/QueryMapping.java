package dev.pranit.query.annotation;

import org.springframework.core.annotation.AliasFor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps an HTTP {@code QUERY} request (RFC 10008) onto a handler method.
 *
 * <p>This is a composed annotation, built the same way as
 * {@code @GetMapping} and {@code @PostMapping}: a shortcut for
 * {@code @RequestMapping(method = RequestMethod.QUERY)}. Spring Framework 7.1
 * supports the QUERY method but ships no dedicated annotation, so this one is
 * application-level. It lives in this application's package and does not clash with
 * Spring for GraphQL's {@code @QueryMapping} as long as only one is imported.
 *
 * <h2>Why use QUERY?</h2>
 *
 * <p>QUERY is a read-only request that carries its criteria in the request body.
 * It fills the gap between GET and POST:
 *
 * <ul>
 *   <li><b>GET</b> is safe, idempotent and cacheable, but its input must fit in the
 *       URL. Large, nested or structured filters hit URL length limits (Tomcat's
 *       default header limit is 8 KB; proxies and gateways are often stricter),
 *       need awkward encoding, and end up in access logs, browser history and
 *       Referer headers.</li>
 *   <li><b>POST</b> accepts any body, but the protocol says nothing about its
 *       effects. Clients, proxies and gateways must assume it may change state, so
 *       they will not automatically retry it, will not cache it, and cannot
 *       tell a "search" from a "create".</li>
 *   <li><b>QUERY</b> accepts a body like POST and is declared safe and idempotent
 *       like GET. Intermediaries may retry it after a timeout or dropped
 *       connection, and a cache that keys on the request body (not just the URL)
 *       may store the response.</li>
 * </ul>
 *
 * <h2>Choose QUERY when</h2>
 * <ul>
 *   <li>a search or filter is too large or too structured for a query string
 *       (nested criteria, long id lists, many tags);</li>
 *   <li>the criteria should not appear in URLs, logs or browser history;</li>
 *   <li>the operation is read-only and you want retry-safe semantics that a
 *       {@code POST /search} cannot promise;</li>
 *   <li>you want the API to say what the operation is, rather than hiding a
 *       read behind POST.</li>
 * </ul>
 *
 * <h2>Do not choose QUERY when</h2>
 * <ul>
 *   <li>the input is small and the response is cacheable by URL: use GET;</li>
 *   <li>the operation changes state: use POST, PUT, PATCH or DELETE;</li>
 *   <li>clients or infrastructure do not support it. RFC 10008 is new, so
 *       proxies, gateways, API tooling and OpenAPI 3.x support varies, and
 *       {@code POST /search} is the pragmatic fallback.</li>
 * </ul>
 *
 * <h2>Performance</h2>
 * <p>QUERY is not faster than POST. For the same body the cost is the same.
 * The benefit is semantic: correct retry behavior, honest API design, and no
 * URL-size ceiling.
 *
 * @see <a href="https://www.rfc-editor.org/rfc/rfc10008">RFC 10008, The HTTP QUERY Method</a>
 * @see RequestMapping
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@RequestMapping(method = RequestMethod.QUERY)
public @interface QueryMapping {

    @AliasFor(annotation = RequestMapping.class)
    String name() default "";

    @AliasFor(annotation = RequestMapping.class)
    String[] value() default {};

    @AliasFor(annotation = RequestMapping.class)
    String[] path() default {};

    @AliasFor(annotation = RequestMapping.class)
    String[] params() default {};

    @AliasFor(annotation = RequestMapping.class)
    String[] headers() default {};

    @AliasFor(annotation = RequestMapping.class)
    String[] consumes() default {};

    @AliasFor(annotation = RequestMapping.class)
    String[] produces() default {};
}