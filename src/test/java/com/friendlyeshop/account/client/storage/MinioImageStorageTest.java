package com.friendlyeshop.account.client.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.friendlyeshop.account.config.StorageProperties;
import com.friendlyeshop.account.exception.StorageUnavailableException;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class MinioImageStorageTest {

    @Mock
    private MinioClient minioClient;

    @Mock
    private ImageNormalizer imageNormalizer;

    @Mock
    private StatObjectResponse statObjectResponse;

    @Mock
    private GetObjectResponse getObjectResponse;

    private MinioImageStorage storage;

    @BeforeEach
    void setUp() {
        StorageProperties properties = new StorageProperties(
                "http://localhost:9000", "shop-images", "key", "secret");
        storage = new MinioImageStorage(minioClient, properties, imageNormalizer);
    }

    @Test
    void storesNormalizedLogo() throws Exception {
        MockMultipartFile file = new MockMultipartFile("logo", "logo.png", "image/png", "data".getBytes());
        UUID shopId = UUID.randomUUID();
        when(imageNormalizer.normalize(file))
                .thenReturn(new NormalizedImage("webp".getBytes(), "image/webp"));

        StoredImage stored = storage.store(shopId, file);

        assertThat(stored.objectKey()).isEqualTo("shops/%s/logo".formatted(shopId));
        assertThat(stored.contentType()).isEqualTo("image/webp");
        verify(minioClient).putObject(any(PutObjectArgs.class));
    }

    @Test
    void translatesStoreFailure() throws Exception {
        MockMultipartFile file = new MockMultipartFile("logo", "logo.png", "image/png", "data".getBytes());
        when(imageNormalizer.normalize(file))
                .thenReturn(new NormalizedImage("webp".getBytes(), "image/webp"));
        doThrow(new RuntimeException("minio down")).when(minioClient).putObject(any(PutObjectArgs.class));

        assertThatThrownBy(() -> storage.store(UUID.randomUUID(), file))
                .isInstanceOf(StorageUnavailableException.class);
    }

    @Test
    void loadsLogoWithContentType() throws Exception {
        when(minioClient.statObject(any(StatObjectArgs.class))).thenReturn(statObjectResponse);
        when(minioClient.getObject(any(GetObjectArgs.class))).thenReturn(getObjectResponse);
        when(statObjectResponse.contentType()).thenReturn("image/webp");

        ShopImageContentDetails content = storage.load("shops/a/logo");

        assertThat(content.contentType()).isEqualTo("image/webp");
        assertThat(content.resource()).isNotNull();
    }

    @Test
    void translatesLoadFailure() throws Exception {
        doThrow(new RuntimeException("minio down")).when(minioClient).statObject(any(StatObjectArgs.class));

        assertThatThrownBy(() -> storage.load("shops/a/logo")).isInstanceOf(StorageUnavailableException.class);
    }

    @Test
    void deletesLogo() throws Exception {
        storage.delete("shops/a/logo");

        verify(minioClient).removeObject(any(RemoveObjectArgs.class));
    }

    @Test
    void ignoresDeleteFailure() throws Exception {
        doThrow(new RuntimeException("minio down")).when(minioClient).removeObject(any(RemoveObjectArgs.class));

        storage.delete("shops/a/logo");
    }
}
