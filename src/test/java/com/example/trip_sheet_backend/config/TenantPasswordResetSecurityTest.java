package com.example.trip_sheet_backend.config;

import com.example.trip_sheet_backend.security.JwtAuthFilter;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TenantPasswordResetSecurityTest {
    @Test
    void anonymousAccessIsLimitedToResetPosts() throws Exception {
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.register(SecurityConfig.class, FilterConfig.class);
            context.refresh();
            Filter security = context.getBean("springSecurityFilterChain", Filter.class);
            assertEquals(204, status(security, "POST", "/tenants/forgot-password"));
            assertEquals(204, status(security, "POST", "/tenants/verify-otp-and-reset-password"));
            assertEquals(403, status(security, "GET", "/tenants/forgot-password"));
            assertEquals(403, status(security, "POST", "/tenants"));
        }
    }

    private int status(Filter security, String method, String path) throws Exception {
        var request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        var response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> response.setStatus(204));
        return response.getStatus();
    }

    @org.springframework.web.servlet.config.annotation.EnableWebMvc
    static class FilterConfig {
        @org.springframework.context.annotation.Bean
        JwtAuthFilter jwtAuthFilter() {
            return new JwtAuthFilter(null, null);
        }
    }
}
