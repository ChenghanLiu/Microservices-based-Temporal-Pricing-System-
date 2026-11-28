package com.foodapp.promotion_service.api;

import com.foodapp.promotion_service.api.controller.PromotionController;
import com.foodapp.promotion_service.config.SecurityConfig;
import com.foodapp.promotion_service.domain.model.PromotionDomain;
import com.foodapp.promotion_service.domain.service.ActivityService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = PromotionController.class, properties = "jwt.secret=test-only-secret-for-integration-tests-32bytes")
@Import(SecurityConfig.class)
class PromotionSecurityTest {
    static final String SECRET = "test-only-secret-for-integration-tests-32bytes";
    @Autowired MockMvc mvc;
    @MockitoBean ActivityService service;

    @Test
    void anonymousAndExpiredTokensAreRejected() throws Exception {
        mvc.perform(get("/api/promotions/all")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/promotions/all").header("Authorization", "Bearer " + token(SECRET, -60)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/promotions/all").header("Authorization", "Bearer " + token("different-secret-at-least-thirty-two-bytes", 60)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void signedTokenAuthenticatesAndActorCannotBeSpoofed() throws Exception {
        when(service.findAll()).thenReturn(List.of());
        mvc.perform(get("/api/promotions/all").header("Authorization", "Bearer " + token(SECRET, 60)))
                .andExpect(status().isOk());
        UUID id = UUID.randomUUID();
        when(service.publish(id, "verified-user")).thenReturn(PromotionDomain.builder().id(id).build());
        mvc.perform(post("/api/promotions/{id}/publish", id)
                        .param("publishedBy", "victim")
                        .header("Authorization", "Bearer " + token(SECRET, 60)))
                .andExpect(status().isOk());
        verify(service).publish(id, "verified-user");
        verify(service, never()).publish(id, "victim");
    }

    static String token(String secret, long seconds) {
        return Jwts.builder().setSubject("verified-user").claim("role", "ROLE_ADMIN")
                .setExpiration(Date.from(Instant.now().plusSeconds(seconds)))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
    }
}
