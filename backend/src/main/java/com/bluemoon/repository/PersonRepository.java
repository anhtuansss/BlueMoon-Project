package com.bluemoon.repository;

import com.bluemoon.entity.Person;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PersonRepository extends JpaRepository<Person, Long> {
    Optional<Person> findByIdentityNumber(String identityNumber);
    boolean existsByIdentityNumber(String identityNumber);

    @Query("""
            SELECT p FROM Person p
            WHERE LOWER(p.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR p.phone LIKE CONCAT('%', :keyword, '%')
               OR p.identityNumber LIKE CONCAT('%', :keyword, '%')
            """)
    Page<Person> search(@Param("keyword") String keyword, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Person p WHERE p.personId = :personId")
    Optional<Person> findByIdForUpdate(@Param("personId") Long personId);
}
