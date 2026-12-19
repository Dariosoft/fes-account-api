package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.Shop;
import java.util.UUID;

public record ShopResponse(
        UUID sellerAccountId,
        String slug,
        String publicId,
        String name,
        String description,
        ShopThemeResponse theme,
        String logoUrl) {

    public static ShopResponse from(Shop shop, String logoUrl) {
        return new ShopResponse(
                shop.getAccountId(),
                shop.getSlug(),
                shop.getPublicId(),
                shop.getName(),
                shop.getDescription(),
                ShopThemeResponse.from(shop.getTheme()),
                logoUrl);
    }
}
