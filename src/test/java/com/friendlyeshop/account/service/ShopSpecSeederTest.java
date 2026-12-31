package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.model.ShopSpec;
import com.friendlyeshop.account.model.enums.ContactMethod;
import com.friendlyeshop.account.repository.ShopSpecRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShopSpecSeederTest {
    private static final UUID SHOP_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    private ShopSpecRepository shopSpecRepository;

    @Test
    void seedsOneRowWithOwnerEmailEmailMethodAndNullWhatsapp() {
        when(shopSpecRepository.save(org.mockito.ArgumentMatchers.any(ShopSpec.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ShopSpecSeeder seeder = new ShopSpecSeeder(shopSpecRepository);

        seeder.seedForShop(SHOP_ID, "owner@example.com");

        ArgumentCaptor<ShopSpec> captor = ArgumentCaptor.forClass(ShopSpec.class);
        verify(shopSpecRepository).save(captor.capture());
        ShopSpec saved = captor.getValue();
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getShopId()).isEqualTo(SHOP_ID);
        assertThat(saved.getWhatsappPhone()).isNull();
        assertThat(saved.getContactEmail()).isEqualTo("owner@example.com");
        assertThat(saved.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
    }
}
