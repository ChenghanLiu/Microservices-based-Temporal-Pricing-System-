package com.foodapp.promotion_service.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final Key key;

    public JwtAuthenticationFilter(@Value("${jwt.secret}") String secret) {
        key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            try {
                var signed = Jwts.parserBuilder().setSigningKey(key).build()
                        .parseClaimsJws(authorization.substring(7));
                Claims claims = signed.getBody();
                String subject = claims.getSubject();
                String role = claims.get("role", String.class);
                if (!"HS256".equals(signed.getHeader().getAlgorithm()) || subject == null || subject.isBlank()
                        || claims.getExpiration() == null || role == null || !role.startsWith("ROLE_")) {
                    response.sendError(401, "Invalid bearer token");
                    return;
                }
                var authentication = new UsernamePasswordAuthenticationToken(subject, null,
                        List.of(new SimpleGrantedAuthority(role)));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
                response.sendError(401, "Invalid bearer token");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
