package dev.pranit.query.filter;

import dev.pranit.query.exception.PayloadTooLargeException;
import dev.pranit.query.properties.QueryProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Guards body-carrying requests (POST and QUERY under /api/) before any
 * deserialization happens:
 * <ul>
 *   <li>rejects declared bodies over the limit with 413;</li>
 *   <li>requires a Content-Type, as RFC 10008 does for QUERY, with 415 and
 *       an {@code Accept-Query} hint;</li>
 *   <li>enforces the limit on chunked bodies that declare no length;</li>
 *   <li>sends {@code Cache-Control: no-store}, because the response depends on
 *       the body.</li>
 * </ul>
 * POST is guarded too so the two methods do identical work and benchmark fairly.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class QueryRequestGuardFilter extends OncePerRequestFilter {

    private final QueryProperties props;

    public QueryRequestGuardFilter(QueryProperties props) {
        this.props = props;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        boolean bodyMethod = "QUERY".equals(method) || "POST".equals(method);
        return !(bodyMethod && request.getRequestURI().startsWith("/api/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, @NonNull HttpServletResponse res, @NonNull FilterChain chain)
            throws ServletException, IOException {

        long max = props.maxBodySize().toBytes();

        if (req.getContentLengthLong() > max) {
            problem(res, HttpStatus.CONTENT_TOO_LARGE, "Request body too large");
            return;
        }
        if (req.getContentType() == null) {
            res.setHeader("Accept-Query", "application/json");
            problem(res, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Content-Type header is required");
            return;
        }

        res.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        chain.doFilter(new LimitedRequest(req, max), res);
    }

    /**
     * Writes an RFC 9457 problem document. Detail strings are constants, so no escaping is needed.
     */
    private void problem(HttpServletResponse res, HttpStatus status, String detail) throws IOException {
        res.setStatus(status.value());
        res.setContentType("application/problem+json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + status.getReasonPhrase()
                + "\",\"status\":" + status.value() + ",\"detail\":\"" + detail + "\"}");
    }

    /**
     * Counts bytes as they are read and fails once the limit is exceeded.
     */
    private static final class LimitedRequest extends HttpServletRequestWrapper {

        private final long max;
        private ServletInputStream limited;

        LimitedRequest(HttpServletRequest request, long max) {
            super(request);
            this.max = max;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (limited == null) {
                ServletInputStream delegate = super.getInputStream();
                limited = new ServletInputStream() {
                    private long count;

                    @Override
                    public int read() throws IOException {
                        int b = delegate.read();
                        if (b != -1 && ++count > max) {
                            throw new PayloadTooLargeException(max);
                        }
                        return b;
                    }

                    @Override
                    public int read(byte @NonNull [] buf, int off, int len) throws IOException {
                        int n = delegate.read(buf, off, len);
                        if (n > 0) {
                            count += n;
                            if (count > max) {
                                throw new PayloadTooLargeException(max);
                            }
                        }
                        return n;
                    }

                    @Override
                    public boolean isFinished() {
                        return delegate.isFinished();
                    }

                    @Override
                    public boolean isReady() {
                        return delegate.isReady();
                    }

                    @Override
                    public void setReadListener(ReadListener l) {
                        delegate.setReadListener(l);
                    }
                };
            }
            return limited;
        }
    }
}