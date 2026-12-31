package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.exception.InvalidAddressRequestException;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import org.springframework.stereotype.Component;

@Component
public class AddressDataValidator {
    static final String LABEL_TOO_LONG_MESSAGE = "La etiqueta no puede superar los 80 caracteres.";

    static final String STREET_REQUIRED_MESSAGE = "La calle es obligatoria.";

    static final String STREET_TOO_LONG_MESSAGE = "La calle no puede superar los 120 caracteres.";

    static final String NUMBER_REQUIRED_MESSAGE = "El número es obligatorio.";

    static final String NUMBER_TOO_LONG_MESSAGE = "El número no puede superar los 20 caracteres.";

    static final String LOCALITY_REQUIRED_MESSAGE = "La localidad es obligatoria.";

    static final String LOCALITY_TOO_LONG_MESSAGE = "La localidad no puede superar los 120 caracteres.";

    static final String POSTAL_CODE_MESSAGE = "El código postal debe tener entre 3 y 10 caracteres.";

    static final String PROVINCE_REQUIRED_MESSAGE = "La provincia es obligatoria.";

    static final String PROVINCE_TOO_LONG_MESSAGE = "La provincia no puede superar los 120 caracteres.";

    private static final int LABEL_MAX_LENGTH = 80;

    private static final int STREET_MAX_LENGTH = 120;

    private static final int NUMBER_MAX_LENGTH = 20;

    private static final int LOCALITY_MAX_LENGTH = 120;

    private static final int POSTAL_CODE_MIN_LENGTH = 3;

    private static final int POSTAL_CODE_MAX_LENGTH = 10;

    private static final int PROVINCE_MAX_LENGTH = 120;

    public AddressDetails validate(AddressDetails details) {
        String label = optionalLabel(details.label());
        String street = requiredText(
                details.street(), STREET_REQUIRED_MESSAGE, STREET_TOO_LONG_MESSAGE, STREET_MAX_LENGTH);
        String number = requiredText(
                details.number(), NUMBER_REQUIRED_MESSAGE, NUMBER_TOO_LONG_MESSAGE, NUMBER_MAX_LENGTH);
        String locality = requiredText(
                details.locality(), LOCALITY_REQUIRED_MESSAGE, LOCALITY_TOO_LONG_MESSAGE, LOCALITY_MAX_LENGTH);
        String postalCode = postalCode(details.postalCode());
        String province = requiredText(
                details.province(), PROVINCE_REQUIRED_MESSAGE, PROVINCE_TOO_LONG_MESSAGE, PROVINCE_MAX_LENGTH);
        return new AddressDetails(label, street, number, locality, postalCode, province);
    }

    private static String optionalLabel(String rawLabel) {
        String label = strip(rawLabel);
        if (label.isEmpty()) {
            return null;
        }
        if (label.length() > LABEL_MAX_LENGTH) {
            throw new InvalidAddressRequestException(LABEL_TOO_LONG_MESSAGE);
        }
        return label;
    }

    private static String requiredText(String rawValue, String requiredMessage, String tooLongMessage, int maxLength) {
        String value = strip(rawValue);
        if (value.isEmpty()) {
            throw new InvalidAddressRequestException(requiredMessage);
        }
        if (value.length() > maxLength) {
            throw new InvalidAddressRequestException(tooLongMessage);
        }
        return value;
    }

    private static String postalCode(String rawPostalCode) {
        String postalCode = strip(rawPostalCode);
        if (postalCode.isEmpty()
                || postalCode.length() < POSTAL_CODE_MIN_LENGTH
                || postalCode.length() > POSTAL_CODE_MAX_LENGTH) {
            throw new InvalidAddressRequestException(POSTAL_CODE_MESSAGE);
        }
        return postalCode;
    }

    private static String strip(String value) {
        return value == null ? "" : value.strip();
    }
}
