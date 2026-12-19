package com.friendlyeshop.account.model.dto.in;

public record ShopIdentityDetails(String slug, String publicId) {

    public static ShopIdentityDetails from(String slug, String publicId) {
        return new ShopIdentityDetails(slug, publicId);
    }
}
