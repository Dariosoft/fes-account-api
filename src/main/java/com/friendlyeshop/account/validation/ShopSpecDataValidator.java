package com.friendlyeshop.account.validation;

import com.friendlyeshop.account.constants.ShopSpecDefaults;
import com.friendlyeshop.account.exception.InvalidShopSpecRequestException;
import com.friendlyeshop.account.model.dto.in.ShopSpecDetails;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class ShopSpecDataValidator {
    static final String CONTACT_EMAIL_MESSAGE = "Ingresá un email de contacto válido.";

    static final String CONTACT_METHOD_MESSAGE = "El método de contacto debe ser email o whatsapp.";

    static final String WHATSAPP_PHONE_MESSAGE =
            "El teléfono de WhatsApp debe tener el formato internacional E.164.";

    private static final Pattern WHATSAPP_PATTERN =
            Pattern.compile(ShopSpecDefaults.WHATSAPP_PHONE_PATTERN);

    private final EmailNormalizer emailNormalizer;

    public ShopSpecDataValidator(EmailNormalizer emailNormalizer) {
        this.emailNormalizer = emailNormalizer;
    }

    public ShopSpecDetails validate(ShopSpecDetails details) {
        String contactEmail = contactEmail(details.contactEmail());
        String contactMethod = contactMethod(details.contactMethod());
        String whatsappPhone = whatsappPhone(details.whatsappPhone());
        return new ShopSpecDetails(whatsappPhone, contactEmail, contactMethod);
    }

    private String contactEmail(String rawContactEmail) {
        if (!emailNormalizer.isValidFormat(rawContactEmail)) {
            throw new InvalidShopSpecRequestException(CONTACT_EMAIL_MESSAGE);
        }
        return rawContactEmail.strip();
    }

    private static String contactMethod(String contactMethod) {
        if (!ShopSpecDefaults.CONTACT_METHOD_EMAIL.equals(contactMethod)
                && !ShopSpecDefaults.CONTACT_METHOD_WHATSAPP.equals(contactMethod)) {
            throw new InvalidShopSpecRequestException(CONTACT_METHOD_MESSAGE);
        }
        return contactMethod;
    }

    private static String whatsappPhone(String rawWhatsappPhone) {
        if (rawWhatsappPhone == null) {
            return null;
        }
        String whatsappPhone = rawWhatsappPhone.strip();
        if (whatsappPhone.isEmpty()) {
            return null;
        }
        if (!WHATSAPP_PATTERN.matcher(whatsappPhone).matches()) {
            throw new InvalidShopSpecRequestException(WHATSAPP_PHONE_MESSAGE);
        }
        return whatsappPhone;
    }
}
