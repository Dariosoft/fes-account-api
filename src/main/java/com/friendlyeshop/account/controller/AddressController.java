package com.friendlyeshop.account.controller;

import com.friendlyeshop.account.exception.NotAuthenticatedException;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import com.friendlyeshop.account.model.dto.out.AddressResponse;
import com.friendlyeshop.account.model.dto.request.AddressRequest;
import com.friendlyeshop.account.security.AccountUserDetails;
import com.friendlyeshop.account.service.AddressService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/addresses")
public class AddressController {
    private final AddressService addressService;

    public AddressController(AddressService addressService) {
        this.addressService = addressService;
    }

    @GetMapping
    public List<AddressResponse> listOwn(@AuthenticationPrincipal AccountUserDetails principal) {
        return addressService.listOwn(accountId(principal));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressResponse create(
            @AuthenticationPrincipal AccountUserDetails principal,
            @RequestBody AddressRequest request) {
        return addressService.create(accountId(principal), AddressDetails.from(request));
    }

    @PutMapping("/{addressId}")
    public AddressResponse update(
            @AuthenticationPrincipal AccountUserDetails principal,
            @PathVariable UUID addressId,
            @RequestBody AddressRequest request) {
        return addressService.update(accountId(principal), addressId, AddressDetails.from(request));
    }

    @DeleteMapping("/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal AccountUserDetails principal,
            @PathVariable UUID addressId) {
        addressService.delete(accountId(principal), addressId);
    }

    private static UUID accountId(AccountUserDetails principal) {
        if (principal == null) {
            throw new NotAuthenticatedException();
        }
        return principal.getAccountId();
    }
}
