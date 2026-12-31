package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.ShopSpec;
import java.util.UUID;

public record ShopSpecResponse(
        UUID id,
        UUID shopId,
        String whatsappPhone,
        String contactEmail,
        String contactMethod) {

    public static ShopSpecResponse from(ShopSpec shopSpec) {
        return new ShopSpecResponse(
                shopSpec.getId(),
                shopSpec.getShopId(),
                shopSpec.getWhatsappPhone(),
                shopSpec.getContactEmail(),
                shopSpec.getContactMethod().getValue());
    }
}
