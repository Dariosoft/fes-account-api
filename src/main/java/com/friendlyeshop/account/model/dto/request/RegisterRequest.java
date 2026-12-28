package com.friendlyeshop.account.model.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

public record RegisterRequest(
        String email,
        String password,
        String firstName,
        String lastName,
        String phone,
        @JsonProperty("return_to") String returnTo) {
}
