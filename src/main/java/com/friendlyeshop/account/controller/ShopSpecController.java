package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.exception.NotAuthenticatedException;
import com.friendlyeshop.account.model.dto.in.ShopSpecDetails;
import com.friendlyeshop.account.model.dto.out.ShopSpecResponse;
import com.friendlyeshop.account.model.dto.request.ShopSpecUpdateRequest;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.service.ShopSpecService;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/shop-specs")
public class ShopSpecController {
    private final ShopSpecService shopSpecService;

    public ShopSpecController(ShopSpecService shopSpecService) {
        this.shopSpecService = shopSpecService;
    }

    @GetMapping
    public ShopSpecResponse getOwn(@AuthenticationPrincipal AccountUserDetails principal) {
        return shopSpecService.getOwn(accountId(principal));
    }

    @PutMapping
    public ShopSpecResponse saveOwn(
            @AuthenticationPrincipal AccountUserDetails principal,
            @RequestBody ShopSpecUpdateRequest request) {
        return shopSpecService.saveOwn(accountId(principal), ShopSpecDetails.from(request));
    }

    @GetMapping("/by-account/{accountId}")
    public ShopSpecResponse getByAccount(@PathVariable UUID accountId) {
        return shopSpecService.getByAccount(accountId);
    }

    private static UUID accountId(AccountUserDetails principal) {
        if (principal == null) {
            throw new NotAuthenticatedException();
        }
        return principal.getAccountId();
    }
}
