package com.affiliateLink.profile.internal.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthenticationEntryPointTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final JwtAuthenticationEntryPoint entryPoint =
            new JwtAuthenticationEntryPoint(objectMapper);

    @Test
    void shouldReturnUnauthorizedWithDefaultMessage() throws Exception {

        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/publishers");
        MockHttpServletResponse response = new MockHttpServletResponse();

        // When
        entryPoint.commence(
                request,
                response,
                new BadCredentialsException("Unauthorized")
        );

        // Then
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType())
                .contains("application/json");

        JsonNode body = objectMapper.readTree(response.getContentAsString());

        assertThat(body.get("status").asInt()).isEqualTo(401);
        assertThat(body.get("error").asText()).isEqualTo("Unauthorized");
        assertThat(body.get("message").asText())
                .isEqualTo("Authentication required");
        assertThat(body.get("path").asText()).isEqualTo("/api/publishers");
    }

    @Test
    void shouldReturnAuthenticationErrorMessageFromRequest() throws Exception {

        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/publishers");
        request.setAttribute(
                JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE,
                "Invalid or expired token"
        );
        MockHttpServletResponse response = new MockHttpServletResponse();

        // When
        entryPoint.commence(
                request,
                response,
                new BadCredentialsException("Unauthorized")
        );

        // Then
        JsonNode body = objectMapper.readTree(response.getContentAsString());

        assertThat(body.get("message").asText())
                .isEqualTo("Invalid or expired token");
    }
}
