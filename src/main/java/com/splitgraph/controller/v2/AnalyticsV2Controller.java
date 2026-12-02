package com.splitgraph.controller.v2;

import com.splitgraph.dto.v2.AnalyticsDtosV2.CategorySpendPoint;
import com.splitgraph.dto.v2.AnalyticsDtosV2.MonthlySpendPoint;
import com.splitgraph.dto.v2.AnalyticsDtosV2.OverviewAnalyticsResponse;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.AnalyticsService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v2/analytics/groups/{groupId}")
@SecurityRequirement(name = "bearerAuth")
public class AnalyticsV2Controller {

    private final AnalyticsService analyticsService;
    private final GroupAuthorizationService authorizationService;

    public AnalyticsV2Controller(AnalyticsService analyticsService,
                                 GroupAuthorizationService authorizationService) {
        this.analyticsService = analyticsService;
        this.authorizationService = authorizationService;
    }

    @GetMapping("/overview")
    public ResponseEntity<OverviewAnalyticsResponse> overview(@PathVariable Long groupId,
                                                              @RequestParam(required = false) Instant from,
                                                              @RequestParam(required = false) Instant to,
                                                              @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        return ResponseEntity.ok(analyticsService.getGroupAnalytics(groupId, from, to));
    }

    @GetMapping("/monthly")
    public ResponseEntity<List<MonthlySpendPoint>> monthly(@PathVariable Long groupId,
                                                           @RequestParam(required = false) Instant from,
                                                           @RequestParam(required = false) Instant to,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        return ResponseEntity.ok(analyticsService.getGroupAnalytics(groupId, from, to).monthlyTrends());
    }

    @GetMapping("/categories")
    public ResponseEntity<List<CategorySpendPoint>> categories(@PathVariable Long groupId,
                                                               @RequestParam(required = false) Instant from,
                                                               @RequestParam(required = false) Instant to,
                                                               @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        return ResponseEntity.ok(analyticsService.getGroupAnalytics(groupId, from, to).categoryBreakdown());
    }

    @GetMapping("/export/csv")
    public ResponseEntity<byte[]> exportCsv(@PathVariable Long groupId,
                                            @RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        byte[] csv = analyticsService.exportExpensesCsv(groupId, from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=splitgraph-group-" + groupId + ".csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(@PathVariable Long groupId,
                                            @RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to,
                                            @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        byte[] pdf = analyticsService.exportAnalyticsPdf(groupId, from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=splitgraph-analytics-" + groupId + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
