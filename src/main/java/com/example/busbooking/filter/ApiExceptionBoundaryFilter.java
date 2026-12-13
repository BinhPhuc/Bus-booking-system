package com.example.busbooking.filter;

import com.example.busbooking.exception.handler.ApiErrorWriter;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@RequiredArgsConstructor
public final class ApiExceptionBoundaryFilter extends OncePerRequestFilter {
    private final ApiErrorWriter apiErrorWriter;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try { chain.doFilter(request, response); }
        catch (RuntimeException failure) {
            if (response.isCommitted()) { throw failure; }
            apiErrorWriter.write(request, response, 500, "INTERNAL_ERROR", "An internal error occurred");
        }
    }
}
