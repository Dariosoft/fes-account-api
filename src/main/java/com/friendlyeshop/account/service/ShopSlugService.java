package com.friendlyeshop.account.service;

import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.validation.ShopSlugValidator;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class ShopSlugService {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    private static final Pattern EDGE_HYPHENS = Pattern.compile("^-+|-+$");

    private static final Pattern TRAILING_HYPHENS = Pattern.compile("-+$");

    private final ShopSlugValidator validator;

    public ShopSlugService(ShopSlugValidator validator) {
        this.validator = validator;
    }

    public String normalizeFromName(String name) {
        String source = name == null ? "" : name;
        String decomposed = Normalizer.normalize(source, Normalizer.Form.NFD);
        String withoutAccents = DIACRITICS.matcher(decomposed).replaceAll("");
        String lowered = withoutAccents.toLowerCase(Locale.ROOT);
        String kebab = NON_ALPHANUMERIC.matcher(lowered).replaceAll("-");
        String trimmed = EDGE_HYPHENS.matcher(kebab).replaceAll("");
        return limitToMaxLength(trimmed);
    }

    public String resolveSlug(String requestedSlug, String name, String publicId) {
        if (requestedSlug != null) {
            String stripped = requestedSlug.strip();
            validator.validate(stripped);
            return stripped;
        }
        String generated = normalizeFromName(name);
        if (generated.isEmpty() || validator.isReserved(generated)) {
            return fallbackSlug(publicId);
        }
        return generated;
    }

    private static String limitToMaxLength(String slug) {
        if (slug.length() <= Shop.SLUG_MAX_LENGTH) {
            return slug;
        }
        String truncated = slug.substring(0, Shop.SLUG_MAX_LENGTH);
        return TRAILING_HYPHENS.matcher(truncated).replaceAll("");
    }

    private static String fallbackSlug(String publicId) {
        String suffix = Objects.requireNonNull(publicId, "publicId");
        return "shop-" + suffix.toLowerCase(Locale.ROOT);
    }
}
