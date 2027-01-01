package com.gogul.urlshortener.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SafeBrowsingLookupResponse(List<SafeBrowsingThreat> threats) {
}
