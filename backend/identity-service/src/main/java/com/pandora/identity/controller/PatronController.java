package com.pandora.identity.controller;

import com.pandora.identity.domain.CardStatus;
import com.pandora.identity.dto.PagedResponse;
import com.pandora.identity.dto.PatronStatsResponse;
import com.pandora.identity.dto.PatronSummaryResponse;
import com.pandora.identity.dto.UpdateMyProfileRequest;
import com.pandora.identity.security.UserPrincipal;
import com.pandora.identity.service.PatronService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/patrons")
@RequiredArgsConstructor
@SecurityRequirement(name = "BearerAuth")
@Tag(name = "Patrons", description = "Patron directory, profile, and card status statistics")
public class PatronController {

    private final PatronService patronService;

    @GetMapping
    @Operation(summary = "List/filter patrons with member cards (LIBRARIAN/ADMIN)")
    public ResponseEntity<PagedResponse<PatronSummaryResponse>> getPatrons(
            @RequestParam(name = "status", required = false) CardStatus status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return ResponseEntity.ok(patronService.getPatrons(status, keyword, page, size));
    }

    @GetMapping("/stats")
    @Operation(summary = "Get patron card counts by status (LIBRARIAN/ADMIN)")
    public ResponseEntity<PatronStatsResponse> getStats() {
        return ResponseEntity.ok(patronService.getPatronStats());
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated patron profile and member card")
    public ResponseEntity<PatronSummaryResponse> getMyProfile(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(patronService.getPatronById(principal.getId()));
    }

    @PutMapping("/me")
    @Operation(summary = "Update current authenticated patron profile (fullName, email, phone)")
    public ResponseEntity<PatronSummaryResponse> updateMyProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateMyProfileRequest request) {
        return ResponseEntity.ok(patronService.updateMyProfile(principal.getId(), request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get patron profile and card details by user ID (LIBRARIAN/ADMIN)")
    public ResponseEntity<PatronSummaryResponse> getPatronById(@PathVariable("id") Long id) {
        return ResponseEntity.ok(patronService.getPatronById(id));
    }
}
