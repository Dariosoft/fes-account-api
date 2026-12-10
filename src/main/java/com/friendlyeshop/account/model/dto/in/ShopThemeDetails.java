package com.friendlyeshop.account.model.dto.in;

import com.friendlyeshop.account.model.dto.request.ShopRequest;

public record ShopThemeDetails(
        String headerBackground,
        String headerBorder,
        String primary,
        String accent,
        String componentBorder) {

    public static ShopThemeDetails from(ShopRequest request) {
        return new ShopThemeDetails(
                strip(request.headerBackground()),
                strip(request.headerBorder()),
                strip(request.primary()),
                strip(request.accent()),
                strip(request.componentBorder()));
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
