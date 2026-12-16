package com.example.busbooking.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrelationIdFilterTest {
    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void echoesValidIdAndMakesItAvailableToRequestLogsThenClearsIt() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/trips");
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "client-trace_42");
        var response = new MockHttpServletResponse();
        var calls = new AtomicInteger();

        filter.doFilter(request, response, (req, res) -> {
            calls.incrementAndGet();
            assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo("client-trace_42");
            assertThat(((MockHttpServletResponse) res).getHeader(CorrelationIdFilter.HEADER_NAME))
                    .isEqualTo("client-trace_42");
        });

        assertThat(calls).hasValue(1);
        assertThat(response.getHeader(CorrelationIdFilter.HEADER_NAME)).isEqualTo("client-trace_42");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void generatesSafeIdWhenHeaderIsMissingOrInvalidAndRestoresMdcAfterFailure() {
        for (String supplied : new String[] {null, "bad id\r\nforged=true"}) {
            var request = new MockHttpServletRequest("GET", "/api/trips");
            if (supplied != null) {
                request.addHeader(CorrelationIdFilter.HEADER_NAME, supplied);
            }
            var response = new MockHttpServletResponse();

            assertThatThrownBy(() -> filter.doFilter(request, response, (FilterChain) (req, res) -> {
                String id = MDC.get(CorrelationIdFilter.MDC_KEY);
                assertThat(id).matches("[0-9a-f-]{36}");
                assertThat(((MockHttpServletResponse) res).getHeader(CorrelationIdFilter.HEADER_NAME)).isEqualTo(id);
                throw new IllegalStateException("test failure");
            })).isInstanceOf(IllegalStateException.class).hasMessage("test failure");

            assertThat(response.getHeader(CorrelationIdFilter.HEADER_NAME)).matches("[0-9a-f-]{36}");
            assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
        }
    }
}
