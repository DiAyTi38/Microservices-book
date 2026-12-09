package com.pandora.identity.config;

import com.pandora.identity.domain.Role;
import com.pandora.identity.domain.RoleName;
import com.pandora.identity.domain.User;
import com.pandora.identity.repository.RoleRepository;
import com.pandora.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Ensures a default LIBRARIAN account exists for immediate Swagger/API testing.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DefaultLibrarianSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (userRepository.existsByUsername("librarian")) {
            return;
        }
        Role librarianRole = roleRepository.findByName(RoleName.LIBRARIAN).orElse(null);
        if (librarianRole == null) {
            return;
        }
        User librarian = User.builder()
                .username("librarian")
                .passwordHash(passwordEncoder.encode("Librarian@2026"))
                .fullName("Pandora Head Librarian")
                .email("librarian@pandora.local")
                .phone("0900000001")
                .role(librarianRole)
                .build();
        userRepository.save(librarian);
        log.info("Seeded default librarian account: username=librarian");
    }
}
