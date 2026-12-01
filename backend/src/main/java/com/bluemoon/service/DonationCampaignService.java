package com.bluemoon.service;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.fee.UpdateDonationCampaignRequest;
import com.bluemoon.security.UserPrincipal;

import java.util.List;

/**
 * Service quản lý Chiến dịch đóng góp tự nguyện (DonationCampaign - Module F05).
 * Tuyệt đối không sinh công nợ (FeeObligation).
 */
public interface DonationCampaignService {
    DonationCampaignResponse createCampaign(CreateDonationCampaignRequest request, Long currentAccountId);
    List<DonationCampaignResponse> getCampaigns(UserPrincipal viewer);
    DonationCampaignResponse getCampaignById(UserPrincipal viewer, Long donationCampaignId);
    DonationCampaignResponse updateCampaign(Long donationCampaignId, UpdateDonationCampaignRequest request);
    DonationCampaignResponse activateCampaign(Long donationCampaignId);
    DonationCampaignResponse closeCampaign(Long donationCampaignId);
    DonationCampaignResponse cancelCampaign(Long donationCampaignId);
}
