package com.friendlyeshop.account.model;

import static org.assertj.core.api.Assertions.assertThat;
import com.friendlyeshop.account.model.enums.ContactMethod;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopSpecTest {
    private static final UUID SHOP_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    void openCreatesSingleRowWithGivenValuesAndDefaultEmailMethod() {
        ShopSpec spec = ShopSpec.open(SHOP_ID, null, "owner@example.com", null);

        assertThat(spec.getId()).isNotNull();
        assertThat(spec.getShopId()).isEqualTo(SHOP_ID);
        assertThat(spec.getWhatsappPhone()).isNull();
        assertThat(spec.getContactEmail()).isEqualTo("owner@example.com");
        assertThat(spec.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
    }

    @Test
    void updateValuesChangesOnlyTheThreeEditableValues() {
        ShopSpec spec = ShopSpec.open(SHOP_ID, null, "owner@example.com", ContactMethod.EMAIL);
        UUID id = spec.getId();

        spec.updateValues("+5491123456789", "sales@example.com", ContactMethod.WHATSAPP);

        assertThat(spec.getId()).isEqualTo(id);
        assertThat(spec.getShopId()).isEqualTo(SHOP_ID);
        assertThat(spec.getWhatsappPhone()).isEqualTo("+5491123456789");
        assertThat(spec.getContactEmail()).isEqualTo("sales@example.com");
        assertThat(spec.getContactMethod()).isEqualTo(ContactMethod.WHATSAPP);
    }

    @Test
    void exposesExactlyTheFiveContractFields() {
        assertThat(ShopSpec.class.getDeclaredFields())
                .extracting(field -> field.getName())
                .containsExactlyInAnyOrder(
                        "id", "shopId", "whatsappPhone", "contactEmail", "contactMethod");
    }
}
