package com.friendlyeshop.account.service;

import com.friendlyeshop.account.model.ShopSpec;
import com.friendlyeshop.account.model.enums.ContactMethod;
import com.friendlyeshop.account.repository.ShopSpecRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ShopSpecSeeder {
    private final ShopSpecRepository shopSpecRepository;

    public ShopSpecSeeder(ShopSpecRepository shopSpecRepository) {
        this.shopSpecRepository = shopSpecRepository;
    }

    public void seedForShop(UUID shopId, String ownerEmail) {
        shopSpecRepository.save(ShopSpec.open(shopId, null, ownerEmail, ContactMethod.EMAIL));
    }
}
