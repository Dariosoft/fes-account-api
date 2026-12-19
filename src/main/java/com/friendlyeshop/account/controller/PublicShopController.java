package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.service.ShopService;
import java.util.UUID;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/shops")
public class PublicShopController {
    private final ShopService shopService;

    public PublicShopController(ShopService shopService) {
        this.shopService = shopService;
    }

    @GetMapping("/{shopSlug}")
    public ShopResponse publicShop(@PathVariable String shopSlug) {
        return shopService.readPublicShopBySlug(shopSlug);
    }

    @GetMapping("/by-account/{sellerAccountId}")
    public ShopResponse publicShopByAccount(@PathVariable UUID sellerAccountId) {
        return shopService.readPublicShop(sellerAccountId);
    }

    @GetMapping("/{sellerAccountId}/image")
    public ResponseEntity<Resource> publicShopImage(@PathVariable UUID sellerAccountId) {
        ShopImageContentDetails content = shopService.readShopImage(sellerAccountId);
        MediaType mediaType = resolveMediaType(content.contentType());
        return ResponseEntity.ok()
                .contentType(mediaType)
                .body(content.resource());
    }

    private static MediaType resolveMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException exception) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
