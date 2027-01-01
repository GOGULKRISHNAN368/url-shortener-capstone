package com.gogul.urlshortener.client;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SafeBrowsingThreat(List<String> threatTypes) {
}
