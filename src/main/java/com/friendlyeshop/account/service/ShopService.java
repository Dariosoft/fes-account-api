package com.friendlyeshop.account.service;

import com.friendlyeshop.account.client.storage.ImageStorage;
import com.friendlyeshop.account.client.storage.StoredImage;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.InvalidShopImageException;
import com.friendlyeshop.account.exception.InvalidShopRequestException;
import com.friendlyeshop.account.exception.NotAuthenticatedException;
import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.model.dto.out.SessionResponse;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import com.friendlyeshop.account.util.UrlUtils;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ShopService {
    private static final long MAX_LOGO_BYTES = 10_485_760L;

    private static final Set<String> ALLOWED_LOGO_TYPES =
            Set.of("image/png", "image/jpeg", "image/jpg", "image/webp");

    private static final String INVALID_LOGO_TYPE_MESSAGE = "El logo debe ser una imagen PNG, JPG o WebP.";

    private static final String INVALID_LOGO_SIZE_MESSAGE = "El logo no puede superar los 10 MB.";

    private static final String LOGO_CONFLICT_MESSAGE =
            "No puedes subir un logo y quitarlo en la misma operación.";

    private static final String IMMUTABLE_PUBLIC_ID_MESSAGE =
            "El identificador público de la tienda no se puede cambiar.";

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private static final Pattern PUBLIC_ID_SUFFIX_PATTERN = Pattern.compile("^[A-Za-z0-9]{4}$");

    private final ShopRepository shopRepository;

    private final AccountRepository accountRepository;

    private final SessionService sessionService;

    private final ImageStorage imageStorage;

    private final AuthProperties authProperties;

    private final ShopSlugService shopSlugService;

    private final ShopPublicIdGenerator shopPublicIdGenerator;

    public ShopService(
            ShopRepository shopRepository,
            AccountRepository accountRepository,
            SessionService sessionService,
            ImageStorage imageStorage,
            AuthProperties authProperties,
            ShopSlugService shopSlugService,
            ShopPublicIdGenerator shopPublicIdGenerator) {
        this.shopRepository = shopRepository;
        this.accountRepository = accountRepository;
        this.sessionService = sessionService;
        this.imageStorage = imageStorage;
        this.authProperties = authProperties;
        this.shopSlugService = shopSlugService;
        this.shopPublicIdGenerator = shopPublicIdGenerator;
    }

    @Transactional(readOnly = true)
    public ShopResponse readOwnShop(UUID sessionId) {
        UUID accountId = requireAccountId(sessionId);
        Shop shop = shopRepository.findByAccountId(accountId)
                .orElseThrow(ShopNotFoundException::ownShopMissing);
        return response(shop, accountId);
    }

    @Transactional
    public ShopResponse saveOwnShop(UUID sessionId, ShopDetails details) {
        UUID accountId = requireAccountId(sessionId);
        validateLogo(details);
        Instant now = Instant.now();
        Shop shop = shopRepository.findByAccountId(accountId)
                .map(existing -> updateExistingShop(existing, details, now))
                .orElseGet(() -> createShop(accountId, details, now));
        applyLogo(shop, details);
        return response(shopRepository.save(shop), accountId);
    }

    private Shop createShop(UUID accountId, ShopDetails details, Instant now) {
        String publicId = shopPublicIdGenerator.generate();
        String slug = shopSlugService.resolveSlug(details.slug(), details.name(), publicId);
        return Shop.open(accountId, details, ShopIdentityDetails.from(slug, publicId), now);
    }

    private Shop updateExistingShop(Shop existing, ShopDetails details, Instant now) {
        if (details.publicId() != null && !details.publicId().equals(existing.getPublicId())) {
            throw new InvalidShopRequestException(IMMUTABLE_PUBLIC_ID_MESSAGE);
        }
        String slug = shopSlugService.resolveSlug(
                details.slug(), details.name(), existing.getPublicId());
        existing.updateDetails(details, slug, now);
        return existing;
    }

    @Transactional(readOnly = true)
    public ShopResponse readPublicShop(UUID accountId) {
        if (!accountRepository.existsById(accountId)) {
            throw ShopNotFoundException.accountMissing();
        }
        Shop shop = shopRepository.findByAccountId(accountId)
                .orElseThrow(ShopNotFoundException::publicShopMissing);
        return response(shop, accountId);
    }

    @Transactional(readOnly = true)
    public ShopResponse readPublicShopBySlug(String shopSlug) {
        if (isUuid(shopSlug)) {
            throw ShopNotFoundException.shopLinkMissing();
        }
        String publicId = extractPublicId(shopSlug);
        Shop shop = shopRepository.findByPublicId(publicId)
                .orElseThrow(ShopNotFoundException::shopLinkMissing);
        return response(shop, shop.getAccountId());
    }

    private static boolean isUuid(String value) {
        return value != null && UUID_PATTERN.matcher(value).matches();
    }

    private static String extractPublicId(String shopSlug) {
        if (shopSlug == null || shopSlug.length() < Shop.PUBLIC_ID_LENGTH) {
            throw ShopNotFoundException.shopLinkMissing();
        }
        String suffix = shopSlug.substring(shopSlug.length() - Shop.PUBLIC_ID_LENGTH);
        if (!PUBLIC_ID_SUFFIX_PATTERN.matcher(suffix).matches()) {
            throw ShopNotFoundException.shopLinkMissing();
        }
        return suffix;
    }

    @Transactional(readOnly = true)
    public ShopImageContentDetails readShopImage(UUID accountId) {
        if (!accountRepository.existsById(accountId)) {
            throw ShopNotFoundException.accountMissing();
        }
        Shop shop = shopRepository.findByAccountId(accountId)
                .orElseThrow(ShopNotFoundException::logoMissing);
        if (!shop.hasLogo()) {
            throw ShopNotFoundException.logoMissing();
        }
        return imageStorage.load(shop.getLogoObjectKey());
    }

    private void validateLogo(ShopDetails details) {
        if (!hasUploadedLogo(details.logo())) {
            return;
        }
        if (details.removeLogo()) {
            throw new InvalidShopRequestException(LOGO_CONFLICT_MESSAGE);
        }
        MultipartFile logo = details.logo();
        String contentType = logo.getContentType();
        if (contentType == null || !ALLOWED_LOGO_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new InvalidShopImageException(INVALID_LOGO_TYPE_MESSAGE);
        }
        if (logo.getSize() > MAX_LOGO_BYTES) {
            throw new InvalidShopImageException(INVALID_LOGO_SIZE_MESSAGE);
        }
    }

    private void applyLogo(Shop shop, ShopDetails details) {
        if (hasUploadedLogo(details.logo())) {
            StoredImage stored = imageStorage.store(shop.getId(), details.logo());
            shop.assignLogo(stored.objectKey());
            return;
        }
        if (details.removeLogo()) {
            String objectKey = shop.getLogoObjectKey();
            if (objectKey != null) {
                imageStorage.delete(objectKey);
            }
            shop.clearLogo();
        }
    }

    private ShopResponse response(Shop shop, UUID accountId) {
        return ShopResponse.from(shop, logoUrl(shop, accountId));
    }

    private String logoUrl(Shop shop, UUID accountId) {
        if (!shop.hasLogo()) {
            return null;
        }
        return UrlUtils.join(
                authProperties.getPublicApiBaseUrl(),
                "/accounts/shops/" + accountId + "/image");
    }

    private static boolean hasUploadedLogo(MultipartFile logo) {
        return logo != null && !logo.isEmpty();
    }

    private UUID requireAccountId(UUID sessionId) {
        SessionResponse session = sessionService.read(sessionId);
        if (!session.authenticated() || session.id() == null) {
            throw new NotAuthenticatedException();
        }
        return session.id();
    }
}
