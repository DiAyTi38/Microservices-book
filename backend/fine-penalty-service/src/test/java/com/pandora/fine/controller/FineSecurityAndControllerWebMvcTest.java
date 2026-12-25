package com.pandora.fine.controller;

import com.pandora.fine.config.SecurityConfig;
import com.pandora.fine.dto.response.BatchPatronSummaryResponse;
import com.pandora.fine.dto.response.FinePolicyResponse;
import com.pandora.fine.dto.response.JobExecutionLogResponse;
import com.pandora.fine.dto.response.PayBatchFinesResponse;
import com.pandora.fine.dto.response.PayFineResponse;
import com.pandora.fine.dto.response.RevertSettlementResponse;
import com.pandora.fine.dto.response.SettleReturnResponse;
import com.pandora.fine.dto.response.UnpaidSummaryResponse;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.enums.JobStatus;
import com.pandora.fine.enums.JobTriggerType;
import com.pandora.fine.enums.PaymentMethod;
import com.pandora.fine.exception.GlobalExceptionHandler;
import com.pandora.fine.security.InternalApiKeyFilter;
import com.pandora.fine.security.JwtAuthenticationFilter;
import com.pandora.fine.security.JwtService;
import com.pandora.fine.service.FineService;
import com.pandora.fine.service.OverdueScanService;
import com.pandora.fine.service.PaymentService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {FineController.class, PaymentController.class, JobController.class})
@Import({
        SecurityConfig.class,
        InternalApiKeyFilter.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "app.security.jwt-secret=TestJwtSecretKey_MustBeAtLeast_32_Bytes_Long_2026!",
        "app.security.internal-api-secret=TestInternalSecret_2026!"
})
class FineSecurityAndControllerWebMvcTest {

    private static final String JWT_SECRET = "TestJwtSecretKey_MustBeAtLeast_32_Bytes_Long_2026!";
    private static final String INTERNAL_SECRET = "TestInternalSecret_2026!";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FineService fineService;

    @MockitoBean
    private PaymentService paymentService;

    @MockitoBean
    private OverdueScanService overdueScanService;

    private String generateJwt(Long userId, String username, String role, String cardNumber) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        var builder = Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("role", role)
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(3600)));
        if (cardNumber != null) {
            builder.claim("cardNumber", cardNumber);
        }
        return builder.signWith(key).compact();
    }

    @Test
    void shouldRejectUnauthenticatedRequestWith401() throws Exception {
        mockMvc.perform(get("/api/fines/dashboard-stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));
    }

    @Test
    void shouldRejectInvalidInternalSecretWith401InvalidInternalSecret() throws Exception {
        mockMvc.perform(get("/api/fines/patron/5/unpaid-summary")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, "wrong-secret"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INTERNAL_SECRET"));
    }

    @Test
    void shouldAllowValidInternalSecretOnUnpaidSummary() throws Exception {
        when(fineService.getUnpaidSummary(eq(5L), any()))
                .thenReturn(new UnpaidSummaryResponse(5L, 1L, 45_000L));

        mockMvc.perform(get("/api/fines/patron/5/unpaid-summary")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patronId").value(5))
                .andExpect(jsonPath("$.unpaidCount").value(1))
                .andExpect(jsonPath("$.totalUnpaidAmount").value(45000));
    }

    @Test
    void shouldForbidReaderFromPayingFineOrTriggeringJob() throws Exception {
        String readerJwt = generateJwt(5L, "reader4", "READER", "PDR-2026-0004");

        mockMvc.perform(post("/api/fines/1/pay")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        mockMvc.perform(post("/api/fines/jobs/overdue-scan/trigger")
                        .header("Authorization", "Bearer " + readerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
    }

    @Test
    void shouldAllowLibrarianToPayFineBatchQueryAndTriggerJob() throws Exception {
        String librarianJwt = generateJwt(1L, "librarian", "LIBRARIAN", null);

        when(paymentService.payFine(eq(1L), any(), any())).thenReturn(new PayFineResponse(
                10L, 1L, 4L, 5L, "PDR-2026-0004", 45_000L, PaymentMethod.CASH,
                "CASH-20261215-ABCD1234", "librarian", OffsetDateTime.now(),
                FineStatus.PAID, 0L, true, null
        ));
        when(fineService.getBatchPatronSummaries(any()))
                .thenReturn(new BatchPatronSummaryResponse(Map.of(2L, 0L, 5L, 45_000L)));
        when(overdueScanService.runOverdueScan(JobTriggerType.MANUAL))
                .thenReturn(new JobExecutionLogResponse(
                        1L, OverdueScanService.JOB_NAME, JobTriggerType.MANUAL,
                        1, 1, 120L, JobStatus.SUCCESS, "ok", OffsetDateTime.now()));

        mockMvc.perform(post("/api/fines/1/pay")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardUnlocked").value(true))
                .andExpect(jsonPath("$.amountPaid").value(45000));

        mockMvc.perform(post("/api/fines/patrons/summary")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronIds\":[2,5]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summaries.2").value(0))
                .andExpect(jsonPath("$.summaries.5").value(45000));

        mockMvc.perform(post("/api/fines/jobs/overdue-scan/trigger")
                        .header("Authorization", "Bearer " + librarianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
    }

    @Test
    void shouldReturn400ValidationErrorWhenPaymentMethodMissing() throws Exception {
        String librarianJwt = generateJwt(1L, "librarian", "LIBRARIAN", null);

        mockMvc.perform(post("/api/fines/1/pay")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.paymentMethod").exists());
    }

    @Test
    void shouldAllowInternalSecretAndForbidReaderOnSnapshotSync() throws Exception {
        String readerJwt = generateJwt(5L, "reader4", "READER", "PDR-2026-0004");

        mockMvc.perform(patch("/api/fines/patron/5/snapshot")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronName\":\"Pham Duc Huy\",\"patronEmail\":\"reader4@gmail.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        when(fineService.syncUnpaidPatronSnapshot(5L, "Pham Duc Huy", "reader4@gmail.com"))
                .thenReturn(1);

        mockMvc.perform(patch("/api/fines/patron/5/snapshot")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, INTERNAL_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patronName\":\"Pham Duc Huy\",\"patronEmail\":\"reader4@gmail.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedFines").value(1));
    }

    @Test
    void shouldAllowInternalSecretAndForbidReaderOnSettleLost() throws Exception {
        String readerJwt = generateJwt(5L, "reader4", "READER", "PDR-2026-0004");
        String payload = """
                {
                  "loanId": 4,
                  "patronId": 5,
                  "cardNumber": "PDR-2026-0004",
                  "patronName": "Pham Duc Huy",
                  "patronEmail": "reader4@pandora.local",
                  "bookTitle": "Designing Data-Intensive Applications",
                  "copyBarcode": "BC-0005",
                  "dueDate": "2026-12-01",
                  "lostDate": "2026-12-10",
                  "replacementFee": 150000
                }
                """;

        mockMvc.perform(post("/api/fines/settle-lost")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        when(fineService.settleLost(any())).thenReturn(new SettleReturnResponse(1L, 4L, 9, 195_000L, "UNPAID"));

        mockMvc.perform(post("/api/fines/settle-lost")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, INTERNAL_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(195000))
                .andExpect(jsonPath("$.status").value("UNPAID"));
    }

    @Test
    void shouldAllowLibrarianAndForbidReaderOnPayBatchFines() throws Exception {
        String readerJwt = generateJwt(5L, "reader4", "READER", "PDR-2026-0004");
        String librarianJwt = generateJwt(1L, "librarian", "LIBRARIAN", null);
        String payload = "{\"fineIds\":[1,2],\"paymentMethod\":\"VIETQR\",\"referenceCode\":\"FT2635812345\"}";

        mockMvc.perform(post("/api/fines/pay-batch")
                        .header("Authorization", "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        when(paymentService.payBatchFines(any(), any())).thenReturn(new PayBatchFinesResponse(
                25L, List.of(1L, 2L), List.of(4L, 8L), 5L, "PDR-2026-0004", 75_000L, 2,
                PaymentMethod.VIETQR, "FT2635812345", "librarian", OffsetDateTime.now(),
                0L, true, null
        ));

        mockMvc.perform(post("/api/fines/pay-batch")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidCount").value(2))
                .andExpect(jsonPath("$.totalAmountPaid").value(75000))
                .andExpect(jsonPath("$.referenceCode").value("FT2635812345"))
                .andExpect(jsonPath("$.cardUnlocked").value(true));

        mockMvc.perform(post("/api/fines/pay-batch")
                        .header("Authorization", "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fineIds\":[],\"paymentMethod\":\"VIETQR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.fineIds").exists());
    }

    @Test
    void shouldExposeFinePolicyAndRestrictRevertSettlementToInternal_M1_M4() throws Exception {
        String librarianJwt = generateJwt(1L, "librarian", "LIBRARIAN", null);
        when(fineService.getPolicy()).thenReturn(new FinePolicyResponse(3, 4, 5_000L, 90, 450_000L));

        mockMvc.perform(get("/api/fines/policy")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gracePeriodDays").value(3))
                .andExpect(jsonPath("$.dailyRate").value(5000));

        mockMvc.perform(post("/api/fines/revert-settlement/4")
                        .header("Authorization", "Bearer " + librarianJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        when(fineService.revertSettlement(4L))
                .thenReturn(new RevertSettlementResponse(4L, 1L, "REVERTED_RETURNED_DATE", false));

        mockMvc.perform(post("/api/fines/revert-settlement/4")
                        .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("REVERTED_RETURNED_DATE"));
    }
}
