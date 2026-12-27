package com.friendlyeshop.account.model.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ForgotPasswordRequest(
        String email, @JsonProperty("return_to") String returnTo) {
}
