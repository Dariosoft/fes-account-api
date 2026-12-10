package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.Shop;

public record ShopResponse(
        String name,
        String description,
        String headerBackground,
        String headerBorder,
        String primary,
        String accent,
        String componentBorder,
        String logoUrl) {

    public static ShopResponse from(Shop shop, String logoUrl) {
        return new ShopResponse(
                shop.getName(),
                shop.getDescription(),
                orDefault(shop.getHeaderBackground(), Shop.DEFAULT_HEADER_BACKGROUND),
                orDefault(shop.getHeaderBorder(), Shop.DEFAULT_HEADER_BORDER),
                orDefault(shop.getPrimaryColor(), Shop.DEFAULT_PRIMARY),
                orDefault(shop.getAccentColor(), Shop.DEFAULT_ACCENT),
                orDefault(shop.getComponentBorder(), Shop.DEFAULT_COMPONENT_BORDER),
                logoUrl);
    }

    private static String orDefault(String value, String fallback) {
        return value == null ? fallback : value;
    }
}
