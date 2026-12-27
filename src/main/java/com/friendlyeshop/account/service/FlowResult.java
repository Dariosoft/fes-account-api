package com.friendlyeshop.account.service;

import java.util.UUID;

public record FlowResult(String returnTo, UUID sessionId) {
}
