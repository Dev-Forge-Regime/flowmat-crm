package org.myweb.flowmat.crm.flowmat.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.myweb.flowmat.crm.global.BusinessException;
import org.myweb.flowmat.crm.global.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Reads FlowMat's public HTTP API as the caller: the caller's token goes with every request, so FlowMat applies its own access
 * rules. FlowMat's 401, 403 and 404 come back as the same refusals; anything else it answers, or no answer, is a 502.
 */
@Slf4j
@Component
public class FlowMatClient {
    private final RestClient rest;
    private final ObjectMapper mapper;

    public FlowMatClient(RestClient.Builder builder, ObjectMapper mapper,
                         @Value("${flowmat.api.base-url}") String baseUrl,
                         @Value("${flowmat.api.connect-timeout:2s}") Duration connectTimeout,
                         @Value("${flowmat.api.read-timeout:5s}") Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        this.rest = builder.baseUrl(baseUrl).requestFactory(factory).build();
        this.mapper = mapper;
    }

    /** The {@code data} of FlowMat's answer to a GET, as the caller. */
    public JsonNode get(String uriTemplate, Object... variables) {
        String token = CallerToken.current().orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        String body;
        try {
            body = rest.get().uri(uriTemplate, variables)
                .header(HttpHeaders.AUTHORIZATION, token)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(String.class);
        } catch (RestClientResponseException e) {
            throw refusal(e, uriTemplate);
        } catch (ResourceAccessException e) {
            log.warn("FlowMat did not answer GET {}: {}", uriTemplate, e.getMessage());
            throw new BusinessException(ErrorCode.BAD_GATEWAY);
        }
        try {
            JsonNode data = body == null ? null : mapper.readTree(body).path("data");
            if (data == null || data.isMissingNode()) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY);
            }
            return data;
        } catch (IOException e) {
            log.warn("FlowMat answered GET {} with something other than its envelope", uriTemplate);
            throw new BusinessException(ErrorCode.BAD_GATEWAY);
        }
    }

    private BusinessException refusal(RestClientResponseException e, String uriTemplate) {
        String message = message(e);
        return switch (e.getStatusCode().value()) {
            case 401 -> new BusinessException(ErrorCode.UNAUTHORIZED, message);
            case 403 -> new BusinessException(ErrorCode.FORBIDDEN, message);
            case 404 -> new BusinessException(ErrorCode.NOT_FOUND, message);
            default -> {
                log.warn("FlowMat answered GET {} with {}", uriTemplate, e.getStatusCode().value());
                yield new BusinessException(ErrorCode.BAD_GATEWAY);
            }
        };
    }

    private String message(RestClientResponseException e) {
        try {
            JsonNode message = mapper.readTree(e.getResponseBodyAsString()).path("message");
            return message.isTextual() && !message.asText().isBlank() ? message.asText() : null;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }
}
