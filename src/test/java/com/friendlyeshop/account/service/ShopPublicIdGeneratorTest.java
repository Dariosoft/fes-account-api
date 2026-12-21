package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.repository.ShopRepository;
import org.junit.jupiter.api.Test;

class ShopPublicIdGeneratorTest {
    private static final String BASE62_FOUR = "^[A-Za-z0-9]{4}$";

    private final ShopRepository shopRepository = mock(ShopRepository.class);

    private final ShopPublicIdGenerator generator = new ShopPublicIdGenerator(shopRepository);

    @Test
    void generatesFourBase62Characters() {
        when(shopRepository.existsByPublicId(anyString())).thenReturn(false);

        String publicId = generator.generate();

        assertThat(publicId).matches(BASE62_FOUR);
        verify(shopRepository, times(1)).existsByPublicId(publicId);
    }

    @Test
    void retriesWhileCollidingAndReturnsNextFreeValue() {
        when(shopRepository.existsByPublicId(anyString())).thenReturn(true, true, false);

        String publicId = generator.generate();

        assertThat(publicId).matches(BASE62_FOUR);
        verify(shopRepository, times(3)).existsByPublicId(anyString());
    }
}
