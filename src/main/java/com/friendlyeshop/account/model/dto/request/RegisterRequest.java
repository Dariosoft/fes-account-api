package com.friendlyeshop.account.model.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

public record RegisterRequest(
        String email,
        String password,
        String firstName,
        String lastName,
        @JsonProperty("return_to") String returnTo) {
}
