package com.pandora.notification.client;

import com.pandora.notification.client.dto.DueSoonLoanDto;
import com.pandora.notification.config.FeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(
        name = "borrowing-reservation-service",
        url = "${app.services.borrowing-url}",
        configuration = FeignConfig.class
)
public interface BorrowingClient {

    @GetMapping("/api/loans/due-soon")
    List<DueSoonLoanDto> getDueSoonLoans(@RequestParam("days") int days);
}
