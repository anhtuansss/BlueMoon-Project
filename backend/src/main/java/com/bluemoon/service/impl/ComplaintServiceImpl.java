package com.bluemoon.service.impl;

import com.bluemoon.dto.complaint.ComplaintDto;
import com.bluemoon.dto.complaint.CreateComplaintRequest;
import com.bluemoon.dto.complaint.UpdateComplaintRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Complaint;
import com.bluemoon.entity.Notification;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.ComplaintRepository;
import com.bluemoon.repository.NotificationRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ComplaintService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ComplaintServiceImpl implements ComplaintService {

    private final ComplaintRepository complaintRepository;
    private final AccountRepository accountRepository;
    private final NotificationRepository notificationRepository;

    public ComplaintServiceImpl(ComplaintRepository complaintRepository,
                                AccountRepository accountRepository,
                                NotificationRepository notificationRepository) {
        this.complaintRepository = complaintRepository;
        this.accountRepository = accountRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    @Transactional
    public ComplaintDto create(CreateComplaintRequest request, UserPrincipal user) {
        Complaint complaint = new Complaint();
        complaint.setCreatedBy(accountRepository.getReferenceById(user.getAccountId()));
        complaint.setTitle(request.title().trim());
        complaint.setContent(request.content().trim());
        return ComplaintDto.from(complaintRepository.save(complaint));
    }

    @Override
    public PageResponse<ComplaintDto> search(UserPrincipal user, Complaint.Status status, String keyword,
                                             int page, int size) {
        String text = keyword == null || keyword.isBlank() ? null : keyword.trim();
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Long creatorId = isStaff(user) ? null : user.getAccountId();
        return PageResponse.from(complaintRepository.search(creatorId, status, text, pageable)
                .map(ComplaintDto::from));
    }

    @Override
    public ComplaintDto getById(Long id, UserPrincipal user) {
        Complaint complaint = complaintRepository.findById(id).orElseThrow(this::notFound);
        // Trả 404 thay vì 403 để cư dân không dò được mã khiếu nại của người khác
        if (!isStaff(user) && !complaint.getCreatedBy().getAccountId().equals(user.getAccountId())) {
            throw notFound();
        }
        return ComplaintDto.from(complaint);
    }

    @Override
    @Transactional
    public ComplaintDto update(Long id, UpdateComplaintRequest request, UserPrincipal user) {
        Complaint complaint = complaintRepository.findForUpdate(id).orElseThrow(this::notFound);
        if (complaint.getStatus() == Complaint.Status.RESOLVED) {
            throw new AppException("COMPLAINT_ALREADY_RESOLVED",
                    "Khiếu nại đã giải quyết, không thể thay đổi", HttpStatus.CONFLICT);
        }
        if (request.status() == Complaint.Status.NEW) {
            throw new AppException("INVALID_COMPLAINT_STATUS",
                    "Chỉ được chuyển sang Đang xử lý hoặc Đã giải quyết", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String response = request.responseContent() == null ? "" : request.responseContent().trim();
        if (!response.isEmpty()) {
            complaint.respond(response, accountRepository.getReferenceById(user.getAccountId()));
        }
        if (request.status() == Complaint.Status.RESOLVED && complaint.getResponseContent() == null) {
            throw new AppException("COMPLAINT_RESPONSE_REQUIRED",
                    "Cần nhập phản hồi trước khi đánh dấu đã giải quyết", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        complaint.setStatus(request.status());
        // flush để updatedAt trong phản hồi là giá trị mới
        Complaint saved = complaintRepository.saveAndFlush(complaint);
        if (!response.isEmpty()) {
            notifyComplainant(saved, response, user);
        }
        return ComplaintDto.from(saved);
    }

    /** Báo cho người gửi khiếu nại khi có phản hồi (loại COMPLAINT_RESPONSE, schema revised_5). */
    private void notifyComplainant(Complaint complaint, String response, UserPrincipal responder) {
        Notification notification = new Notification();
        notification.setAccountId(complaint.getCreatedBy().getAccountId());
        notification.setComplaintId(complaint.getId());
        notification.setCreatedBy(responder.getAccountId());
        notification.setTitle("Phản hồi khiếu nại: " + complaint.getTitle());
        notification.setContent(response);
        notification.setNotificationType(Notification.NotificationType.COMPLAINT_RESPONSE);
        notificationRepository.save(notification);
    }

    /** Chỉ BQT/NV được xem toàn bộ; mọi vai trò khác chỉ thấy của mình. */
    private boolean isStaff(UserPrincipal user) {
        return "BQT".equals(user.getRole()) || "NV".equals(user.getRole());
    }

    private AppException notFound() {
        return new AppException("COMPLAINT_NOT_FOUND", "Không tìm thấy khiếu nại", HttpStatus.NOT_FOUND);
    }
}
