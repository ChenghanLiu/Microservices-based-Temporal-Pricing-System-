package com.foodapp.price_reader.security;

import com.foodapp.price_reader.persistence.entity.UserEntity;
import com.foodapp.price_reader.persistence.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.bootstrap.enabled", havingValue = "true")
public class BootstrapAdmin implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;
    public BootstrapAdmin(UserRepository users, PasswordEncoder encoder,
            @Value("${app.bootstrap.username}") String username,
            @Value("${app.bootstrap.password}") String password) {
        this.users = users; this.encoder = encoder; this.username = username; this.password = password;
    }
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (username.isBlank() || password.length() < 12) {
            throw new IllegalArgumentException("Bootstrap admin requires a username and password of at least 12 characters");
        }
        if (!users.existsById(username)) {
            users.save(new UserEntity(username, encoder.encode(password), "ROLE_ADMIN"));
        }
    }
}
