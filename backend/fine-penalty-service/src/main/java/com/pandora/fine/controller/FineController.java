package com.pandora.fine.controller;

import com.pandora.fine.common.PagedResponse;
import com.pandora.fine.dto.request.BatchPatronSummaryRequest;
import com.pandora.fine.dto.request.CalculateFineRequest;
import com.pandora.fine.dto.request.SettleLostRequest;
import com.pandora.fine.dto.request.SettleReturnRequest;
import com.pandora.fine.dto.request.UpdatePatronSnapshotRequest;
import com.pandora.fine.dto.request.WaiveFineRequest;
import com.pandora.fine.dto.response.BatchPatronSummaryResponse;
import com.pandora.fine.dto.response.CalculateFineResponse;
import com.pandora.fine.dto.response.DashboardStatsResponse;
import com.pandora.fine.dto.response.FinePolicyResponse;
import com.pandora.fine.dto.response.FineResponse;
import com.pandora.fine.dto.response.RevertSettlementResponse;
import com.pandora.fine.dto.response.SettleReturnResponse;
import com.pandora.fine.dto.response.UnpaidSummaryResponse;
import com.pandora.fine.dto.response.WaiveFineResponse;
import com.pandora.fine.enums.FineStatus;
import com.pandora.fine.service.FineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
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

@RestController
@RequestMapping("/api/fines")
@RequiredArgsConstructor
@Tag(name = "Fines & Penalties", description = "Overdue fine calculation, settlement, patron queries, and dashboard stats")
public class FineController {

    private final FineService fineService;

    @GetMapping("/policy")
    @Operation(summary = "Get active fine policy parameters (single source of truth for S3 & UI)")
    public FinePolicyResponse getPolicy() {
        return fineService.getPolicy();
    }

    @PostMapping("/calculate")
    @Operation(summary = "Preview overdue fine calculation (3-day grace, 5,000 VND/day, 90-day cap)")
    public CalculateFineResponse calculateFine(@Valid @RequestBody CalculateFineRequest request) {
        return fineService.calculatePreview(request);
    }

    @PostMapping("/settle-return")
    @Operation(summary = "Synchronously settle and freeze fine when an overdue book is checked in before 22:00 (S3 -> S4)")
    public SettleReturnResponse settleReturn(@Valid @RequestBody SettleReturnRequest request) {
        return fineService.settleReturn(request);
    }

    @PostMapping("/settle-lost")
    @Operation(summary = "Synchronously settle overdue fine + replacement fee when a book is reported LOST (S3 -> S4)")
    public SettleReturnResponse settleLost(@Valid @RequestBody SettleLostRequest request) {
        return fineService.settleLost(request);
    }

    @PostMapping("/revert-settlement/{loanId}")
    @Operation(summary = "Internal saga compensation (S3 -> S4): revert uncommitted check-in/report-lost fine settlement")
    public RevertSettlementResponse revertSettlement(@PathVariable Long loanId) {
        return fineService.revertSettlement(loanId);
    }

    @GetMapping("/patron/{patronId}")
    @Operation(summary = "List fines for a patron (enforces ownership for READER role)")
    public List<FineResponse> getPatronFines(
            @PathVariable Long patronId,
            @RequestParam(required = false) FineStatus status,
            Authentication authentication) {
        return fineService.getPatronFines(patronId, status, authentication);
    }

    @GetMapping("/patron/{patronId}/unpaid-summary")
    @Operation(summary = "Get unpaid fine count and total amount for a patron (S3 Check-out/Renew & Mobile)")
    public UnpaidSummaryResponse getPatronUnpaidSummary(
            @PathVariable Long patronId,
            Authentication authentication) {
        return fineService.getUnpaidSummary(patronId, authentication);
    }

    @PostMapping("/patrons/summary")
    @Operation(summary = "Batch unpaid fine totals for a list of patron IDs (prevents N+1 requests on Cashier UI)")
    public BatchPatronSummaryResponse getBatchPatronSummaries(
            @Valid @RequestBody BatchPatronSummaryRequest request) {
        return fineService.getBatchPatronSummaries(request.patronIds());
    }

    @GetMapping
    @Operation(summary = "Search fines with pagination and optional filters (status, patronId, cardNumber)")
    public PagedResponse<FineResponse> searchFines(
            @RequestParam(required = false) FineStatus status,
            @RequestParam(required = false) Long patronId,
            @RequestParam(required = false) String cardNumber,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return fineService.searchFines(status, patronId, cardNumber, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get fine details by ID")
    public FineResponse getFineById(@PathVariable Long id) {
        return fineService.getFineById(id);
    }

    @PostMapping("/{id}/waive")
    @Operation(summary = "Waive an unpaid fine and reactivate card if no unpaid fines remain")
    public WaiveFineResponse waiveFine(
            @PathVariable Long id,
            @Valid @RequestBody WaiveFineRequest request,
            Authentication authentication) {
        return fineService.waiveFine(id, request, authentication);
    }

    @GetMapping("/dashboard-stats")
    @Operation(summary = "Get cashier and overdue scanner dashboard statistics")
    public DashboardStatsResponse getDashboardStats() {
        return fineService.getDashboardStats();
    }

    @PatchMapping("/patron/{patronId}/snapshot")
    @Operation(summary = "Internal sync from S1: refresh patronName and patronEmail on unpaid fines")
    public Map<String, Object> syncUnpaidPatronSnapshot(
            @PathVariable Long patronId,
            @Valid @RequestBody UpdatePatronSnapshotRequest request) {
        int updatedFines = fineService.syncUnpaidPatronSnapshot(
                patronId,
                request.patronName(),
                request.patronEmail()
        );
        return Map.of(
                "patronId", patronId,
                "updatedFines", updatedFines
        );
    }
}
