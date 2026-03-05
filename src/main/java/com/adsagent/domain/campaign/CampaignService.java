package com.adsagent.domain.campaign;

import com.adsagent.infrastructure.outbox.OutboxEvent;
import com.adsagent.infrastructure.outbox.OutboxRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CampaignService {

    private final CampaignRepository campaignRepository;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public CampaignService(
        CampaignRepository campaignRepository,
        OutboxRepository outboxRepository,
        ObjectMapper objectMapper
    ) {
        this.campaignRepository = campaignRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CampaignEntity createCampaign(String tenantId, CreateCampaignCommand command) {
        validateBudget(command.budget());

        CampaignEntity campaign = new CampaignEntity();
        campaign.setTenantId(tenantId);
        campaign.setName(command.name());
        campaign.setBudget(command.budget());
        campaign.setStatus("ACTIVE");
        campaign.setStartDate(command.startDate());
        campaign.setEndDate(command.endDate());

        CampaignEntity saved = campaignRepository.save(campaign);

        storeOutboxEvent(
            saved.getId(),
            "CAMPAIGN_CREATED",
            Map.of(
                "tenant_id", tenantId,
                "campaign_id", saved.getId(),
                "name", saved.getName(),
                "budget", saved.getBudget(),
                "target_country", command.targetCountry()
            )
        );

        return saved;
    }

    @Transactional
    public CampaignEntity updateBudget(String tenantId, UUID campaignId, BigDecimal budget) {
        validateBudget(budget);

        CampaignEntity campaign = campaignRepository.findByIdAndTenantId(campaignId, tenantId)
            .orElseThrow(() -> new IllegalArgumentException("Campaign not found for tenant"));

        campaign.setBudget(budget);
        CampaignEntity saved = campaignRepository.save(campaign);

        storeOutboxEvent(
            saved.getId(),
            "CAMPAIGN_BUDGET_UPDATED",
            Map.of(
                "tenant_id", tenantId,
                "campaign_id", saved.getId(),
                "budget", saved.getBudget()
            )
        );

        return saved;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "campaignById", key = "#tenantId + ':' + #campaignId")
    public CampaignEntity getCampaign(String tenantId, UUID campaignId) {
        return campaignRepository.findByIdAndTenantId(campaignId, tenantId)
            .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
    }

    @Transactional(readOnly = true)
    public List<CampaignEntity> listCampaigns(String tenantId) {
        return campaignRepository.findAllByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    private void validateBudget(BigDecimal budget) {
        if (budget == null || budget.signum() <= 0) {
            throw new IllegalArgumentException("Budget must be greater than zero");
        }
    }

    private void storeOutboxEvent(UUID campaignId, String eventType, Map<String, Object> payload) {
        outboxRepository.save(
            OutboxEvent.pending("campaign", campaignId, eventType, objectMapper.valueToTree(payload))
        );
    }

    public record CreateCampaignCommand(
        String name,
        BigDecimal budget,
        String targetCountry,
        LocalDate startDate,
        LocalDate endDate
    ) {}
}
