package com.friendlyeshop.account.model.converters;

import com.friendlyeshop.account.model.enums.ContactMethod;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class ContactMethodConverter implements AttributeConverter<ContactMethod, String> {
    @Override
    public String convertToDatabaseColumn(ContactMethod attribute) {
        return attribute == null ? null : attribute.getValue();
    }

    @Override
    public ContactMethod convertToEntityAttribute(String dbData) {
        return dbData == null ? null : ContactMethod.fromValue(dbData);
    }
}
