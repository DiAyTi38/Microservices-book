package com.pandora.identity.service;

import com.pandora.identity.domain.MemberCard;
import com.pandora.identity.domain.Role;
import com.pandora.identity.domain.RoleName;
import com.pandora.identity.domain.User;
import com.pandora.identity.dto.AuthResponse;
import com.pandora.identity.dto.LoginRequest;
import com.pandora.identity.dto.RegisterRequest;
import com.pandora.identity.exception.DuplicateResourceException;
import com.pandora.identity.exception.InvalidCredentialsException;
import com.pandora.identity.exception.ResourceNotFoundException;
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.RoleRepository;
import com.pandora.identity.repository.UserRepository;
import com.pandora.identity.security.JwtService;
import com.pandora.identity.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MemberCardRepository memberCardRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username().trim())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid username or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid username or password");
        }

        String cardNumber = memberCardRepository.findByUserId(user.getId())
                .map(MemberCard::getCardNumber)
                .orElse(null);

        UserPrincipal principal = UserPrincipal.from(user);
        String token = jwtService.generateToken(principal, cardNumber);

        return new AuthResponse(
                token,
                "Bearer",
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getRole().getName(),
                cardNumber
        );
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedUsername = request.username().trim();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new DuplicateResourceException("USERNAME_EXISTS", "Username is already taken");
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("EMAIL_EXISTS", "Email is already registered");
        }

        Role readerRole = roleRepository.findByName(RoleName.READER)
                .orElseThrow(() -> new ResourceNotFoundException("ROLE_NOT_FOUND", "Default READER role not found"));

        User user = User.builder()
                .username(normalizedUsername)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .email(normalizedEmail)
                .phone(request.phone() != null ? request.phone().trim() : null)
                .role(readerRole)
                .build();

        User saved = userRepository.save(user);
        UserPrincipal principal = UserPrincipal.from(saved);
        String token = jwtService.generateToken(principal, null);

        return new AuthResponse(
                token,
                "Bearer",
                saved.getId(),
                saved.getUsername(),
                saved.getFullName(),
                saved.getEmail(),
                saved.getRole().getName(),
                null
        );
    }
}
