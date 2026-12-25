package com.pandora.borrowing.controller;

import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.config.SecurityConfig;
import com.pandora.borrowing.domain.enums.LoanEffectiveState;
import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.common.PagedResponse;
import com.pandora.borrowing.dto.response.LoanFeedItemResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import com.pandora.borrowing.dto.response.ReportLostResponse;
import com.pandora.borrowing.exception.GlobalExceptionHandler;
import com.pandora.borrowing.security.InternalApiKeyFilter;
import com.pandora.borrowing.security.JwtAuthenticationFilter;
import com.pandora.borrowing.security.JwtService;
import com.pandora.borrowing.service.CirculationService;
import com.pandora.borrowing.service.CompensationOutboxService;
import com.pandora.borrowing.service.LoanQueryAndRenewService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {CirculationController.class, LoanController.class})
@Import({
        SecurityConfig.class,
        InternalApiKeyFilter.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "app.security.jwt-secret=TestJwtSecretKey_AtLeast_32_Characters_Long_2026!",
        "app.security.internal-api-secret=TestInternalSecret_2026!"
})
class SecurityAndControllerWebMvcTest {

    private static final String JWT_SECRET = "TestJwtSecretKey_AtLeast_32_Characters_Long_2026!";
    private static final String INTERNAL_SECRET = "TestInternalSecret_2026!";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CirculationService circulationService;

    @MockitoBean
    private CompensationOutboxService compensationOutboxService;

    @MockitoBean
    private LoanQueryAndRenewService loanQueryAndRenewService;

    @Test
    void readerCannotCallCheckoutEndpoint() throws Exception {
        String readerJwt = buildJwt("reader1", 2L, "READER", "PDR-2026-0001");

        mockMvc.perform(post("/api/circulation/checkout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"PDR-2026-0001\",\"copyBarcode\":\"BC-0009\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
    }

    @Test
    void librarianCanCheckoutBook() throws Exception {
        String librarianJwt = buildJwt("librarian", 1L, "LIBRARIAN", null);
        when(circulationService.checkout(any(), any())).thenReturn(new LoanResponse(
                10L, 2L, "PDR-2026-0001", "Nguyen Minh Anh", "reader1@pandora.local",
                5L, "BC-0009", "Microservices Patterns", LoanStatus.ACTIVE, LoanEffectiveState.ON_TIME,
                LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 29), null,
                0, 2, 0L, 0L, true, "librarian", null, null
        ));

        mockMvc.perform(post("/api/circulation/checkout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardNumber\":\"PDR-2026-0001\",\"copyBarcode\":\"BC-0009\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.copyBarcode").value("BC-0009"));
    }

    @Test
    void invalidInternalSecretIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/loans/overdue")
                        .header("X-Internal-Secret", "WrongSecret"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INTERNAL_SECRET"));
    }

    @Test
    void validInternalSecretCanAccessOverdueFeed() throws Exception {
        when(loanQueryAndRenewService.getOverdueLoans(4)).thenReturn(List.of(
                new LoanFeedItemResponse(
                        4L, 5L, "PDR-2026-0004", "Pham Duc Huy", "reader4@pandora.local",
                        3L, "BC-0005", "Designing Data-Intensive Applications",
                        LocalDate.of(2026, 11, 22), LocalDate.of(2026, 12, 6), 9L
                )
        ));

        mockMvc.perform(get("/api/loans/overdue?minDaysLate=4")
                        .header("X-Internal-Secret", INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].loanId").value(4))
                .andExpect(jsonPath("$[0].daysLate").value(9));
    }

    @Test
    void readerCanFetchOwnLoansWithValidJwt() throws Exception {
        String readerJwt = buildJwt("reader1", 2L, "READER", "PDR-2026-0001");
        when(loanQueryAndRenewService.getPatronLoans(eq(2L), any(), any(), any()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0L, 0));

        mockMvc.perform(get("/api/loans/patron/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    void malformedJwtReturns401InvalidJwt() throws Exception {
        mockMvc.perform(get("/api/loans/patron/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_JWT"));
    }

    @Test
    void validationErrorReturnsStructuredApiErrorResponse() throws Exception {
        String librarianJwt = buildJwt("librarian", 1L, "LIBRARIAN", null);

        mockMvc.perform(post("/api/circulation/checkin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"copyBarcode\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.copyBarcode").exists());
    }

    @Test
    void syncActivePatronSnapshotRequiresInternalSecret() throws Exception {
        String readerJwt = buildJwt("reader1", 2L, "READER", "PDR-2026-0001");

        mockMvc.perform(patch("/api/loans/patron/2/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronName\":\"Nguyen Minh Anh\",\"patronEmail\":\"reader1@gmail.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        when(loanQueryAndRenewService.syncActivePatronSnapshot(2L, "Nguyen Minh Anh", "reader1@gmail.com"))
                .thenReturn(1);

        mockMvc.perform(patch("/api/loans/patron/2/snapshot")
                        .header("X-Internal-Secret", INTERNAL_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronName\":\"Nguyen Minh Anh\",\"patronEmail\":\"reader1@gmail.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedLoans").value(1));
    }

    @Test
    void reportLostRequiresLibrarianOrAdminRole() throws Exception {
        String readerJwt = buildJwt("reader4", 5L, "READER", "PDR-2026-0004");
        mockMvc.perform(post("/api/circulation/4/lost")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replacementFee\":150000}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        String librarianJwt = buildJwt("librarian", 1L, "LIBRARIAN", null);
        LoanResponse lostLoan = new LoanResponse(
                4L, 5L, "PDR-2026-0004", "Pham Duc Huy", "reader4@pandora.local",
                3L, "BC-0005", "Designing Data-Intensive Applications", LoanStatus.LOST, LoanEffectiveState.LOST,
                LocalDate.of(2026, 11, 22), LocalDate.of(2026, 12, 6), null,
                0, 2, 9L, 45_000L, false, "librarian", null, null
        );
        when(circulationService.reportLost(eq(4L), any())).thenReturn(new ReportLostResponse(
                lostLoan, 9L, LoanEffectiveState.OVERDUE, 45_000L, 150_000L, 195_000L, true,
                new SettleReturnResponse(1L, 4L, 9L, 195_000L, "UNPAID")
        ));

        mockMvc.perform(post("/api/circulation/4/lost")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replacementFee\":150000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loan.status").value("LOST"))
                .andExpect(jsonPath("$.totalFineAmount").value(195000));
    }

    @Test
    void compensationEndpointsRequireLibrarianOrAdmin_M2() throws Exception {
        String readerJwt = buildJwt("reader1", 2L, "READER", "PDR-2026-0001");
        String librarianJwt = buildJwt("librarian", 1L, "LIBRARIAN", null);

        mockMvc.perform(get("/api/circulation/compensations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isForbidden());

        when(compensationOutboxService.listUnresolvedTasks()).thenReturn(List.of());
        when(compensationOutboxService.retryAllUnresolvedNow()).thenReturn(2);

        mockMvc.perform(get("/api/circulation/compensations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(post("/api/circulation/compensations/retry")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(2));
    }

    private String buildJwt(String sub, Long userId, String role, String cardNumber) {
        var builder = Jwts.builder()
                .subject(sub)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)));
        if (cardNumber != null) {
            builder.claim("cardNumber", cardNumber);
        }
        return builder.compact();
    }
}
