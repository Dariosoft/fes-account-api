package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "shop_themes")
public class ShopTheme {
    public static final String HEX_COLOR_PATTERN = "^#[0-9a-fA-F]{6}$";

    public static final String DEFAULT_HEADER_BACKGROUND = "#f8f6f3";

    public static final String DEFAULT_BACKGROUND = "#3f3a35";

    public static final String DEFAULT_PRIMARY = "#5b544e";

    public static final String DEFAULT_HIGHLIGHT = "#bd7228";

    public static final String DEFAULT_CARD = "#d9d3cd";

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false, unique = true)
    private Shop shop;

    @Column(name = "header_background", nullable = false, length = 7)
    private String headerBackground;

    @Column(name = "background_color", nullable = false, length = 7)
    private String backgroundColor;

    @Column(name = "primary_color", nullable = false, length = 7)
    private String primaryColor;

    @Column(name = "highlight_color", nullable = false, length = 7)
    private String highlightColor;

    @Column(name = "card_color", nullable = false, length = 7)
    private String cardColor;

    protected ShopTheme() {
    }

    public static ShopTheme open(Shop shop, ShopThemeDetails details) {
        ShopTheme theme = new ShopTheme();
        theme.id = UUID.randomUUID();
        theme.shop = Objects.requireNonNull(shop, "shop");
        theme.apply(details);
        return theme;
    }

    public void update(ShopThemeDetails details) {
        apply(details);
    }

    private void apply(ShopThemeDetails details) {
        if (details == null) {
            this.headerBackground = DEFAULT_HEADER_BACKGROUND;
            this.backgroundColor = DEFAULT_BACKGROUND;
            this.primaryColor = DEFAULT_PRIMARY;
            this.highlightColor = DEFAULT_HIGHLIGHT;
            this.cardColor = DEFAULT_CARD;
            return;
        }
        this.headerBackground = normalizeColor(details.headerBackground(), DEFAULT_HEADER_BACKGROUND);
        this.backgroundColor = normalizeColor(details.background(), DEFAULT_BACKGROUND);
        this.primaryColor = normalizeColor(details.primary(), DEFAULT_PRIMARY);
        this.highlightColor = normalizeColor(details.highlight(), DEFAULT_HIGHLIGHT);
        this.cardColor = normalizeColor(details.card(), DEFAULT_CARD);
    }

    private static String normalizeColor(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.strip();
    }
}
