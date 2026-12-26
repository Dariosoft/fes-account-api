package com.friendlyeshop.account.model.dto.request;

import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.ShopTheme;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

public record ShopRequest(
        @NotBlank(message = "El nombre de la tienda es obligatorio.")
        @Size(max = Shop.NAME_MAX_LENGTH,
                message = "El nombre de la tienda no puede superar los " + Shop.NAME_MAX_LENGTH + " caracteres.")
        String name,
        String description,
        String slug,
        String publicId,
        @NotBlank(message = "El color de cabecera es obligatorio.")
        @Pattern(regexp = ShopTheme.HEX_COLOR_PATTERN,
                message = "El color de cabecera debe tener el formato #rrggbb.")
        String headerBackground,
        @NotBlank(message = "El color de fondo es obligatorio.")
        @Pattern(regexp = ShopTheme.HEX_COLOR_PATTERN,
                message = "El color de fondo debe tener el formato #rrggbb.")
        String background,
        @NotBlank(message = "El color primario es obligatorio.")
        @Pattern(regexp = ShopTheme.HEX_COLOR_PATTERN,
                message = "El color primario debe tener el formato #rrggbb.")
        String primary,
        @NotBlank(message = "El color destacado es obligatorio.")
        @Pattern(regexp = ShopTheme.HEX_COLOR_PATTERN,
                message = "El color destacado debe tener el formato #rrggbb.")
        String highlight,
        @NotBlank(message = "El color de tarjetas es obligatorio.")
        @Pattern(regexp = ShopTheme.HEX_COLOR_PATTERN,
                message = "El color de tarjetas debe tener el formato #rrggbb.")
        String card,
        MultipartFile logo,
        Boolean removeLogo) {

    public ShopRequest(
            String name,
            String description,
            String headerBackground,
            String background,
            String primary,
            String highlight,
            String card,
            MultipartFile logo,
            Boolean removeLogo) {
        this(name, description, null, null, headerBackground, background, primary, highlight,
                card, logo, removeLogo);
    }

    public ShopRequest {
        name = strip(name);
        description = strip(description);
        slug = strip(slug);
        headerBackground = strip(headerBackground);
        background = strip(background);
        primary = strip(primary);
        highlight = strip(highlight);
        card = strip(card);
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
