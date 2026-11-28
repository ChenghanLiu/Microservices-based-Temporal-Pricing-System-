package com.foodapp.promotion_service.domain.service;

import com.foodapp.promotion_service.config.PromotionSecurityProperties;
import com.foodapp.promotion_service.fsm.enums.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class UserAuthorizationServiceTest {
    private final UserAuthorizationService service = new UserAuthorizationService(new PromotionSecurityProperties());
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void userCannotElevateRoleOrImpersonateAdmin() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "alice", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        assertThatThrownBy(() -> service.validateUserRole("alice", UserRole.PUBLISHER)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.validateUserRole("admin", UserRole.PUBLISHER)).isInstanceOf(SecurityException.class);
    }

    @Test
    void verifiedAdminMayPublish() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        assertThatCode(() -> service.validateUserRole("admin", UserRole.PUBLISHER)).doesNotThrowAnyException();
    }
}
