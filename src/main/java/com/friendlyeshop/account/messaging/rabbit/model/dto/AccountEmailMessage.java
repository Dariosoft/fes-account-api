package com.friendlyeshop.account.messaging.rabbit.model.dto;

import com.friendlyeshop.account.model.enums.EmailTemplate;
import java.util.UUID;

public record AccountEmailMessage(
        UUID messageId, EmailTemplate template, String to, AccountEmailVariables variables) {
}
