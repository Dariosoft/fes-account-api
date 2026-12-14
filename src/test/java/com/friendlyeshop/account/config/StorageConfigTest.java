package com.friendlyeshop.account.config;

import static org.assertj.core.api.Assertions.assertThat;
import io.minio.MinioClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class StorageConfigTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(StorageConfig.class)
            .withPropertyValues(
                    "fes.storage.endpoint=http://localhost:9000",
                    "fes.storage.bucket=shop-images",
                    "fes.storage.access-key=test-key",
                    "fes.storage.secret-key=test-secret");

    @Test
    void buildsMinioClientFromStorageProperties() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(StorageProperties.class);
            assertThat(context).hasSingleBean(MinioClient.class);
            assertThat(context.getBean(StorageProperties.class).bucket()).isEqualTo("shop-images");
        });
    }

    @Test
    void failsWhenStoragePropertiesAreMissing() {
        new ApplicationContextRunner()
                .withUserConfiguration(StorageConfig.class)
                .run(context -> assertThat(context).hasFailed());
    }
}
