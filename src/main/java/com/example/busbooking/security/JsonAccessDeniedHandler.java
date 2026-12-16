package com.example.busbooking.security;

import com.example.busbooking.exception.handler.ApiErrorWriter;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import java.io.IOException;

@RequiredArgsConstructor
public final class JsonAccessDeniedHandler implements AccessDeniedHandler {
    private final ApiErrorWriter apiErrorWriter;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception) throws IOException {
        apiErrorWriter.write(request, response, 403, "FORBIDDEN", "You do not have permission to access this resource");
    }
}
