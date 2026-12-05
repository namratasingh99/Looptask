package com.looptask.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    List<User> findByRoleAndAccountStatus(Role role, AccountStatus accountStatus);

    long countByCollegeIdAndRoleAndAccountStatusAndIdNot(
            Long collegeId,
            Role role,
            AccountStatus accountStatus,
            Long excludeUserId
    );
}
