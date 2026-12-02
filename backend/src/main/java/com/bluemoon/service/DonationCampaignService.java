package com.bluemoon.service;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.fee.UpdateDonationCampaignRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;

import java.util.List;

/**
 * Service quản lý Chiến dịch đóng góp tự nguyện (DonationCampaign - Module F05 - W1-13).
 * Tuyệt đối không sinh công nợ (FeeObligation) và không có khái niệm donation outstanding.
 */
public interface DonationCampaignService {
    DonationCampaignResponse createCampaign(CreateDonationCampaignRequest request, Long currentAccountId);
    List<DonationCampaignResponse> getCampaigns(UserPrincipal viewer);
    PageResponse<DonationCampaignResponse> getCampaignsPage(UserPrincipal viewer, String status, int page, int size);
    DonationCampaignResponse getCampaignById(UserPrincipal viewer, Long donationCampaignId);
    DonationCampaignResponse updateCampaign(Long donationCampaignId, UpdateDonationCampaignRequest request);
    DonationCampaignResponse activateCampaign(Long donationCampaignId);
    DonationCampaignResponse closeCampaign(Long donationCampaignId);
    DonationCampaignResponse cancelCampaign(Long donationCampaignId);
}
