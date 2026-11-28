package com.foodapp.base_price_manager.api;

import com.foodapp.base_price_manager.application.BasePriceRequestService;
import com.foodapp.base_price_manager.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;

@WebMvcTest(controllers=BasePriceRequestController.class,properties="jwt.secret=integration-test-secret-at-least-32-bytes")
@Import(SecurityConfig.class)
class BasePriceSecurityTest {
    @Autowired MockMvc mvc;
    @MockBean BasePriceRequestService service;
    @Test void anonymousCannotReadRequests() throws Exception { mvc.perform(get("/api/base-price-requests/1")).andExpect(status().isUnauthorized());verifyNoInteractions(service); }
    @Test void ordinaryUserCannotApprovePrices() throws Exception {
        mvc.perform(post("/api/base-price-requests/1/transitions").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER")))
            .contentType("application/json").content("{\"event\":\"APPROVE\",\"expectedVersion\":0}"))
            .andExpect(status().isForbidden());verifyNoInteractions(service);
    }
    @Test void adminMustSupplyVersionForTransition() throws Exception {
        mvc.perform(post("/api/base-price-requests/1/transitions").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
            .contentType("application/json").content("{\"event\":\"APPROVE\"}"))
            .andExpect(status().isBadRequest());verifyNoInteractions(service);
    }
}
