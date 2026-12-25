package com.pandora.identity.controller;

import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.domain.RoleName;
import com.pandora.identity.dto.CardResponse;
import com.pandora.identity.dto.CardValidationResponse;
import com.pandora.identity.dto.PatronSummaryResponse;
import com.pandora.identity.exception.GlobalExceptionHandler;
import com.pandora.identity.security.InternalApiKeyFilter;
import com.pandora.identity.security.JwtAuthenticationFilter;
import com.pandora.identity.security.JwtService;
import com.pandora.identity.security.SecurityConfig;
import com.pandora.identity.security.SecurityProperties;
import com.pandora.identity.security.UserPrincipal;
import com.pandora.identity.service.AuthService;
import com.pandora.identity.service.CardService;
import com.pandora.identity.service.PatronService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AuthController.class, CardController.class, PatronController.class})
@Import({
        SecurityConfig.class,
        SecurityProperties.class,
        JwtService.class,
        JwtAuthenticationFilter.class,
        InternalApiKeyFilter.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "app.security.jwt-secret=TestJwtSecretKey_MustBeAtLeast_32Bytes_Long_2026!",
        "app.security.jwt-expiration-ms=60000",
        "app.security.internal-api-secret=TestInternalSecret_2026!"
})
class IdentitySecurityWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CardService cardService;

    @MockitoBean
    private PatronService patronService;

    @Test
    void validateCard_withoutCredentials_returns401Json() throws Exception {
        mockMvc.perform(get("/api/cards/PDR-2026-1001/validate"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void validateCard_withInvalidInternalSecret_returns401Json() throws Exception {
        mockMvc.perform(get("/api/cards/PDR-2026-1001/validate")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, "wrong-secret"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INTERNAL_SECRET"));
    }

    @Test
    void validateCard_withValidInternalSecret_returns200() throws Exception {
        when(cardService.validateCard("PDR-2026-1001")).thenReturn(new CardValidationResponse(
                true, "PDR-2026-1001", 2L, "Nguyen Van A", "reader1", "a@pandora.local",
                CardStatus.ACTIVE, LocalDate.now(), LocalDate.now().plusYears(1), null
        ));

        mockMvc.perform(get("/api/cards/PDR-2026-1001/validate")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, "TestInternalSecret_2026!"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.patronId").value(2));
    }

    @Test
    void issueCard_asReaderRole_returns403Forbidden() throws Exception {
        String readerJwt = jwtService.generateToken(
                new UserPrincipal(2L, "reader1", "", "Reader", "r@pandora.local", RoleName.READER),
                null
        );

        mockMvc.perform(post("/api/cards/issue")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":2,\"validityMonths\":12}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
    }

    @Test
    void issueCard_asLibrarianRole_returns201Created() throws Exception {
        String librarianJwt = jwtService.generateToken(
                new UserPrincipal(1L, "librarian", "", "Librarian", "l@pandora.local", RoleName.LIBRARIAN),
                null
        );
        when(cardService.issueCard(any())).thenReturn(new CardResponse(
                1L, "PDR-2026-8899", 2L, "Reader", "r@pandora.local",
                CardStatus.ACTIVE, LocalDate.now(), LocalDate.now().plusMonths(12), null, OffsetDateTime.now()
        ));

        mockMvc.perform(post("/api/cards/issue")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":2,\"validityMonths\":12}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cardNumber").value("PDR-2026-8899"));
    }

    @Test
    void updateCardStatus_withValidInternalSecret_returns200() throws Exception {
        when(cardService.updateCardStatus(eq("PDR-2026-8899"), any(), eq(true))).thenReturn(new CardResponse(
                1L, "PDR-2026-8899", 2L, "Reader", "r@pandora.local",
                CardStatus.LOCKED, LocalDate.now(), LocalDate.now().plusMonths(12), "OVERDUE_FINE", OffsetDateTime.now()
        ));

        mockMvc.perform(patch("/api/cards/PDR-2026-8899/status")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, "TestInternalSecret_2026!")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\",\"lockReason\":\"OVERDUE_FINE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOCKED"))
                .andExpect(jsonPath("$.lockReason").value("OVERDUE_FINE"));
    }

    @Test
    void register_invalidEmail_returns400ValidationFailed() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"ab\",\"password\":\"123\",\"fullName\":\"\",\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.validationErrors.email").exists());
    }

    @Test
    void updateMyProfile_asAuthenticatedReader_returns200() throws Exception {
        String readerJwt = jwtService.generateToken(
                new UserPrincipal(2L, "reader1", "", "Reader", "reader1@pandora.local", RoleName.READER),
                "PDR-2026-0001"
        );
        when(patronService.updateMyProfile(eq(2L), any())).thenReturn(new PatronSummaryResponse(
                2L, "reader1", "Nguyen Minh Anh", "reader1@gmail.com", "0909123456",
                "PDR-2026-0001", CardStatus.ACTIVE, LocalDate.now(), LocalDate.now().plusYears(1), null
        ));

        mockMvc.perform(put("/api/patrons/me")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Nguyen Minh Anh\",\"email\":\"reader1@gmail.com\",\"phone\":\"0909123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("reader1@gmail.com"))
                .andExpect(jsonPath("$.phone").value("0909123456"));
    }

    @Test
    void updateMyProfile_invalidEmail_returns400ValidationFailed() throws Exception {
        String readerJwt = jwtService.generateToken(
                new UserPrincipal(2L, "reader1", "", "Reader", "reader1@pandora.local", RoleName.READER),
                "PDR-2026-0001"
        );

        mockMvc.perform(put("/api/patrons/me")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Nguyen Minh Anh\",\"email\":\"bad-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.validationErrors.email").exists());
    }

    @Test
    void renewCard_forbidsReaderAndAllowsLibrarian_H5() throws Exception {
        String readerJwt = jwtService.generateToken(
                new UserPrincipal(2L, "reader1", "", "Reader", "reader1@pandora.local", RoleName.READER),
                "PDR-2026-0001"
        );
        String librarianJwt = jwtService.generateToken(
                new UserPrincipal(1L, "librarian", "", "Librarian", "l@pandora.local", RoleName.LIBRARIAN),
                null
        );

        mockMvc.perform(post("/api/cards/PDR-2026-0001/renew")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"validityMonths\":12}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        when(cardService.renewCard(eq("PDR-2026-0001"), any())).thenReturn(new CardResponse(
                1L, "PDR-2026-0001", 2L, "Reader", "reader1@pandora.local",
                CardStatus.ACTIVE, LocalDate.now(), LocalDate.now().plusMonths(12), null, OffsetDateTime.now()
        ));

        mockMvc.perform(post("/api/cards/PDR-2026-0001/renew")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"validityMonths\":12}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }
}
