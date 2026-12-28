package com.friendlyeshop.account.model.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ResendVerificationRequest(
        String email, @JsonProperty("return_to") String returnTo) {
}
