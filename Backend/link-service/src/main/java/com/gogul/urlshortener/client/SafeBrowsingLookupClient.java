package com.gogul.urlshortener.client;

import java.util.List;

import com.gogul.urlshortener.exception.SafeBrowsingProviderException;
import com.gogul.urlshortener.exception.UnsafeUrlException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class SafeBrowsingLookupClient {

    private static final List<String> CHECKED_THREAT_TYPES = List.of("MALWARE", "SOCIAL_ENGINEERING");

    private final RestClient restClient;
    private final String apiKey;

    public SafeBrowsingLookupClient(
            RestClient safeBrowsingRestClient,
            @Value("${app.safe-browsing.api-key:}") String apiKey) {
        this.restClient = safeBrowsingRestClient;
        this.apiKey = apiKey;
    }

    public void checkSafe(String destinationUrl) {
        if (!StringUtils.hasText(apiKey)) {
            throw new SafeBrowsingProviderException(
                    "Safe Browsing is not configured. Set SAFE_BROWSING_API_KEY before creating links.");
        }

        SafeBrowsingLookupResponse response;
        try {
            response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/urls:search")
                            .queryParam("key", apiKey)
                            .queryParam("urls", destinationUrl)
                            .queryParam("alt", "json")
                            .build())
                    .retrieve()
                    .body(SafeBrowsingLookupResponse.class);
        } catch (RestClientResponseException exception) {
            throw mapProviderResponseError(exception.getStatusCode());
        } catch (ResourceAccessException ignored) {
            throw new SafeBrowsingProviderException(
                    "Safe Browsing timed out or could not be reached. Please try again later.");
        } catch (RestClientException ignored) {
            throw new SafeBrowsingProviderException(
                    "Safe Browsing request failed. Please try again later.");
        }

        if (response == null) {
            throw new SafeBrowsingProviderException(
                    "Safe Browsing returned an empty response. Please try again later.");
        }

        if (hasCheckedThreat(response)) {
            throw new UnsafeUrlException(
                    "The destination URL was blocked because it matches a malware or social-engineering threat.");
        }
    }

    private boolean hasCheckedThreat(SafeBrowsingLookupResponse response) {
        if (response.threats() == null) {
            return false;
        }
        return response.threats().stream()
                .flatMap(threat -> threat.threatTypes() == null
                        ? java.util.stream.Stream.empty()
                        : threat.threatTypes().stream())
                .anyMatch(CHECKED_THREAT_TYPES::contains);
    }

    private SafeBrowsingProviderException mapProviderResponseError(HttpStatusCode statusCode) {
        return switch (statusCode.value()) {
            case 401, 403 -> new SafeBrowsingProviderException(
                    "Safe Browsing authentication or permission failed. Check SAFE_BROWSING_API_KEY and API access.");
            case 429 -> new SafeBrowsingProviderException(
                    "Safe Browsing rate limit reached. Please try again later.");
            default -> new SafeBrowsingProviderException(
                    "Safe Browsing rejected or could not complete the safety check. Please try again later.");
        };
    }
}
