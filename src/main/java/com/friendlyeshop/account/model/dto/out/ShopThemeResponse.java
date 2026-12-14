package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.ShopTheme;

public record ShopThemeResponse(
        String headerBackground,
        String headerBorder,
        String primary,
        String accent,
        String componentBorder) {

    public static ShopThemeResponse from(ShopTheme theme) {
        if (theme == null) {
            return new ShopThemeResponse(
                    ShopTheme.DEFAULT_HEADER_BACKGROUND,
                    ShopTheme.DEFAULT_HEADER_BORDER,
                    ShopTheme.DEFAULT_PRIMARY,
                    ShopTheme.DEFAULT_ACCENT,
                    ShopTheme.DEFAULT_COMPONENT_BORDER);
        }
        return new ShopThemeResponse(
                theme.getHeaderBackground(),
                theme.getHeaderBorder(),
                theme.getPrimaryColor(),
                theme.getAccentColor(),
                theme.getComponentBorder());
    }
}
