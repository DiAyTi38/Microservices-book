package com.pandora.fine.integration.client;

import com.pandora.fine.dto.external.OverdueLoanDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(
        name = "borrowing-reservation-service",
        url = "${app.services.borrowing-url}"
)
public interface BorrowingServiceClient {

    @GetMapping("/api/loans/overdue")
    List<OverdueLoanDto> getOverdueLoans(@RequestParam("minDaysLate") int minDaysLate);
}
