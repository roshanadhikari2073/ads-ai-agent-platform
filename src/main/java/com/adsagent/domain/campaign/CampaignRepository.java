package com.adsagent.domain.campaign;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampaignRepository extends JpaRepository<CampaignEntity, UUID> {

    List<CampaignEntity> findAllByTenantIdOrderByCreatedAtDesc(String tenantId);

    Optional<CampaignEntity> findByIdAndTenantId(UUID id, String tenantId);
}
