package com.foodapp.price_reader;

import com.foodapp.price_reader.adapters.api.controller.*;
import com.foodapp.price_reader.domain.service.AdminRestfulService;
import com.foodapp.price_reader.mapper.PriceIntervalDtoMapper;
import com.foodapp.price_reader.persistence.repository.UserRepository;
import com.foodapp.price_reader.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.verify;

@WebMvcTest({PriceReaderRestController.class, AuthController.class})
@Import({SecurityConfig.class, JwtAuthFilter.class, JwtUtil.class, PriceIntervalDtoMapper.class})
@TestPropertySource(properties = {"jwt.secret=test-only-reader-secret-at-least-thirty-two-bytes", "jwt.expiration=3600000"})
class PriceReaderSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired JwtUtil jwt;
    @MockBean AdminRestfulService service;
    @MockBean UserRepository users;
    @Test void unauthenticatedAndMalformedTokensReturn401() throws Exception {
        mvc.perform(get("/api/prices/sku/history")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/prices/sku/history").header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized());
    }
    @Test void usersCanReadButOnlyAdminsCanWrite() throws Exception {
        String user = "Bearer " + jwt.generateToken("reader", "ROLE_USER");
        mvc.perform(get("/api/prices/sku/history").header("Authorization", user)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/prices/delete").param("skuId", "sku").header("Authorization", user)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/prices/delete").param("skuId", "sku")
                .header("Authorization", "Bearer " + jwt.generateToken("admin", "ROLE_ADMIN"))).andExpect(status().isNoContent());
        verify(service).deleteBySkuId("sku");
    }
    @Test void invalidTimestampAndLoginBodyReturn400() throws Exception {
        mvc.perform(get("/api/prices/findPrice").param("skuId", "sku").param("at", "not-a-date")
                .header("Authorization", "Bearer " + jwt.generateToken("reader", "USER"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("error").value("bad_request"));
        mvc.perform(post("/api/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }
}
