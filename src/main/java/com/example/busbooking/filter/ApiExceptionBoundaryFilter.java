package com.example.busbooking.filter;

import com.example.busbooking.exception.ReadFallbackCapacityExceededException;
import com.example.busbooking.exception.handler.ApiErrorWriter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@RequiredArgsConstructor
public final class ApiExceptionBoundaryFilter extends OncePerRequestFilter {
    private final ApiErrorWriter apiErrorWriter;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try { chain.doFilter(request, response); }
        catch (ReadFallbackCapacityExceededException failure) {
            // Principal lookup happens before MVC can handle the exception.
            if (response.isCommitted()) { throw failure; }
            response.setHeader(HttpHeaders.RETRY_AFTER, "1");
            apiErrorWriter.write(request, response, 503, "DATABASE_BUSY", "The service is busy; try again shortly");
        }
        catch (RuntimeException failure) {
            if (response.isCommitted()) { throw failure; }
            apiErrorWriter.write(request, response, 500, "INTERNAL_ERROR", "An internal error occurred");
        }
    }
}
