package com.affiliateLink.profile.internal.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAccessDeniedHandlerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final JwtAccessDeniedHandler accessDeniedHandler =
            new JwtAccessDeniedHandler(objectMapper);

    @Test
    void shouldReturnForbiddenWithApiResponseFormat() throws Exception {

        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/profiles/1/status");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // When
        accessDeniedHandler.handle(
                request,
                response,
                new AccessDeniedException("Forbidden")
        );

        // Then
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).contains("application/json");

        JsonNode body = objectMapper.readTree(response.getContentAsString());

        assertThat(body.get("status").asInt()).isEqualTo(403);
        assertThat(body.get("error").asText()).isEqualTo("Forbidden");
        assertThat(body.get("message").asText()).isEqualTo("Access denied");
        assertThat(body.get("path").asText()).isEqualTo("/api/profiles/1/status");
    }
}
