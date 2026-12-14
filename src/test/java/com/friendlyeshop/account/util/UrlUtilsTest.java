package com.friendlyeshop.account.util;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class UrlUtilsTest {

    @Test
    void joinsBaseWithoutTrailingSlash() {
        assertThat(UrlUtils.join("http://api.example.test", "/accounts/shops/x/image"))
                .isEqualTo("http://api.example.test/accounts/shops/x/image");
    }

    @Test
    void joinsBaseWithTrailingSlashWithoutDoubleSlash() {
        assertThat(UrlUtils.join("http://api.example.test/", "/accounts/shops/x/image"))
                .isEqualTo("http://api.example.test/accounts/shops/x/image");
    }

    @Test
    void joinsPathWithoutLeadingSlash() {
        assertThat(UrlUtils.join("http://api.example.test", "accounts/shops/x/image"))
                .isEqualTo("http://api.example.test/accounts/shops/x/image");
    }
}
