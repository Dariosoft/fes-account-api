package com.friendlyeshop.account.model.dto.request;

public record ShopSpecUpdateRequest(
        String whatsappPhone,
        String contactEmail,
        String contactMethod) {
}
