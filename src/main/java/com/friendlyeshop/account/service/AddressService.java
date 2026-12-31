package com.friendlyeshop.account.service;

import com.friendlyeshop.account.exception.AddressNotFoundException;
import com.friendlyeshop.account.model.Address;
import com.friendlyeshop.account.model.dto.in.AddressDetails;
import com.friendlyeshop.account.model.dto.out.AddressResponse;
import com.friendlyeshop.account.repository.AddressRepository;
import com.friendlyeshop.account.validation.AddressDataValidator;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AddressService {
    private final AddressRepository addressRepository;

    private final AddressDataValidator addressDataValidator;

    public AddressService(AddressRepository addressRepository, AddressDataValidator addressDataValidator) {
        this.addressRepository = addressRepository;
        this.addressDataValidator = addressDataValidator;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listOwn(UUID accountId) {
        return addressRepository.findByAccountIdOrderByCreatedAtDesc(accountId).stream()
                .map(AddressResponse::from)
                .toList();
    }

    @Transactional
    public AddressResponse create(UUID accountId, AddressDetails details) {
        AddressDetails normalized = addressDataValidator.validate(details);
        Address saved = addressRepository.save(Address.open(accountId, normalized, Instant.now()));
        return AddressResponse.from(saved);
    }

    @Transactional
    public AddressResponse update(UUID accountId, UUID addressId, AddressDetails details) {
        Address address = findOwn(accountId, addressId);
        AddressDetails normalized = addressDataValidator.validate(details);
        address.replace(normalized, Instant.now());
        return AddressResponse.from(addressRepository.save(address));
    }

    @Transactional
    public void delete(UUID accountId, UUID addressId) {
        Address address = findOwn(accountId, addressId);
        addressRepository.delete(address);
    }

    private Address findOwn(UUID accountId, UUID addressId) {
        return addressRepository.findByIdAndAccountId(addressId, accountId)
                .orElseThrow(AddressNotFoundException::new);
    }
}
