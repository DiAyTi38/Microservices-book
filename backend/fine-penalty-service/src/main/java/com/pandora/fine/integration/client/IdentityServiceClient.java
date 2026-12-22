package com.pandora.fine.integration.client;

import com.pandora.fine.dto.external.CardResponse;
import com.pandora.fine.dto.external.CardStatusUpdateRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "identity-service",
        url = "${app.services.identity-url}"
)
public interface IdentityServiceClient {

    @PatchMapping("/api/cards/{cardNo}/status")
    CardResponse updateCardStatus(
            @PathVariable("cardNo") String cardNo,
            @RequestBody CardStatusUpdateRequest request);
}
