package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.converters.ContactMethodConverter;
import com.friendlyeshop.account.model.enums.ContactMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "shop_specs")
public class ShopSpec {
    @Id
    private UUID id;

    @Column(name = "shop_id", nullable = false, unique = true)
    private UUID shopId;

    @Column(name = "whatsapp_phone", length = 20)
    private String whatsappPhone;

    @Column(name = "contact_email", nullable = false, length = 320)
    private String contactEmail;

    @Convert(converter = ContactMethodConverter.class)
    @Column(name = "contact_method", nullable = false, length = 20)
    private ContactMethod contactMethod;

    protected ShopSpec() {
    }

    public static ShopSpec open(
            UUID shopId, String whatsappPhone, String contactEmail, ContactMethod contactMethod) {
        ShopSpec shopSpec = new ShopSpec();
        shopSpec.id = UUID.randomUUID();
        shopSpec.shopId = Objects.requireNonNull(shopId, "shopId");
        shopSpec.whatsappPhone = whatsappPhone;
        shopSpec.contactEmail = Objects.requireNonNull(contactEmail, "contactEmail");
        shopSpec.contactMethod = contactMethod == null ? ContactMethod.EMAIL : contactMethod;
        return shopSpec;
    }

    public void updateValues(String whatsappPhone, String contactEmail, ContactMethod contactMethod) {
        this.whatsappPhone = whatsappPhone;
        this.contactEmail = Objects.requireNonNull(contactEmail, "contactEmail");
        this.contactMethod = contactMethod == null ? ContactMethod.EMAIL : contactMethod;
    }
}
