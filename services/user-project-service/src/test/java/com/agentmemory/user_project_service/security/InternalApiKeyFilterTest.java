package com.agentmemory.user_project_service.security;

import com.agentmemory.user_project_service.config.InternalApiProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class InternalApiKeyFilterTest {

    private static final String INTERNAL_PATH = "/api/v1/internal/access/users";
    private static final String API_KEY = "test-internal-api-key";

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAuthenticateRequestWithCorrectInternalKey() throws Exception {
        InternalApiKeyFilter filter = new InternalApiKeyFilter(propertiesWithKey());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", INTERNAL_PATH);
        request.addHeader(InternalApiKeyFilter.HEADER_NAME, API_KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getAuthorities()).extracting("authority")
                .containsExactly(InternalApiKeyFilter.INTERNAL_AUTHORITY);
    }

    @Test
    void shouldRejectRequestWithWrongInternalKey() throws Exception {
        InternalApiKeyFilter filter = new InternalApiKeyFilter(propertiesWithKey());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", INTERNAL_PATH);
        request.addHeader(InternalApiKeyFilter.HEADER_NAME, "wrong-key");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void shouldRejectRequestWhenInternalKeyIsNotConfigured() throws Exception {
        InternalApiProperties properties = new InternalApiProperties();
        InternalApiKeyFilter filter = new InternalApiKeyFilter(properties);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", INTERNAL_PATH);
        request.addHeader(InternalApiKeyFilter.HEADER_NAME, "");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void shouldNotFilterNonInternalPaths() throws Exception {
        InternalApiKeyFilter filter = new InternalApiKeyFilter(propertiesWithKey());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/projects");
        request.addHeader(InternalApiKeyFilter.HEADER_NAME, API_KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private InternalApiProperties propertiesWithKey() {
        InternalApiProperties properties = new InternalApiProperties();
        properties.setApiKey(API_KEY);
        return properties;
    }
}
