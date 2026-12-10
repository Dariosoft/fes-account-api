package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.http.cookie.SessionCookieWriter;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.model.dto.request.ShopRequest;
import com.friendlyeshop.account.service.ShopService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/shop")
public class ShopController {
    private final ShopService shopService;

    public ShopController(ShopService shopService) {
        this.shopService = shopService;
    }

    @GetMapping
    public ShopResponse ownShop(
            @CookieValue(value = SessionCookieWriter.COOKIE_NAME, required = false) UUID sessionId) {
        return shopService.readOwnShop(sessionId);
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ShopResponse saveOwnShop(
            @CookieValue(value = SessionCookieWriter.COOKIE_NAME, required = false) UUID sessionId,
            @Valid @ModelAttribute ShopRequest request) {
        return shopService.saveOwnShop(sessionId, ShopDetails.from(request));
    }
}
