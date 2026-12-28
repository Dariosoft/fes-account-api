package com.friendlyeshop.account.repository;

import com.friendlyeshop.account.model.EmailOutbox;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, UUID> {
    @Query("select outbox from EmailOutbox outbox "
            + "where outbox.publishedAt is null and outbox.nextAttemptAt <= :now "
            + "order by outbox.createdAt asc")
    List<EmailOutbox> findDue(@Param("now") Instant now, Pageable pageable);
}
