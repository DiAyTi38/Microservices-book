package com.pandora.borrowing.controller;

import com.pandora.borrowing.dto.request.CheckinRequest;
import com.pandora.borrowing.dto.request.CheckoutRequest;
import com.pandora.borrowing.dto.request.ReportLostRequest;
import com.pandora.borrowing.dto.response.CheckinResponse;
import com.pandora.borrowing.dto.response.CompensationTaskResponse;
import com.pandora.borrowing.dto.response.LoanResponse;
import com.pandora.borrowing.dto.response.ReportLostResponse;
import com.pandora.borrowing.security.AuthenticatedPrincipal;
import com.pandora.borrowing.service.CirculationService;
import com.pandora.borrowing.service.CompensationOutboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/circulation")
@RequiredArgsConstructor
@Tag(name = "Circulation Desk (POS)", description = "Check-out and Check-in operations for Librarians and Admins")
public class CirculationController {

    private final CirculationService circulationService;
    private final CompensationOutboxService compensationOutboxService;

    @PostMapping("/checkout")
    @Operation(summary = "Check out a physical book copy to a patron")
    public ResponseEntity<LoanResponse> checkout(
            @Valid @RequestBody CheckoutRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal
    ) {
        LoanResponse response = circulationService.checkout(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/checkin")
    @Operation(summary = "Check in (return) a physical book copy at the desk")
    public ResponseEntity<CheckinResponse> checkin(
            @Valid @RequestBody CheckinRequest request
    ) {
        return ResponseEntity.ok(circulationService.checkin(request));
    }

    @PostMapping("/{loanId}/lost")
    @Operation(summary = "Report an active loan as LOST, mark copy LOST in S2, and settle overdue + replacement fine in S4")
    public ResponseEntity<ReportLostResponse> reportLost(
            @PathVariable("loanId") Long loanId,
            @Valid @RequestBody(required = false) ReportLostRequest request
    ) {
        return ResponseEntity.ok(circulationService.reportLost(loanId, request));
    }

    @GetMapping("/compensations")
    @Operation(summary = "List unresolved (PENDING / DEAD_LETTER) saga compensation tasks (M1, M2)")
    public ResponseEntity<List<CompensationTaskResponse>> listUnresolvedCompensations() {
        return ResponseEntity.ok(compensationOutboxService.listUnresolvedTasks());
    }

    @PostMapping("/compensations/retry")
    @Operation(summary = "Manually trigger immediate retry of all unresolved saga compensation tasks (M1, M2)")
    public ResponseEntity<Map<String, Integer>> retryUnresolvedCompensations() {
        int processed = compensationOutboxService.retryAllUnresolvedNow();
        return ResponseEntity.ok(Map.of("processed", processed));
    }
}
