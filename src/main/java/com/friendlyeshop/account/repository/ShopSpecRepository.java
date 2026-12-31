package com.friendlyeshop.account.repository;

import com.friendlyeshop.account.model.ShopSpec;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopSpecRepository extends JpaRepository<ShopSpec, UUID> {
    Optional<ShopSpec> findByShopId(UUID shopId);
}
