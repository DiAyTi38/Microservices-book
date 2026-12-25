package com.pandora.borrowing.client;

import com.pandora.borrowing.client.dto.FinePolicyResponse;
import com.pandora.borrowing.client.dto.RevertSettlementResponse;
import com.pandora.borrowing.client.dto.SettleLostRequest;
import com.pandora.borrowing.client.dto.SettleReturnRequest;
import com.pandora.borrowing.client.dto.SettleReturnResponse;
import com.pandora.borrowing.client.dto.UnpaidFineSummaryResponse;
import com.pandora.borrowing.config.FeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "fine-penalty-service",
        url = "${app.services.fine-url}",
        configuration = FeignConfig.class
)
public interface FineClient {

    @GetMapping("/api/fines/policy")
    FinePolicyResponse getPolicy();

    @GetMapping("/api/fines/patron/{patronId}/unpaid-summary")
    UnpaidFineSummaryResponse getUnpaidSummary(@PathVariable("patronId") Long patronId);

    @PostMapping("/api/fines/settle-return")
    SettleReturnResponse settleReturn(@RequestBody SettleReturnRequest request);

    @PostMapping("/api/fines/settle-lost")
    SettleReturnResponse settleLost(@RequestBody SettleLostRequest request);

    @PostMapping("/api/fines/revert-settlement/{loanId}")
    RevertSettlementResponse revertSettlement(@PathVariable("loanId") Long loanId);
}
