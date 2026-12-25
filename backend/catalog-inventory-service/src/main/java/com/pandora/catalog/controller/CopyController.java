package com.pandora.catalog.controller;

import com.pandora.catalog.domain.enums.CopyStatus;
import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.UpdateCopyStatusRequest;
import com.pandora.catalog.dto.response.BookCopyResponse;
import com.pandora.catalog.dto.response.CopyDetailResponse;
import com.pandora.catalog.service.CopyInventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/copies")
@RequiredArgsConstructor
@Tag(name = "Physical Copies", description = "Barcode lookup and atomic status transitions (S3 Feign & POS)")
public class CopyController {

    private final CopyInventoryService copyInventoryService;

    @GetMapping
    @Operation(summary = "Search physical book copies (LIBRARIAN/ADMIN/INTERNAL)")
    public ResponseEntity<PagedResponse<BookCopyResponse>> searchCopies(
            @RequestParam(required = false) Long bookId,
            @RequestParam(required = false) CopyStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(copyInventoryService.searchCopies(bookId, status, keyword, page, size));
    }

    @GetMapping("/{barcode}")
    @Operation(summary = "Look up physical copy by barcode (Dev 3 Feign & Circulation POS)")
    public ResponseEntity<CopyDetailResponse> getCopyByBarcode(@PathVariable String barcode) {
        return ResponseEntity.ok(copyInventoryService.getCopyByBarcode(barcode));
    }

    @PatchMapping("/{barcode}/status")
    @Operation(summary = "Atomically update physical copy status with optimistic expectedCurrentStatus check")
    public ResponseEntity<CopyDetailResponse> updateCopyStatus(
            @PathVariable String barcode,
            @Valid @RequestBody UpdateCopyStatusRequest request,
            Authentication authentication
    ) {
        boolean isInternalCaller = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_INTERNAL".equals(a.getAuthority()));
        return ResponseEntity.ok(copyInventoryService.updateCopyStatus(barcode, request, isInternalCaller));
    }
}
