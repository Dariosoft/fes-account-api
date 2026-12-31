package com.friendlyeshop.account.model;

import com.friendlyeshop.account.model.dto.in.AddressDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;

@Getter
@Entity
@Table(name = "addresses")
public class Address {
    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(length = 80)
    private String label;

    @Column(nullable = false, length = 120)
    private String street;

    @Column(nullable = false, length = 20)
    private String number;

    @Column(nullable = false, length = 120)
    private String locality;

    @Column(name = "postal_code", nullable = false, length = 10)
    private String postalCode;

    @Column(nullable = false, length = 120)
    private String province;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Address() {
    }

    public static Address open(UUID accountId, AddressDetails details, Instant now) {
        Instant createdAt = Objects.requireNonNull(now, "now");
        Address address = new Address();
        address.id = UUID.randomUUID();
        address.accountId = Objects.requireNonNull(accountId, "accountId");
        address.applyDetails(details);
        address.createdAt = createdAt;
        address.updatedAt = createdAt;
        return address;
    }

    public void replace(AddressDetails details, Instant now) {
        applyDetails(details);
        this.updatedAt = Objects.requireNonNull(now, "now");
    }

    private void applyDetails(AddressDetails details) {
        AddressDetails values = Objects.requireNonNull(details, "details");
        this.label = values.label();
        this.street = Objects.requireNonNull(values.street(), "street");
        this.number = Objects.requireNonNull(values.number(), "number");
        this.locality = Objects.requireNonNull(values.locality(), "locality");
        this.postalCode = Objects.requireNonNull(values.postalCode(), "postalCode");
        this.province = Objects.requireNonNull(values.province(), "province");
    }
}
