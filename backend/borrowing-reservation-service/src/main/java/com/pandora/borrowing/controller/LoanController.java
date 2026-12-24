package com.pandora.borrowing.controller;

import com.pandora.borrowing.domain.enums.LoanStatus;
import com.pandora.borrowing.dto.common.PagedResponse;
import com.pandora.borrowing.dto.request.UpdatePatronSnapshotRequest;
import com.pandora.borrowing.dto.response.LoanFeedItemResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import com.pandora.borrowing.dto.response.PatronLoanSummaryResponse;
import com.pandora.borrowing.security.AuthenticatedPrincipal;
import com.pandora.borrowing.service.BorrowingConstants;
import com.pandora.borrowing.service.LoanQueryAndRenewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Validated
@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
@Tag(name = "Loans & Internal Feeds", description = "Patron loans, online renewal, POS lookups, and internal S4/S5 feeds")
public class LoanController {

    private final LoanQueryAndRenewService loanQueryAndRenewService;

    @PostMapping("/{id}/renew")
    @Operation(summary = "Renew an active loan online (+14 days, max 2 renewals)")
    public ResponseEntity<LoanResponse> renewLoan(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal AuthenticatedPrincipal principal
    ) {
        return ResponseEntity.ok(loanQueryAndRenewService.renewLoan(id, principal));
    }

    @GetMapping("/patron/{patronId}")
    @Operation(summary = "List paginated loans for a patron (IDOR protected for READER)")
    public ResponseEntity<PagedResponse<LoanResponse>> getPatronLoans(
            @PathVariable("patronId") Long patronId,
            @RequestParam(name = "status", required = false) LoanStatus status,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size,
            @AuthenticationPrincipal AuthenticatedPrincipal principal
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(loanQueryAndRenewService.getPatronLoans(patronId, status, pageable, principal));
    }

    @GetMapping("/patron/{patronId}/summary")
    @Operation(summary = "Get active loan KPI summary for a patron (Mobile screen 2)")
    public ResponseEntity<PatronLoanSummaryResponse> getPatronLoanSummary(
            @PathVariable("patronId") Long patronId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal
    ) {
        return ResponseEntity.ok(loanQueryAndRenewService.getPatronLoanSummary(patronId, principal));
    }

    @GetMapping("/by-copy/{barcode}")
    @Operation(summary = "Lookup active loan by physical copy barcode (POS)")
    public ResponseEntity<LoanResponse> getActiveLoanByCopyBarcode(
            @PathVariable("barcode") String barcode
    ) {
        return ResponseEntity.ok(loanQueryAndRenewService.getActiveLoanByCopyBarcode(barcode));
    }

    @GetMapping
    @Operation(summary = "Search loans with pagination for POS staff")
    public ResponseEntity<PagedResponse<LoanResponse>> searchLoans(
            @RequestParam(name = "cardNumber", required = false) String cardNumber,
            @RequestParam(name = "status", required = false) LoanStatus status,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(loanQueryAndRenewService.searchLoans(cardNumber, status, pageable));
    }

    @GetMapping("/overdue")
    @Operation(summary = "Internal feed for S4: list active loans overdue by at least minDaysLate days")
    public ResponseEntity<List<LoanFeedItemResponse>> getOverdueLoans(
            @RequestParam(name = "minDaysLate", defaultValue = "" + BorrowingConstants.CARD_LOCK_THRESHOLD_DAYS)
            @Min(1) int minDaysLate
    ) {
        return ResponseEntity.ok(loanQueryAndRenewService.getOverdueLoans(minDaysLate));
    }

    @GetMapping("/due-soon")
    @Operation(summary = "Internal feed for S5: list active loans due in exactly N days (default 2)")
    public ResponseEntity<List<LoanFeedItemResponse>> getDueSoonLoans(
            @RequestParam(name = "days", defaultValue = "" + BorrowingConstants.DUE_SOON_REMINDER_DAYS)
            @Min(0) int days
    ) {
        return ResponseEntity.ok(loanQueryAndRenewService.getDueSoonLoans(days));
    }

    @PatchMapping("/patron/{patronId}/snapshot")
    @Operation(summary = "Internal sync from S1: refresh patronName and patronEmail on active loans")
    public ResponseEntity<Map<String, Object>> syncActivePatronSnapshot(
            @PathVariable("patronId") Long patronId,
            @Valid @RequestBody UpdatePatronSnapshotRequest request
    ) {
        int updatedLoans = loanQueryAndRenewService.syncActivePatronSnapshot(
                patronId,
                request.patronName(),
                request.patronEmail()
        );
        return ResponseEntity.ok(Map.of(
                "patronId", patronId,
                "updatedLoans", updatedLoans
        ));
    }
}
