package com.friendlyeshop.account.model.dto.request;

public record ResetPasswordRequest(String token, String password) {
}
