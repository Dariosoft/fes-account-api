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

    public static final String DEFAULT_HEADER_BORDER = "#3f3a35";

    public static final String DEFAULT_PRIMARY = "#5b544e";

    public static final String DEFAULT_ACCENT = "#bd7228";

    public static final String DEFAULT_COMPONENT_BORDER = "#d9d3cd";

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false, unique = true)
    private Shop shop;

    @Column(name = "header_background", nullable = false, length = 7)
    private String headerBackground;

    @Column(name = "header_border", nullable = false, length = 7)
    private String headerBorder;

    @Column(name = "primary_color", nullable = false, length = 7)
    private String primaryColor;

    @Column(name = "accent_color", nullable = false, length = 7)
    private String accentColor;

    @Column(name = "component_border", nullable = false, length = 7)
    private String componentBorder;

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
            this.headerBorder = DEFAULT_HEADER_BORDER;
            this.primaryColor = DEFAULT_PRIMARY;
            this.accentColor = DEFAULT_ACCENT;
            this.componentBorder = DEFAULT_COMPONENT_BORDER;
            return;
        }
        this.headerBackground = normalizeColor(details.headerBackground(), DEFAULT_HEADER_BACKGROUND);
        this.headerBorder = normalizeColor(details.headerBorder(), DEFAULT_HEADER_BORDER);
        this.primaryColor = normalizeColor(details.primary(), DEFAULT_PRIMARY);
        this.accentColor = normalizeColor(details.accent(), DEFAULT_ACCENT);
        this.componentBorder = normalizeColor(details.componentBorder(), DEFAULT_COMPONENT_BORDER);
    }

    private static String normalizeColor(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.strip();
    }
}
