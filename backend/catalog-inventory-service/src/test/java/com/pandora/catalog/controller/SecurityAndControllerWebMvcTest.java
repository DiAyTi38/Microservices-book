package com.pandora.catalog.controller;

import com.pandora.catalog.config.SecurityConfig;
import com.pandora.catalog.config.TimeConfig;
import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.response.BookResponse;
import com.pandora.catalog.dto.response.CatalogStatsResponse;
import com.pandora.catalog.dto.response.CopyDetailResponse;
import com.pandora.catalog.exception.GlobalExceptionHandler;
import com.pandora.catalog.security.InternalApiKeyFilter;
import com.pandora.catalog.security.JwtAuthenticationFilter;
import com.pandora.catalog.security.JwtService;
import com.pandora.catalog.service.BookCatalogService;
import com.pandora.catalog.service.CopyInventoryService;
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
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {BookController.class, CopyController.class})
@Import({
        SecurityConfig.class,
        InternalApiKeyFilter.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        TimeConfig.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "app.security.jwt-secret=TestJwtSecretKey_MustBeAtLeast32CharactersLong_2026!",
        "app.security.internal-api-secret=TestInternalSecret_2026!"
})
class SecurityAndControllerWebMvcTest {

    private static final String JWT_SECRET = "TestJwtSecretKey_MustBeAtLeast32CharactersLong_2026!";
    private static final String INTERNAL_SECRET = "TestInternalSecret_2026!";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookCatalogService bookCatalogService;

    @MockitoBean
    private CopyInventoryService copyInventoryService;

    @Test
    void publicBookSearchWorksWithoutAuthentication() throws Exception {
        when(bookCatalogService.searchBooks(any(), any(), any(), anyBoolean(), anyInt(), anyInt(), any(), any()))
                .thenReturn(new PagedResponse<>(List.of(), 0, 20, 0L, 0));

        mockMvc.perform(get("/api/books/search?keyword=java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.page").value(0));
    }

    @Test
    void readerCannotAccessBookStatsOrCreateBook() throws Exception {
        String readerJwt = buildJwt("reader1", 2L, "READER", "PDR-2026-0001");

        mockMvc.perform(get("/api/books/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));

        mockMvc.perform(post("/api/books")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + readerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn\":\"9780000000001\",\"title\":\"Test\",\"authorId\":1,\"categoryId\":1,\"ddcCode\":\"005.1\",\"shelfLocation\":\"Shelf 1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
    }

    @Test
    void librarianCanViewStatsAndCreateBook() throws Exception {
        String librarianJwt = buildJwt("librarian", 1L, "LIBRARIAN", null);
        when(bookCatalogService.getCatalogStats()).thenReturn(new CatalogStatsResponse(10, 30, 23, 4, 2, 1, 0, 1));
        when(bookCatalogService.createBook(any())).thenReturn(new BookResponse(
                11L, "9780134494166", "Clean Architecture", null,
                2L, "Robert C. Martin", 1L, "Công nghệ phần mềm", "cong-nghe-phan-mem",
                "Prentice Hall", 2017, "005.12", "Floor 2 / Tech / Shelf 01",
                null, null, false, 2, 2, 0, 0, false, null, null
        ));

        mockMvc.perform(get("/api/books/stats")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTitles").value(10))
                .andExpect(jsonPath("$.totalCopies").value(30));

        mockMvc.perform(post("/api/books")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn\":\"9780134494166\",\"title\":\"Clean Architecture\",\"authorId\":2,\"categoryId\":1,\"ddcCode\":\"005.12\",\"shelfLocation\":\"Floor 2 / Tech / Shelf 01\",\"initialCopies\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.totalCopies").value(2));
    }

    @Test
    void invalidInternalSecretOnCopyLookupReturns401() throws Exception {
        mockMvc.perform(get("/api/copies/BC-0009")
                        .header("X-Internal-Secret", "WrongSecret"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INTERNAL_SECRET"));
    }

    @Test
    void validInternalSecretCanLookupAndTransitionCopyStatus() throws Exception {
        when(copyInventoryService.getCopyByBarcode("BC-0009")).thenReturn(new CopyDetailResponse(
                9L, "BC-0009", 5L, "9781617294549", "Microservices Patterns",
                "AVAILABLE", "Floor 2 / Tech / Shelf 02"
        ));
        when(copyInventoryService.updateCopyStatus(eq("BC-0009"), any(), eq(true))).thenReturn(new CopyDetailResponse(
                9L, "BC-0009", 5L, "9781617294549", "Microservices Patterns",
                "BORROWED", "Floor 2 / Tech / Shelf 02"
        ));

        mockMvc.perform(get("/api/copies/BC-0009")
                        .header("X-Internal-Secret", INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.barcode").value("BC-0009"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        mockMvc.perform(patch("/api/copies/BC-0009/status")
                        .header("X-Internal-Secret", INTERNAL_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedCurrentStatus\":\"AVAILABLE\",\"newStatus\":\"BORROWED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BORROWED"));
    }

    @Test
    void malformedJwtReturns401InvalidJwt() throws Exception {
        mockMvc.perform(get("/api/copies/BC-0009")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer bad.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_JWT"));
    }

    @Test
    void forgedJwtClaimingInternalRoleReturns401InvalidJwt() throws Exception {
        String forgedInternalJwt = buildJwt("attacker", 99L, "INTERNAL", null);

        mockMvc.perform(get("/api/copies/BC-0009")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + forgedInternalJwt))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_JWT"));
    }

    @Test
    void validationErrorReturnsStructuredApiErrorResponse() throws Exception {
        String librarianJwt = buildJwt("librarian", 1L, "LIBRARIAN", null);

        mockMvc.perform(post("/api/books")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + librarianJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isbn\":\"\",\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.isbn").exists())
                .andExpect(jsonPath("$.validationErrors.title").exists());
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
