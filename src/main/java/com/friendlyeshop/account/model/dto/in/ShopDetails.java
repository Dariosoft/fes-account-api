package com.friendlyeshop.account.model.dto.in;

import com.friendlyeshop.account.model.dto.request.ShopRequest;
import org.springframework.web.multipart.MultipartFile;

public record ShopDetails(
        String name,
        String description,
        String slug,
        String publicId,
        ShopThemeDetails theme,
        MultipartFile logo,
        boolean removeLogo) {

    public ShopDetails(String name, String description) {
        this(name, description, null, null, null, null, false);
    }

    public ShopDetails(
            String name,
            String description,
            ShopThemeDetails theme,
            MultipartFile logo,
            boolean removeLogo) {
        this(name, description, null, null, theme, logo, removeLogo);
    }

    public static ShopDetails from(ShopRequest request) {
        return new ShopDetails(
                strip(request.name()),
                strip(request.description()),
                strip(request.slug()),
                request.publicId(),
                ShopThemeDetails.from(request),
                request.logo(),
                Boolean.TRUE.equals(request.removeLogo()));
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
