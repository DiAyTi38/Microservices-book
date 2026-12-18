package com.pandora.fine.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pandora.fine.exception.CardExpiredException;
import com.pandora.fine.exception.CardNotFoundException;
import com.pandora.fine.security.InternalApiKeyFilter;
import feign.Request;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FeignConfigTest {

    private final FeignConfig feignConfig = new FeignConfig();

    @Test
    void shouldAttachInternalSecretHeaderOnEveryFeignRequest() {
        RequestInterceptor interceptor = feignConfig.internalSecretFeignInterceptor("MyInternalSecret_2026!");
        RequestTemplate template = new RequestTemplate();

        interceptor.apply(template);

        Collection<String> headerValues = template.headers().get(InternalApiKeyFilter.INTERNAL_SECRET_HEADER);
        assertThat(headerValues).containsExactly("MyInternalSecret_2026!");
    }

    @Test
    void shouldDecode422CardExpiredErrorIntoCardExpiredException() {
        ErrorDecoder decoder = feignConfig.feignErrorDecoder(new ObjectMapper());
        String jsonBody = """
                {
                  "status": 422,
                  "errorCode": "CARD_EXPIRED_CANNOT_ACTIVATE",
                  "message": "Card PDR-2026-0005 is expired"
                }
                """;
        Request request = Request.create(
                Request.HttpMethod.PATCH,
                "http://localhost:8081/api/cards/PDR-2026-0005/status",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null
        );
        Response response = Response.builder()
                .status(422)
                .reason("Unprocessable Entity")
                .request(request)
                .headers(Map.of())
                .body(jsonBody, StandardCharsets.UTF_8)
                .build();

        Exception decoded = decoder.decode("IdentityServiceClient#updateCardStatus(String,CardStatusUpdateRequest)", response);

        assertThat(decoded).isInstanceOf(CardExpiredException.class);
        assertThat(((CardExpiredException) decoded).getErrorCode()).isEqualTo("CARD_EXPIRED_CANNOT_ACTIVATE");
    }

    @Test
    void shouldDecode404CardNotFoundErrorIntoCardNotFoundException() {
        ErrorDecoder decoder = feignConfig.feignErrorDecoder(new ObjectMapper());
        String jsonBody = """
                {
                  "status": 404,
                  "errorCode": "CARD_NOT_FOUND",
                  "message": "Member card not found: PDR-2026-9999"
                }
                """;
        Request request = Request.create(
                Request.HttpMethod.PATCH,
                "http://localhost:8081/api/cards/PDR-2026-9999/status",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null
        );
        Response response = Response.builder()
                .status(404)
                .reason("Not Found")
                .request(request)
                .headers(Map.of())
                .body(jsonBody, StandardCharsets.UTF_8)
                .build();

        Exception decoded = decoder.decode("IdentityServiceClient#updateCardStatus(String,CardStatusUpdateRequest)", response);

        assertThat(decoded).isInstanceOf(CardNotFoundException.class);
        assertThat(((CardNotFoundException) decoded).getErrorCode()).isEqualTo("CARD_NOT_FOUND");
    }
}
