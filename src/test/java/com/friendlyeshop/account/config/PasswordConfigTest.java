package com.friendlyeshop.account.config;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordConfigTest {

    @Test
    void exposesABcryptPasswordEncoderBean() {
        try (AnnotationConfigApplicationContext context =
                new AnnotationConfigApplicationContext(PasswordConfig.class)) {
            PasswordEncoder encoder = context.getBean(PasswordEncoder.class);

            assertThat(encoder).isInstanceOf(BCryptPasswordEncoder.class);
            assertThat(encoder.matches("secret-pass", encoder.encode("secret-pass"))).isTrue();
        }
    }
}
