package com.friendlyeshop.account.repository;

import com.friendlyeshop.account.model.Address;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, UUID> {
    List<Address> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    Optional<Address> findByIdAndAccountId(UUID id, UUID accountId);
}
