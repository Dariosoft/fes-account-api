package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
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

    public static final int PUBLIC_ID_LENGTH = 4;

    public static final int SLUG_MAX_LENGTH = 80;

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false, unique = true)
    private UUID accountId;

    @Column(name = "public_id", nullable = false, length = PUBLIC_ID_LENGTH, unique = true)
    private String publicId;

    @Column(nullable = false, length = SLUG_MAX_LENGTH)
    private String slug;

    @Column(nullable = false, length = NAME_MAX_LENGTH)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;

    @OneToOne(mappedBy = "shop", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private ShopTheme theme;

    @Column(name = "logo_object_key", length = 255)
    private String logoObjectKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Shop() {
    }

    public static Shop open(
            UUID accountId, ShopDetails details, ShopIdentityDetails identity, Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        ShopIdentityDetails shopIdentity = Objects.requireNonNull(identity, "identity");
        Shop shop = new Shop();
        shop.id = UUID.randomUUID();
        shop.accountId = Objects.requireNonNull(accountId, "accountId");
        shop.publicId = normalizePublicId(shopIdentity.publicId());
        shop.slug = normalizeSlug(shopIdentity.slug());
        shop.name = normalizeName(details.name());
        shop.description = normalizeDescription(details.description());
        shop.theme = ShopTheme.open(shop, details.theme());
        shop.createdAt = createdAt;
        shop.updatedAt = createdAt;
        return shop;
    }

    public void updateDetails(ShopDetails details, String resolvedSlug, Instant now) {
        this.slug = normalizeSlug(resolvedSlug);
        this.name = normalizeName(details.name());
        this.description = normalizeDescription(details.description());
        if (this.theme == null) {
            this.theme = ShopTheme.open(this, details.theme());
        } else {
            this.theme.update(details.theme());
        }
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

    private static String normalizePublicId(String value) {
        String stripped = value == null ? "" : value.strip();
        if (stripped.length() != PUBLIC_ID_LENGTH) {
            throw new IllegalArgumentException(
                    "publicId must have exactly " + PUBLIC_ID_LENGTH + " characters");
        }
        return stripped;
    }

    private static String normalizeSlug(String value) {
        String stripped = value == null ? "" : value.strip();
        if (stripped.isEmpty() || stripped.length() > SLUG_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "slug must have between 1 and " + SLUG_MAX_LENGTH + " characters");
        }
        return stripped;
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
}
