package com.friendlyeshop.account.model.dto.in;

import com.friendlyeshop.account.model.dto.request.AddressRequest;

public record AddressDetails(
        String label,
        String street,
        String number,
        String locality,
        String postalCode,
        String province) {

    public static AddressDetails from(AddressRequest request) {
        return new AddressDetails(
                request.label(),
                request.street(),
                request.number(),
                request.locality(),
                request.postalCode(),
                request.province());
    }
}
