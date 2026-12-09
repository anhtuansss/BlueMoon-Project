package com.bluemoon.repository;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUsername(String username);

    boolean existsByUsername(String username);

    Optional<Account> findByPerson_PersonId(Long personId);

    boolean existsByPerson_PersonId(Long personId);

    List<Account> findByRole(AccountRole role);

    List<Account> findByRoleAndIsActiveTrue(AccountRole role);

    List<Account> findByPerson_PersonIdInAndIsActiveTrue(Collection<Long> personIds);

    long countByRoleAndIsActiveTrue(AccountRole role);

    @EntityGraph(attributePaths = "person")
    @Query(value = """
            SELECT a FROM Account a
            LEFT JOIN a.person p
            WHERE (:role IS NULL OR a.role = :role)
              AND (:isActive IS NULL OR a.isActive = :isActive)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(a.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.phone, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """,
            countQuery = """
            SELECT COUNT(a) FROM Account a
            LEFT JOIN a.person p
            WHERE (:role IS NULL OR a.role = :role)
              AND (:isActive IS NULL OR a.isActive = :isActive)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(a.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.phone, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(p.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """)
    Page<Account> searchAccounts(@Param("keyword") String keyword,
                                 @Param("role") AccountRole role,
                                 @Param("isActive") Boolean isActive,
                                 Pageable pageable);
}
