package com.gogul.urlshortener.dto;

import java.util.List;

public record LinkAnalyticsResponse(
        AnalyticsOverviewResponse overview,
        List<AnalyticsPointResponse> timeline,
        List<AnalyticsBreakdownResponse> devices,
        List<AnalyticsBreakdownResponse> browsers,
        List<AnalyticsBreakdownResponse> operatingSystems,
        List<AnalyticsBreakdownResponse> locations,
        List<AnalyticsBreakdownResponse> referrers,
        List<AnalyticsBreakdownResponse> trafficTypes) {
}
