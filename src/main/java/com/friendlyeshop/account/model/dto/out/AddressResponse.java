package com.friendlyeshop.account.model.dto.out;

import com.friendlyeshop.account.model.Address;
import java.util.UUID;

public record AddressResponse(
        UUID id,
        String label,
        String street,
        String number,
        String locality,
        String postalCode,
        String province) {

    public static AddressResponse from(Address address) {
        return new AddressResponse(
                address.getId(),
                address.getLabel(),
                address.getStreet(),
                address.getNumber(),
                address.getLocality(),
                address.getPostalCode(),
                address.getProvince());
    }
}
