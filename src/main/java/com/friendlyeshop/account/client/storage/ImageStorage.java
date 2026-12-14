package com.friendlyeshop.account.client.storage;

import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

public interface ImageStorage {

    StoredImage store(UUID shopId, MultipartFile file);

    ShopImageContentDetails load(String objectKey);

    void delete(String objectKey);
}
