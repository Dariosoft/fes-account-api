package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.ShopTheme;

public record ShopThemeResponse(
        String headerBackground,
        String background,
        String primary,
        String highlight,
        String card) {

    public static ShopThemeResponse from(ShopTheme theme) {
        if (theme == null) {
            return new ShopThemeResponse(
                    ShopTheme.DEFAULT_HEADER_BACKGROUND,
                    ShopTheme.DEFAULT_BACKGROUND,
                    ShopTheme.DEFAULT_PRIMARY,
                    ShopTheme.DEFAULT_HIGHLIGHT,
                    ShopTheme.DEFAULT_CARD);
        }
        return new ShopThemeResponse(
                theme.getHeaderBackground(),
                theme.getBackgroundColor(),
                theme.getPrimaryColor(),
                theme.getHighlightColor(),
                theme.getCardColor());
    }
}
