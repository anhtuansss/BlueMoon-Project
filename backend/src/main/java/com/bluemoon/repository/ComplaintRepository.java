package com.bluemoon.repository;

import com.bluemoon.entity.Complaint;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    /** creatorId = null nghĩa là mọi người gửi (chỉ BQT/NV). */
    @Query("""
            select c from Complaint c
            where (:creatorId is null or c.createdBy.accountId = :creatorId)
              and (:status is null or c.status = :status)
              and (:keyword is null or c.title like concat('%', :keyword, '%')
                   or c.createdBy.person.fullName like concat('%', :keyword, '%'))
            """)
    Page<Complaint> search(@Param("creatorId") Long creatorId,
                           @Param("status") Complaint.Status status,
                           @Param("keyword") String keyword,
                           Pageable pageable);

    /** Khóa dòng khi xử lý để hai nhân viên không ghi đè lên nhau. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Complaint c where c.id = :id")
    Optional<Complaint> findForUpdate(@Param("id") Long id);
}
