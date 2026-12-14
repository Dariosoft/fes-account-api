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

    @GetMapping("/{accountId}")
    public ShopResponse publicShop(@PathVariable UUID accountId) {
        return shopService.readPublicShop(accountId);
    }

    @GetMapping("/{accountId}/image")
    public ResponseEntity<Resource> publicShopImage(@PathVariable UUID accountId) {
        ShopImageContentDetails content = shopService.readShopImage(accountId);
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
