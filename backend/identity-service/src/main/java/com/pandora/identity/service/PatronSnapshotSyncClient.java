package com.pandora.identity.service;

import com.pandora.identity.security.InternalApiKeyFilter;
import com.pandora.identity.security.SecurityProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * Best-effort internal propagator that keeps denormalized patron snapshots (fullName, email)
 * on active loans (S3) and unpaid fines (S4) synchronized whenever a patron edits their profile.
 */
@Slf4j
@Component
public class PatronSnapshotSyncClient {

    private final RestClient restClient;
    private final String borrowingServiceUrl;
    private final String fineServiceUrl;
    private final String internalApiSecret;

    public PatronSnapshotSyncClient(
            @Value("${app.services.borrowing-url:http://localhost:8083}") String borrowingServiceUrl,
            @Value("${app.services.fine-url:http://localhost:8084}") String fineServiceUrl,
            SecurityProperties securityProperties
    ) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
        this.borrowingServiceUrl = trimTrailingSlash(borrowingServiceUrl);
        this.fineServiceUrl = trimTrailingSlash(fineServiceUrl);
        this.internalApiSecret = securityProperties.getInternalApiSecret();
    }

    public void syncBestEffort(Long patronId, String fullName, String email) {
        Map<String, String> payload = Map.of(
                "patronName", fullName,
                "patronEmail", email
        );
        patchBestEffort(
                "borrowing-reservation-service",
                borrowingServiceUrl + "/api/loans/patron/" + patronId + "/snapshot",
                payload
        );
        patchBestEffort(
                "fine-penalty-service",
                fineServiceUrl + "/api/fines/patron/" + patronId + "/snapshot",
                payload
        );
    }

    private void patchBestEffort(String serviceName, String url, Map<String, String> payload) {
        try {
            restClient.patch()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(InternalApiKeyFilter.INTERNAL_SECRET_HEADER, internalApiSecret)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Best-effort patron snapshot sync to {} ({}) failed: {}",
                    serviceName, url, ex.getMessage());
        }
    }

    private String trimTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
