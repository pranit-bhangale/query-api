package dev.pranit.query.aspect;

import dev.pranit.query.properties.QueryProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.Arrays;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class QueryMappingAspect {

    private final MeterRegistry registry;
    private final QueryProperties props;

    @Around("@within(org.springframework.web.bind.annotation.RestController)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        MethodSignature sig = (MethodSignature) pjp.getSignature();
        String operation = sig.getDeclaringType().getSimpleName() + "." + sig.getName();
        String httpMethod = "UNKNOWN";
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            httpMethod = attrs.getRequest().getMethod();
        }
        Timer.Sample sample = Timer.start(registry);
        long start = System.nanoTime();
        String outcome = "SUCCESS";
        MDC.put("http.method", httpMethod);
        MDC.put("operation", operation);
        try {
            return pjp.proceed();
        } catch (Throwable t) {
            outcome = t.getClass().getSimpleName();
            throw t;
        } finally {
            Duration took = Duration.ofNanos(System.nanoTime() - start);
            sample.stop(Timer.builder("api.handler.time")
                    .tag("operation", operation)
                    .tag("http_method", httpMethod)
                    .tag("outcome", outcome)
                    .publishPercentileHistogram()
                    .register(registry));
            if (took.compareTo(props.slowThreshold()) > 0) {
                log.warn("""
                                Slow {} {} took: {} ms
                                argTypes: {}
                                """,
                        httpMethod, operation, took.toMillis(),
                        Arrays.stream(pjp.getArgs())
                                .map(a -> a == null ? "null" : a.getClass().getSimpleName())
                                .toList());
            } else if (log.isDebugEnabled()) {
                log.debug("""
                                {} {} took: {} ms
                                outcome: {}
                                """,
                        httpMethod, operation, took.toMillis(),
                        outcome);
            }
            MDC.remove("http.method");
            MDC.remove("operation");
        }
    }
}