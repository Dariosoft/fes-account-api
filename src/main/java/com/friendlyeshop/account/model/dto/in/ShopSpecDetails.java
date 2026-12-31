package com.friendlyeshop.account.model.dto.in;

import com.friendlyeshop.account.model.dto.request.ShopSpecUpdateRequest;

public record ShopSpecDetails(
        String whatsappPhone,
        String contactEmail,
        String contactMethod) {

    public static ShopSpecDetails from(ShopSpecUpdateRequest request) {
        return new ShopSpecDetails(
                request.whatsappPhone(),
                request.contactEmail(),
                request.contactMethod());
    }
}
