package com.foodapp.price_reader;
import com.foodapp.price_reader.security.JwtUtil;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import static org.junit.jupiter.api.Assertions.*;
class JwtUtilTest {
    private static final String SECRET = "test-only-reader-secret-at-least-thirty-two-bytes";
    private final JwtUtil jwt = new JwtUtil(SECRET, 3600000);
    @Test void rejectsExpiredUnsignedWrongSignatureAndIncompleteClaims() {
        String expired = Jwts.builder().setSubject("user").claim("role", "ROLE_USER")
                .setExpiration(new Date(1)).signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
        String incomplete = Jwts.builder().setSubject("user").setExpiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256).compact();
        String wrongKey = new JwtUtil("another-different-test-secret-with-thirty-two-bytes", 3600000).generateToken("user", "USER");
        assertFalse(jwt.validateToken(expired));
        assertFalse(jwt.validateToken(incomplete));
        assertFalse(jwt.validateToken(wrongKey));
        assertFalse(jwt.validateToken(""));
    }
    @Test void signedTokenRetainsIdentityAndRole() {
        String token = jwt.generateToken("admin", "ROLE_ADMIN");
        assertTrue(jwt.validateToken(token));
        assertEquals("admin", jwt.getUsername(token));
        assertEquals("ROLE_ADMIN", jwt.getRole(token));
    }
}
