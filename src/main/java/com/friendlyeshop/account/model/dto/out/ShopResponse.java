package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.Shop;

public record ShopResponse(
        String name,
        String description,
        ShopThemeResponse theme,
        String logoUrl) {

    public static ShopResponse from(Shop shop, String logoUrl) {
        return new ShopResponse(
                shop.getName(),
                shop.getDescription(),
                ShopThemeResponse.from(shop.getTheme()),
                logoUrl);
    }
}
