package com.friendlyeshop.account.service;

import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.ShopSpec;
import com.friendlyeshop.account.model.dto.in.ShopSpecDetails;
import com.friendlyeshop.account.model.dto.out.ShopSpecResponse;
import com.friendlyeshop.account.model.enums.ContactMethod;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import com.friendlyeshop.account.repository.ShopSpecRepository;
import com.friendlyeshop.account.validation.ShopSpecDataValidator;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopSpecService {
    private final ShopRepository shopRepository;

    private final ShopSpecRepository shopSpecRepository;

    private final AccountRepository accountRepository;

    private final ShopSpecDataValidator shopSpecDataValidator;

    public ShopSpecService(
            ShopRepository shopRepository,
            ShopSpecRepository shopSpecRepository,
            AccountRepository accountRepository,
            ShopSpecDataValidator shopSpecDataValidator) {
        this.shopRepository = shopRepository;
        this.shopSpecRepository = shopSpecRepository;
        this.accountRepository = accountRepository;
        this.shopSpecDataValidator = shopSpecDataValidator;
    }

    @Transactional(readOnly = true)
    public ShopSpecResponse getOwn(UUID accountId) {
        Shop shop = ownShop(accountId);
        ShopSpec shopSpec = ownShopSpec(shop);
        return ShopSpecResponse.from(shopSpec);
    }

    @Transactional
    public ShopSpecResponse saveOwn(UUID accountId, ShopSpecDetails details) {
        Shop shop = ownShop(accountId);
        ShopSpec shopSpec = ownShopSpec(shop);
        ShopSpecDetails normalized = shopSpecDataValidator.validate(details);
        shopSpec.updateValues(
                normalized.whatsappPhone(),
                normalized.contactEmail(),
                ContactMethod.fromValue(normalized.contactMethod()));
        return ShopSpecResponse.from(shopSpecRepository.save(shopSpec));
    }

    @Transactional(readOnly = true)
    public ShopSpecResponse getByAccount(UUID accountId) {
        if (!accountRepository.existsById(accountId)) {
            throw ShopNotFoundException.accountMissing();
        }
        Shop shop = shopRepository.findByAccountId(accountId)
                .orElseThrow(ShopNotFoundException::shopSpecsMissing);
        ShopSpec shopSpec = shopSpecRepository.findByShopId(shop.getId())
                .orElseThrow(ShopNotFoundException::shopSpecsMissing);
        return ShopSpecResponse.from(shopSpec);
    }

    private Shop ownShop(UUID accountId) {
        return shopRepository.findByAccountId(accountId)
                .orElseThrow(ShopNotFoundException::ownShopMissing);
    }

    private ShopSpec ownShopSpec(Shop shop) {
        return shopSpecRepository.findByShopId(shop.getId())
                .orElseThrow(ShopNotFoundException::shopSpecsMissing);
    }
}
