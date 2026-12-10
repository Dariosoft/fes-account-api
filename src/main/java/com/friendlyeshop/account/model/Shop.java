package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "shops")
public class Shop {
    public static final int NAME_MAX_LENGTH = 80;

    public static final String HEX_COLOR_PATTERN = "^#[0-9a-fA-F]{6}$";

    public static final String DEFAULT_HEADER_BACKGROUND = "#f8f6f3";

    public static final String DEFAULT_HEADER_BORDER = "#3f3a35";

    public static final String DEFAULT_PRIMARY = "#5b544e";

    public static final String DEFAULT_ACCENT = "#bd7228";

    public static final String DEFAULT_COMPONENT_BORDER = "#d9d3cd";

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false, unique = true)
    private UUID accountId;

    @Column(nullable = false, length = NAME_MAX_LENGTH)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "header_background", length = 7)
    private String headerBackground;

    @Column(name = "header_border", length = 7)
    private String headerBorder;

    @Column(name = "primary_color", length = 7)
    private String primaryColor;

    @Column(name = "accent_color", length = 7)
    private String accentColor;

    @Column(name = "component_border", length = 7)
    private String componentBorder;

    @Column(name = "logo_object_key", length = 255)
    private String logoObjectKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Shop() {
    }

    public static Shop open(UUID accountId, ShopDetails details, Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        Shop shop = new Shop();
        shop.id = UUID.randomUUID();
        shop.accountId = Objects.requireNonNull(accountId, "accountId");
        shop.name = normalizeName(details.name());
        shop.description = normalizeDescription(details.description());
        shop.applyTheme(details.theme());
        shop.createdAt = createdAt;
        shop.updatedAt = createdAt;
        return shop;
    }

    public void updateDetails(ShopDetails details, Instant now) {
        this.name = normalizeName(details.name());
        this.description = normalizeDescription(details.description());
        applyTheme(details.theme());
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    public void assignLogo(String objectKey) {
        this.logoObjectKey = Objects.requireNonNull(objectKey, "objectKey");
    }

    public void clearLogo() {
        this.logoObjectKey = null;
    }

    public boolean hasLogo() {
        return this.logoObjectKey != null && !this.logoObjectKey.isBlank();
    }

    private void applyTheme(ShopThemeDetails theme) {
        if (theme == null) {
            return;
        }
        this.headerBackground = normalizeColor(theme.headerBackground());
        this.headerBorder = normalizeColor(theme.headerBorder());
        this.primaryColor = normalizeColor(theme.primary());
        this.accentColor = normalizeColor(theme.accent());
        this.componentBorder = normalizeColor(theme.componentBorder());
    }

    private static String normalizeName(String value) {
        String stripped = value == null ? "" : value.strip();
        if (stripped.isEmpty() || stripped.length() > NAME_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "name must have between 1 and " + NAME_MAX_LENGTH + " characters");
        }
        return stripped;
    }

    private static String normalizeDescription(String value) {
        String stripped = value == null ? "" : value.strip();
        if (stripped.isEmpty()) {
            return null;
        }
        return stripped;
    }

    private static String normalizeColor(String value) {
        return value == null ? null : value.strip();
    }
}
