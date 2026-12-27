package com.friendlyeshop.account.messaging.rabbit;

import static org.assertj.core.api.Assertions.assertThat;
import com.friendlyeshop.account.config.RabbitEmailConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class RabbitEmailConfigTest {

    @Test
    void loadsDurableAccountsExchangeAndJsonConverterWithoutBroker() {
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext(RabbitEmailConfig.class)) {
            TopicExchange exchange = context.getBean(TopicExchange.class);

            assertThat(exchange.getName()).isEqualTo("accounts");
            assertThat(exchange.isDurable()).isTrue();
            assertThat(exchange.isAutoDelete()).isFalse();
            assertThat(context.getBean(Jackson2JsonMessageConverter.class)).isNotNull();
        }
    }
}
