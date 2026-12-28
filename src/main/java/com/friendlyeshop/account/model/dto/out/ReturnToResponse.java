package com.friendlyeshop.account.model.dto.out;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ReturnToResponse(@JsonProperty("return_to") String returnTo) {
    public static ReturnToResponse from(String returnTo) {
        return new ReturnToResponse(returnTo);
    }
}
