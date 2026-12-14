package com.friendlyeshop.account.client.storage;

import com.friendlyeshop.account.config.StorageProperties;
import com.friendlyeshop.account.exception.StorageUnavailableException;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import java.io.InputStream;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class MinioImageStorage implements ImageStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger(MinioImageStorage.class);

    private static final String OBJECT_KEY_PATTERN = "shops/%s/logo";

    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private static final String UNAVAILABLE_MESSAGE = "No pudimos guardar o leer el logo. Intentá de nuevo.";

    private final MinioClient minioClient;

    private final StorageProperties properties;

    public MinioImageStorage(MinioClient minioClient, StorageProperties properties) {
        this.minioClient = minioClient;
        this.properties = properties;
    }

    @Override
    public StoredImage store(UUID shopId, MultipartFile file) {
        String objectKey = OBJECT_KEY_PATTERN.formatted(shopId);
        String contentType = resolveContentType(file);
        try (InputStream input = file.getInputStream()) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectKey)
                    .contentType(contentType)
                    .stream(input, file.getSize(), -1)
                    .build());
        } catch (Exception exception) {
            throw new StorageUnavailableException(UNAVAILABLE_MESSAGE, exception);
        }
        return new StoredImage(objectKey, contentType);
    }

    @Override
    public ShopImageContentDetails load(String objectKey) {
        try {
            StatObjectResponse stat = minioClient.statObject(StatObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectKey)
                    .build());
            InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectKey)
                    .build());
            return ShopImageContentDetails.from(stream, stat.contentType());
        } catch (Exception exception) {
            throw new StorageUnavailableException(UNAVAILABLE_MESSAGE, exception);
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectKey)
                    .build());
        } catch (Exception exception) {
            LOGGER.warn("Could not delete shop logo object '{}' from storage", objectKey, exception);
        }
    }

    private String resolveContentType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType == null || contentType.isBlank()) {
            return DEFAULT_CONTENT_TYPE;
        }
        return contentType;
    }
}
