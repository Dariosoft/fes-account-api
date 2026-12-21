package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.exception.InvalidShopRequestException;
import com.friendlyeshop.account.model.Shop;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class ShopSlugValidator {
    static final String INVALID_FORMAT_MESSAGE =
            "El slug solo puede tener minúsculas, números y guiones simples de hasta 80 caracteres.";

    static final String RESERVED_MESSAGE = "Ese slug está reservado. Elegí otro.";

    private static final Set<String> RESERVED_SLUGS = Set.of(
            "admin", "api", "accounts", "account", "session", "login", "logout",
            "shop", "shops", "by-account", "image", "panel", "storefront", "seller",
            "catalog", "products", "orders", "cart", "checkout", "search");

    public void validate(String slug) {
        if (!isValidSlug(slug)) {
            throw new InvalidShopRequestException(INVALID_FORMAT_MESSAGE);
        }
        if (RESERVED_SLUGS.contains(slug)) {
            throw new InvalidShopRequestException(RESERVED_MESSAGE);
        }
    }

    public boolean isReserved(String slug) {
        return RESERVED_SLUGS.contains(slug);
    }

    private static boolean isValidSlug(String slug) {
        if (slug == null || slug.isEmpty() || slug.length() > Shop.SLUG_MAX_LENGTH) {
            return false;
        }

        boolean previousWasHyphen = true;
        for (int index = 0; index < slug.length(); index++) {
            char character = slug.charAt(index);
            if (character == '-') {
                if (previousWasHyphen) {
                    return false;
                }
                previousWasHyphen = true;
            } else if ((character >= 'a' && character <= 'z')
                    || (character >= '0' && character <= '9')) {
                previousWasHyphen = false;
            } else {
                return false;
            }
        }
        return !previousWasHyphen;
    }
}
