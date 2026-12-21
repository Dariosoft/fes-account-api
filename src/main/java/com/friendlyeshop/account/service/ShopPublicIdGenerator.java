package com.friendlyeshop.account.service;

import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.repository.ShopRepository;
import java.security.SecureRandom;
import org.springframework.stereotype.Service;

@Service
public class ShopPublicIdGenerator {
    private static final String ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private final SecureRandom random = new SecureRandom();

    private final ShopRepository shopRepository;

    public ShopPublicIdGenerator(ShopRepository shopRepository) {
        this.shopRepository = shopRepository;
    }

    public String generate() {
        String candidate;
        do {
            candidate = nextCandidate();
        } while (shopRepository.existsByPublicId(candidate));
        return candidate;
    }

    private String nextCandidate() {
        StringBuilder builder = new StringBuilder(Shop.PUBLIC_ID_LENGTH);
        for (int index = 0; index < Shop.PUBLIC_ID_LENGTH; index++) {
            builder.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return builder.toString();
    }
}
