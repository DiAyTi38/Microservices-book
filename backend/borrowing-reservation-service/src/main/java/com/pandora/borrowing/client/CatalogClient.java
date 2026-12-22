package com.pandora.borrowing.client;

import com.pandora.borrowing.client.dto.CopyDetailResponse;
import com.pandora.borrowing.client.dto.UpdateCopyStatusRequest;
import com.pandora.borrowing.config.FeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(
        name = "catalog-inventory-service",
        url = "${app.services.catalog-url}",
        configuration = FeignConfig.class
)
public interface CatalogClient {

    @GetMapping("/api/copies/{barcode}")
    CopyDetailResponse getCopyByBarcode(@PathVariable("barcode") String barcode);

    @PatchMapping("/api/copies/{barcode}/status")
    CopyDetailResponse updateCopyStatus(
            @PathVariable("barcode") String barcode,
            @RequestBody UpdateCopyStatusRequest request
    );
}
