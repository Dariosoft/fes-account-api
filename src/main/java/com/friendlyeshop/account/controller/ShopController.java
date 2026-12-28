package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.exception.NotAuthenticatedException;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.model.dto.request.ShopRequest;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.service.ShopService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    public ShopResponse ownShop(@AuthenticationPrincipal AccountUserDetails principal) {
        return shopService.readOwnShop(accountId(principal));
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ShopResponse saveOwnShop(
            @AuthenticationPrincipal AccountUserDetails principal,
            @Valid @ModelAttribute ShopRequest request) {
        return shopService.saveOwnShop(accountId(principal), ShopDetails.from(request));
    }

    private static UUID accountId(AccountUserDetails principal) {
        if (principal == null) {
            throw new NotAuthenticatedException();
        }
        return principal.getAccountId();
    }
}
