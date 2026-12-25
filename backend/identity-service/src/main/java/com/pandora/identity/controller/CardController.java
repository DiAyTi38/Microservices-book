package com.pandora.identity.controller;

import com.pandora.identity.dto.CardResponse;
import com.pandora.identity.dto.CardValidationResponse;
import com.pandora.identity.dto.IssueCardRequest;
import com.pandora.identity.dto.RenewCardRequest;
import com.pandora.identity.dto.UpdateCardStatusRequest;
import com.pandora.identity.service.CardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cards")
@RequiredArgsConstructor
@Tag(name = "Member Cards", description = "Member card issuance, validation, renewal, and lock/unlock lifecycle")
public class CardController {

    private final CardService cardService;

    @PostMapping("/issue")
    @Operation(
            summary = "Issue a new member card for a patron (LIBRARIAN/ADMIN)",
            security = @SecurityRequirement(name = "BearerAuth")
    )
    public ResponseEntity<CardResponse> issueCard(@Valid @RequestBody IssueCardRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cardService.issueCard(request));
    }

    @GetMapping("/{cardNo}/validate")
    @Operation(
            summary = "Validate a member card (<50ms, INTERNAL or LIBRARIAN)",
            security = {
                    @SecurityRequirement(name = "InternalSecret"),
                    @SecurityRequirement(name = "BearerAuth")
            }
    )
    public ResponseEntity<CardValidationResponse> validateCard(@PathVariable("cardNo") String cardNo) {
        return ResponseEntity.ok(cardService.validateCard(cardNo));
    }

    @PatchMapping("/{cardNo}/status")
    @Operation(
            summary = "Lock, unlock, or expire a member card (INTERNAL or LIBRARIAN)",
            security = {
                    @SecurityRequirement(name = "InternalSecret"),
                    @SecurityRequirement(name = "BearerAuth")
            }
    )
    public ResponseEntity<CardResponse> updateCardStatus(@PathVariable("cardNo") String cardNo,
                                                         @Valid @RequestBody UpdateCardStatusRequest request,
                                                         Authentication authentication) {
        boolean isInternalCaller = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_INTERNAL".equals(a.getAuthority()));
        return ResponseEntity.ok(cardService.updateCardStatus(cardNo, request, isInternalCaller));
    }

    @PostMapping("/{cardNo}/renew")
    @Operation(
            summary = "Renew member card expiry date by N months (LIBRARIAN/ADMIN, blocked when unpaid fine locks exist)",
            security = @SecurityRequirement(name = "BearerAuth")
    )
    public ResponseEntity<CardResponse> renewCard(@PathVariable("cardNo") String cardNo,
                                                  @Valid @RequestBody(required = false) RenewCardRequest request) {
        return ResponseEntity.ok(cardService.renewCard(cardNo, request));
    }
}
