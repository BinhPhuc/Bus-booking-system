package com.example.busbooking.security;

import com.example.busbooking.exception.handler.ApiErrorWriter;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.cors.*;
import java.io.IOException;

@RequiredArgsConstructor
public final class JsonCorsProcessor implements CorsProcessor {
    private final ApiErrorWriter apiErrorWriter;

    @Override
    public boolean processRequest(CorsConfiguration corsConfiguration, HttpServletRequest request,
                                  HttpServletResponse response) throws IOException {
        var defaultCorsProcessor = new DefaultCorsProcessor() {
            @Override
            protected void rejectRequest(ServerHttpResponse serverResponse) throws IOException {
                apiErrorWriter.write(request, response, 403, "FORBIDDEN", "Cross-origin request is not allowed");
                serverResponse.flush();
            }
        };
        return defaultCorsProcessor.processRequest(corsConfiguration, request, response);
    }
}
