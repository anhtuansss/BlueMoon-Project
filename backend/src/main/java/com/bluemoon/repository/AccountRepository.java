package com.bluemoon.repository;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUsername(String username);

    boolean existsByUsername(String username);

    Optional<Account> findByPerson_PersonId(Long personId);

    boolean existsByPerson_PersonId(Long personId);

    List<Account> findByRole(AccountRole role);
}
