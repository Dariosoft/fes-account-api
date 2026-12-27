package com.friendlyeshop.account.messaging.rabbit.publisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.friendlyeshop.account.config.RabbitEmailConfig;
import com.friendlyeshop.account.constants.EmailMessaging;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailMessage;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailVariables;
import com.friendlyeshop.account.model.enums.EmailTemplate;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;

@ExtendWith(MockitoExtension.class)
class AccountEmailPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void publishesToAccountsExchangeWithRoutingKeyAndJsonPayload() throws Exception {
        AccountEmailPublisher publisher = new AccountEmailPublisher(rabbitTemplate);
        UUID messageId = UUID.randomUUID();
        AccountEmailVariables variables = new AccountEmailVariables(
                "http://store.example.test/auth/verify-email?token=abc", 15, "Ada Lovelace");
        AccountEmailMessage message = new AccountEmailMessage(
                messageId, EmailTemplate.ACCOUNT_VERIFICATION, "ada@example.com", variables);

        publisher.publish(message);

        verify(rabbitTemplate).convertAndSend(EmailMessaging.EXCHANGE, EmailMessaging.ROUTING_KEY, message);
        MessageConverter converter = new RabbitEmailConfig().messageConverter();
        Message amqpMessage = converter.toMessage(message, new MessageProperties());
        String json = new String(amqpMessage.getBody(), StandardCharsets.UTF_8);
        JsonNode payload = new ObjectMapper().readTree(json);
        assertThat(payload.get("messageId").asText()).isEqualTo(messageId.toString());
        assertThat(payload.get("template").asText()).isEqualTo("ACCOUNT_VERIFICATION");
        assertThat(payload.get("to").asText()).isEqualTo("ada@example.com");
        assertThat(payload.get("variables").get("actionUrl").asText())
                .isEqualTo("http://store.example.test/auth/verify-email?token=abc");
        assertThat(payload.get("variables").get("expiresInMinutes").asInt()).isEqualTo(15);
        assertThat(payload.get("variables").get("recipientName").asText()).isEqualTo("Ada Lovelace");
    }
}
