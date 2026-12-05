package com.securepay.user.config;

import com.securepay.user.controller.AuthController;
import com.securepay.user.controller.UserController;
import com.securepay.user.repository.UserRepository;
import com.securepay.user.security.JwtAuthenticationFilter;
import com.securepay.user.service.AuthService;
import com.securepay.user.service.BalanceService;
import com.securepay.user.service.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, UserController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class HttpSecurityTest {
    @Autowired
    private MockMvc mvc;

    @MockBean
    private JwtService jwtService;
    @MockBean
    private AuthService authService;
    @MockBean
    private UserRepository users;
    @MockBean
    private RestTemplate restTemplate;
    @MockBean
    private BalanceService balances;

    @Test
    void requestWithoutBearerTokenReturns401() throws Exception {
        mvc.perform(get("/users"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requestWithMalformedBearerTokenReturns401() throws Exception {
        when(jwtService.parseClaims("not-a-jwt"))
                .thenThrow(new MalformedJwtException("Malformed token"));

        mvc.perform(get("/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedCustomerWithoutAdminPermissionReceives403() throws Exception {
        mockClaims("customer@example.com", "CUSTOMER");

        mvc.perform(get("/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer customer-token"))
                .andExpect(status().isForbidden());

        verify(users, never()).findAll();
    }

    @Test
    void authenticatedAdminCanAccessAdminEndpoint() throws Exception {
        mockClaims("admin@example.com", "ADMIN");
        when(users.findAll()).thenReturn(List.of());

        mvc.perform(get("/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        verify(users).findAll();
    }

    private void mockClaims(String subject, String role) {
        Claims claims = Jwts.claims()
                .subject(subject)
                .add("role", role)
                .build();
        when(jwtService.parseClaims(anyString())).thenReturn(claims);
    }
}
