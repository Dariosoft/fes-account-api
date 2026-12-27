package com.friendlyeshop.account.messaging.rabbit.model.dto;

public record AccountEmailVariables(String actionUrl, int expiresInMinutes, String recipientName) {
}
