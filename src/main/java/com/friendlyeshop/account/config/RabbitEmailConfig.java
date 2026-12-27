package com.friendlyeshop.account.config;

import com.friendlyeshop.account.constants.EmailMessaging;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class RabbitEmailConfig {

    @Bean
    public TopicExchange accountEmailsExchange() {
        return new TopicExchange(EmailMessaging.EXCHANGE, true, false);
    }

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
