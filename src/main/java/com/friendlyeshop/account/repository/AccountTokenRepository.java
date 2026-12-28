package com.friendlyeshop.account.repository;

import com.friendlyeshop.account.model.AccountToken;
import com.friendlyeshop.account.model.enums.AccountTokenType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountTokenRepository extends JpaRepository<AccountToken, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from AccountToken token where token.tokenHash = :tokenHash")
    Optional<AccountToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    List<AccountToken> findByAccountIdAndTypeAndUsedAtIsNullAndInvalidatedAtIsNull(
            UUID accountId, AccountTokenType type);
}
