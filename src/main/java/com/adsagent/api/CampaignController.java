package com.adsagent.api;

import com.adsagent.domain.campaign.CampaignEntity;
import com.adsagent.domain.campaign.CampaignService;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/campaigns")
@Validated
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createCampaign(
        @RequestHeader("tenant-id") String tenantId,
        @RequestBody CreateCampaignRequest request
    ) {
        CampaignEntity campaign = campaignService.createCampaign(
            tenantId,
            new CampaignService.CreateCampaignCommand(
                request.name,
                request.budget,
                request.targetCountry,
                request.startDate,
                request.endDate
            )
        );

        Map<String, Object> body = toCampaignResponse(campaign);
        body.put("target_country", request.targetCountry);

        return ResponseEntity.ok(body);
    }

    @GetMapping
    public List<Map<String, Object>> listCampaigns(@RequestHeader("tenant-id") String tenantId) {
        return campaignService.listCampaigns(tenantId).stream()
            .map(this::toCampaignResponse)
            .toList();
    }

    private Map<String, Object> toCampaignResponse(CampaignEntity campaign) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", campaign.getId());
        response.put("tenant_id", campaign.getTenantId());
        response.put("name", campaign.getName());
        response.put("budget", campaign.getBudget());
        response.put("status", campaign.getStatus());
        response.put("start_date", campaign.getStartDate());
        response.put("end_date", campaign.getEndDate());
        response.put("created_at", campaign.getCreatedAt());
        return response;
    }

    public static class CreateCampaignRequest {

        @NotBlank
        public String name;

        @NotNull
        @Positive
        public BigDecimal budget;

        @NotBlank
        @JsonAlias({"targetCountry", "target_country"})
        public String targetCountry;

        @JsonAlias({"startDate", "start_date"})
        public LocalDate startDate;
        @JsonAlias({"endDate", "end_date"})
        public LocalDate endDate;
    }
}
