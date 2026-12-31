package com.friendlyeshop.account.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.friendlyeshop.account.exception.InvalidAddressRequestException;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import org.junit.jupiter.api.Test;

class AddressDataValidatorTest {
    private final AddressDataValidator validator = new AddressDataValidator();

    @Test
    void trimsOuterSpacesOfEveryField() {
        AddressDetails normalized = validator.validate(details(
                "  Casa  ", "  Av. Siempre Viva  ", "  742  ", "  Springfield  ", "  1234  ", "  Buenos Aires  "));

        assertThat(normalized).isEqualTo(new AddressDetails(
                "Casa", "Av. Siempre Viva", "742", "Springfield", "1234", "Buenos Aires"));
    }

    @Test
    void mapsNullOrBlankLabelToNull() {
        assertThat(validator.validate(details(null, "Calle", "1", "Localidad", "123", "Provincia")).label())
                .isNull();
        assertThat(validator.validate(details("   ", "Calle", "1", "Localidad", "123", "Provincia")).label())
                .isNull();
    }

    @Test
    void acceptsLabelOfExactlyEightyCharactersAndRejectsEightyOne() {
        assertThat(validator.validate(details("a".repeat(80), "Calle", "1", "Localidad", "123", "Provincia"))
                .label()).hasSize(80);
        assertThatThrownBy(() -> validator.validate(
                        details("a".repeat(81), "Calle", "1", "Localidad", "123", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.LABEL_TOO_LONG_MESSAGE);
    }

    @Test
    void acceptsRequiredFieldsAtMaximumLengthAndRejectsOneExtraCharacter() {
        String street = "s".repeat(120);
        String number = "n".repeat(20);
        String locality = "l".repeat(120);
        String province = "p".repeat(120);
        AddressDetails normalized = validator.validate(details("Casa", street, number, locality, "1234", province));
        assertThat(normalized.street()).hasSize(120);
        assertThat(normalized.number()).hasSize(20);
        assertThat(normalized.locality()).hasSize(120);
        assertThat(normalized.province()).hasSize(120);

        assertThatThrownBy(() -> validator.validate(
                        details("Casa", street + "s", number, locality, "1234", province)))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.STREET_TOO_LONG_MESSAGE);
        assertThatThrownBy(() -> validator.validate(
                        details("Casa", street, number + "n", locality, "1234", province)))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.NUMBER_TOO_LONG_MESSAGE);
        assertThatThrownBy(() -> validator.validate(
                        details("Casa", street, number, locality + "l", "1234", province)))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.LOCALITY_TOO_LONG_MESSAGE);
        assertThatThrownBy(() -> validator.validate(
                        details("Casa", street, number, locality, "1234", province + "p")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.PROVINCE_TOO_LONG_MESSAGE);
    }

    @Test
    void acceptsPostalCodeBetweenThreeAndTenCharactersAndRejectsOutsideTheRange() {
        assertThat(validator.validate(details(null, "Calle", "1", "Localidad", "123", "Provincia")).postalCode())
                .isEqualTo("123");
        assertThat(validator.validate(details(null, "Calle", "1", "Localidad", "1234567890", "Provincia"))
                .postalCode()).isEqualTo("1234567890");

        assertThatThrownBy(() -> validator.validate(
                        details(null, "Calle", "1", "Localidad", "12", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.POSTAL_CODE_MESSAGE);
        assertThatThrownBy(() -> validator.validate(
                        details(null, "Calle", "1", "Localidad", "12345678901", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.POSTAL_CODE_MESSAGE);
    }

    @Test
    void rejectsMissingOrBlankRequiredFields() {
        assertThatThrownBy(() -> validator.validate(details("Casa", null, "1", "Localidad", "123", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.STREET_REQUIRED_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details("Casa", "   ", "1", "Localidad", "123", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.STREET_REQUIRED_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details("Casa", "Calle", null, "Localidad", "123", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.NUMBER_REQUIRED_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details("Casa", "Calle", "1", "  ", "123", "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.LOCALITY_REQUIRED_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details("Casa", "Calle", "1", "Localidad", null, "Provincia")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.POSTAL_CODE_MESSAGE);
        assertThatThrownBy(() -> validator.validate(details("Casa", "Calle", "1", "Localidad", "123", " ")))
                .isInstanceOf(InvalidAddressRequestException.class)
                .hasMessage(AddressDataValidator.PROVINCE_REQUIRED_MESSAGE);
    }

    private static AddressDetails details(
            String label, String street, String number, String locality, String postalCode, String province) {
        return new AddressDetails(label, street, number, locality, postalCode, province);
    }
}
