package com.friendlyeshop.account.model.enums;

import com.friendlyeshop.account.constants.ShopSpecDefaults;

public enum ContactMethod {
    EMAIL(ShopSpecDefaults.CONTACT_METHOD_EMAIL),
    WHATSAPP(ShopSpecDefaults.CONTACT_METHOD_WHATSAPP);

    private final String value;

    ContactMethod(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static ContactMethod fromValue(String value) {
        for (ContactMethod method : values()) {
            if (method.value.equals(value)) {
                return method;
            }
        }
        throw new IllegalArgumentException("Unknown contact method: " + value);
    }
}
