package com.friendlyeshop.account.model.dto.in;

import java.io.InputStream;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;

public record ShopImageContentDetails(Resource resource, String contentType) {
    public static ShopImageContentDetails from(InputStream stream, String contentType) {
        return new ShopImageContentDetails(new InputStreamResource(stream), contentType);
    }
}
