package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.constants.ShopSpecDefaults;
import com.friendlyeshop.account.exception.InvalidShopSpecRequestException;
import com.friendlyeshop.account.model.dto.in.ShopSpecDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ShopSpecDataValidatorTest {
    private final ShopSpecDataValidator validator = new ShopSpecDataValidator(new EmailNormalizer());

    @Test
    void acceptsNullAndBlankWhatsappPhoneAsDisabled() {
        assertThat(validator.validate(details(null, "owner@example.com", "email")).whatsappPhone()).isNull();
        assertThat(validator.validate(details("   ", "owner@example.com", "email")).whatsappPhone()).isNull();
    }

    @Test
    void acceptsWhatsappPhoneWithEightToFifteenDigitsAndLeadingPlus() {
        assertThat(validator.validate(details("+12345678", "owner@example.com", "whatsapp")).whatsappPhone())
                .isEqualTo("+12345678");
        assertThat(validator.validate(details("+123456789012345", "owner@example.com", "whatsapp"))
                .whatsappPhone()).isEqualTo("+123456789012345");
        assertThat(validator.validate(details(" +5491123456789 ", "owner@example.com", "whatsapp"))
                .whatsappPhone()).isEqualTo("+5491123456789");
    }

    @ParameterizedTest
    @ValueSource(strings = {"+1234567", "+1234567890123456", "12345678", "+012345678", "abc", "+54 11 5555"})
    void rejectsMalformedWhatsappPhone(String whatsappPhone) {
        assertThatThrownBy(() -> validator.validate(details(whatsappPhone, "owner@example.com", "whatsapp")))
                .isInstanceOf(InvalidShopSpecRequestException.class)
                .hasMessage(ShopSpecDataValidator.WHATSAPP_PHONE_MESSAGE);
    }

    @Test
    void acceptsEmailAndWhatsappContactMethods() {
        assertThat(validator.validate(details(null, "owner@example.com", "email")).contactMethod())
                .isEqualTo("email");
        assertThat(validator.validate(details(null, "owner@example.com", "whatsapp")).contactMethod())
                .isEqualTo("whatsapp");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sms", "EMAIL", "WhatsApp", "", " "})
    void rejectsUnsupportedContactMethod(String contactMethod) {
        assertThatThrownBy(() -> validator.validate(details(null, "owner@example.com", contactMethod)))
                .isInstanceOf(InvalidShopSpecRequestException.class)
                .hasMessage(ShopSpecDataValidator.CONTACT_METHOD_MESSAGE);
    }

    @Test
    void rejectsMissingOrMalformedContactEmail() {
        assertThatThrownBy(() -> validator.validate(details(null, null, "email")))
                .isInstanceOf(InvalidShopSpecRequestException.class)
                .hasMessage(ShopSpecDataValidator.CONTACT_EMAIL_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details(null, "not-an-email", "email")))
                .isInstanceOf(InvalidShopSpecRequestException.class)
                .hasMessage(ShopSpecDataValidator.CONTACT_EMAIL_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details(null, "a b@example.com", "email")))
                .isInstanceOf(InvalidShopSpecRequestException.class)
                .hasMessage(ShopSpecDataValidator.CONTACT_EMAIL_MESSAGE);
    }

    @Test
    void keepsOwnerEmailCaseAndStripsOuterSpacesWithoutLowercasing() {
        assertThat(validator.validate(details(null, "  Owner@Example.COM  ", "email")).contactEmail())
                .isEqualTo("Owner@Example.COM");
    }

    @Test
    void exposesContractDefaults() {
        assertThat(ShopSpecDefaults.CONTACT_METHOD_EMAIL).isEqualTo("email");
        assertThat(ShopSpecDefaults.CONTACT_METHOD_WHATSAPP).isEqualTo("whatsapp");
        assertThat(ShopSpecDefaults.DEFAULT_CONTACT_METHOD).isEqualTo("email");
        assertThat(ShopSpecDefaults.WHATSAPP_PHONE_PATTERN).isEqualTo("^\\+[1-9][0-9]{7,14}$");
    }

    private static ShopSpecDetails details(String whatsappPhone, String contactEmail, String contactMethod) {
        return new ShopSpecDetails(whatsappPhone, contactEmail, contactMethod);
    }
}
