package com.pandora.borrowing.client;

import com.pandora.borrowing.client.dto.CardValidationResponse;
import com.pandora.borrowing.config.FeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(
        name = "identity-service",
        url = "${app.services.identity-url}",
        configuration = FeignConfig.class
)
public interface IdentityClient {

    @GetMapping("/api/cards/{cardNo}/validate")
    CardValidationResponse validateCard(@PathVariable("cardNo") String cardNo);
}
