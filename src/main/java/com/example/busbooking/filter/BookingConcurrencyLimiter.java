package com.example.busbooking.filter;

import com.example.busbooking.config.BookingConcurrencyProperties;
import com.example.busbooking.exception.BookingCapacityExceededException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Caps how many booking writes (create, cancel) run at once. The permit is taken before the
 * transaction starts, so waiting bookings queue here instead of holding database connections.
 */
@Component
public class BookingConcurrencyLimiter implements HandlerInterceptor {
    private static final String PERMIT_HELD = BookingConcurrencyLimiter.class.getName() + ".permit";

    private final Semaphore semaphore;
    private final long acquireTimeoutMillis;
    private final Counter rejected;

    public BookingConcurrencyLimiter(BookingConcurrencyProperties bookingConcurrencyProperties,
                                     MeterRegistry meterRegistry) {
        bookingConcurrencyProperties.validate();
        int maxConcurrent = bookingConcurrencyProperties.getMaxConcurrent();
        this.semaphore = new Semaphore(maxConcurrent, true);
        this.acquireTimeoutMillis = bookingConcurrencyProperties.getAcquireTimeout().toMillis();
        this.rejected = Counter.builder("booking.concurrency.rejected")
                .description("Booking writes rejected because the concurrency limit was reached")
                .register(meterRegistry);
        Gauge.builder("booking.concurrency.active", semaphore, s -> maxConcurrent - s.availablePermits())
                .description("Booking writes currently running")
                .register(meterRegistry);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws InterruptedException {
        if (!isBookingWrite(request)) return true;
        if (!semaphore.tryAcquire(acquireTimeoutMillis, TimeUnit.MILLISECONDS)) {
            rejected.increment();
            throw new BookingCapacityExceededException();
        }
        request.setAttribute(PERMIT_HELD, Boolean.TRUE);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception error) {
        if (request.getAttribute(PERMIT_HELD) != null) {
            request.removeAttribute(PERMIT_HELD);
            semaphore.release();
        }
    }

    private static boolean isBookingWrite(HttpServletRequest request) {
        String method = request.getMethod();
        return "POST".equals(method) || "DELETE".equals(method);
    }
}
