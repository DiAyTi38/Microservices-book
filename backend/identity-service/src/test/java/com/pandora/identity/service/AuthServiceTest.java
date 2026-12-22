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
import com.pandora.identity.repository.MemberCardRepository;
import com.pandora.identity.repository.RoleRepository;
import com.pandora.identity.repository.UserRepository;
import com.pandora.identity.security.JwtService;
import com.pandora.identity.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberCardRepository memberCardRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    @Test
    void login_success_returnsTokenAndCardNumber() {
        Role role = Role.builder().id(1L).name(RoleName.READER).build();
        User user = User.builder()
                .id(10L)
                .username("reader1")
                .passwordHash("hashed")
                .fullName("Nguyen Van A")
                .email("a@pandora.local")
                .role(role)
                .build();
        MemberCard card = MemberCard.builder().cardNumber("PDR-2026-1001").user(user).build();

        when(userRepository.findByUsername("reader1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Secret@123", "hashed")).thenReturn(true);
        when(memberCardRepository.findByUserId(10L)).thenReturn(Optional.of(card));
        when(jwtService.generateToken(any(UserPrincipal.class), eq("PDR-2026-1001"))).thenReturn("jwt-token");

        AuthResponse response = authService.login(new LoginRequest("reader1", "Secret@123"));

        assertEquals("jwt-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(10L, response.userId());
        assertEquals(RoleName.READER, response.role());
        assertEquals("PDR-2026-1001", response.cardNumber());
    }

    @Test
    void login_wrongPassword_throwsInvalidCredentials() {
        Role role = Role.builder().id(1L).name(RoleName.READER).build();
        User user = User.builder().id(10L).username("reader1").passwordHash("hashed").role(role).build();
        when(userRepository.findByUsername("reader1")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("reader1", "wrong")));
    }

    @Test
    void login_unknownUsername_throwsInvalidCredentials() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("missing", "Secret@123")));
    }

    @Test
    void register_success_createsReaderWithEncodedPassword() {
        Role readerRole = Role.builder().id(1L).name(RoleName.READER).build();
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("new@pandora.local")).thenReturn(false);
        when(roleRepository.findByName(RoleName.READER)).thenReturn(Optional.of(readerRole));
        when(passwordEncoder.encode("Secret@123")).thenReturn("encoded-pass");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(jwtService.generateToken(any(UserPrincipal.class), isNull())).thenReturn("new-jwt");

        AuthResponse response = authService.register(
                new RegisterRequest("newuser", "Secret@123", "Tran Thi B", "NEW@pandora.local", "0901234567"));

        assertEquals("new-jwt", response.accessToken());
        assertEquals(99L, response.userId());
        assertEquals("new@pandora.local", response.email());
        assertEquals(RoleName.READER, response.role());
        assertNull(response.cardNumber());
    }

    @Test
    void register_duplicateUsername_throwsConflict() {
        when(userRepository.existsByUsername("taken")).thenReturn(true);

        assertThrows(DuplicateResourceException.class,
                () -> authService.register(new RegisterRequest("taken", "Secret@123", "A", "a@b.com", null)));
        verify(userRepository, never()).save(any());
    }
}
