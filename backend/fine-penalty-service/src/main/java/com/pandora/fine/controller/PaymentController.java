package com.pandora.fine.controller;

import com.pandora.fine.dto.request.PayFineRequest;
import com.pandora.fine.dto.response.PayFineResponse;
import com.pandora.fine.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/fines")
@RequiredArgsConstructor
@Tag(name = "Cashier Payments", description = "Cashier Desk fine collection (CASH / VIETQR) and safe card reactivation")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/{id}/pay")
    @Operation(summary = "Collect fine payment (CASH/VIETQR) and reactivate card when patron's unpaid count reaches 0")
    public PayFineResponse payFine(
            @PathVariable Long id,
            @Valid @RequestBody PayFineRequest request,
            Authentication authentication) {
        return paymentService.payFine(id, request, authentication);
    }
}
