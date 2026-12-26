package com.friendlyeshop.account.model.dto.in;

import com.friendlyeshop.account.model.dto.request.ShopRequest;

public record ShopThemeDetails(
        String headerBackground,
        String background,
        String primary,
        String highlight,
        String card) {

    public static ShopThemeDetails from(ShopRequest request) {
        return new ShopThemeDetails(
                strip(request.headerBackground()),
                strip(request.background()),
                strip(request.primary()),
                strip(request.highlight()),
                strip(request.card()));
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
