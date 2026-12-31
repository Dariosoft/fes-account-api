package com.friendlyeshop.account.model.dto.request;

public record AddressRequest(
        String label,
        String street,
        String number,
        String locality,
        String postalCode,
        String province) {
}
