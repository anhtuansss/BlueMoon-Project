package com.bluemoon.service;

import com.bluemoon.dto.fee.*;
import com.bluemoon.security.UserPrincipal;

import java.util.List;

public interface FeeCampaignService {
    List<FeeTypeDto> getActiveFeeTypes();

    default FeeCampaignPreviewResponse previewCampaign(FeeCampaignPreviewRequest request) {
        return previewCampaign(request, null, 0, 50);
    }

    FeeCampaignPreviewResponse previewCampaign(FeeCampaignPreviewRequest request, UserPrincipal viewer, int page, int size);

    FeeCampaignResponse createCampaign(CreateFeeCampaignRequest request, Long currentAccountId);
    List<FeeCampaignResponse> getCampaigns();
    List<FeeObligationDto> getObligations(Long campaignId, Long apartmentId);
}
