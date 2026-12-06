package com.bluemoon.service;

import com.bluemoon.dto.fee.*;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;

import java.util.List;

public interface FeeCampaignService {
    List<FeeTypeDto> getActiveFeeTypes();

    default FeeCampaignPreviewResponse previewCampaign(FeeCampaignPreviewRequest request) {
        return previewCampaign(request, null, 0, 50);
    }

    FeeCampaignPreviewResponse previewCampaign(FeeCampaignPreviewRequest request, UserPrincipal viewer, int page, int size);

    default FeeCampaignResponse createCampaign(CreateFeeCampaignRequest request, Long currentAccountId) {
        UserPrincipal principal = currentAccountId != null
                ? new UserPrincipal(currentAccountId, null, "system", "", "BQT")
                : null;
        return createCampaign(request, principal);
    }

    FeeCampaignResponse createCampaign(CreateFeeCampaignRequest request, UserPrincipal viewer);

    List<FeeCampaignResponse> getCampaigns();

    PageResponse<FeeCampaignResponse> getCampaignsForViewer(UserPrincipal viewer,
                                                            Long feeTypeId,
                                                            String feePeriod,
                                                            String status,
                                                            int page,
                                                            int size);

    FeeCampaignResponse getCampaignById(UserPrincipal viewer, Long campaignId);

    FeeCampaignResponse updateCampaign(Long campaignId, UpdateFeeCampaignRequest request);

    FeeCampaignResponse cancelCampaign(Long campaignId, Long currentAccountId);

    List<FeeObligationDto> getObligations(Long campaignId, Long apartmentId);
}
