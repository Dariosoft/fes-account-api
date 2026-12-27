package com.friendlyeshop.account.messaging.rabbit.publisher;

import com.friendlyeshop.account.constants.EmailMessaging;
import com.friendlyeshop.account.messaging.rabbit.model.dto.AccountEmailMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class AccountEmailPublisher {
    private final RabbitTemplate rabbitTemplate;

    public AccountEmailPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(AccountEmailMessage message) {
        rabbitTemplate.convertAndSend(EmailMessaging.EXCHANGE, EmailMessaging.ROUTING_KEY, message);
    }
}
