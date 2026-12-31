package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.exception.InvalidShopSpecRequestException;
import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.ShopSpec;
import com.friendlyeshop.account.model.dto.in.ShopSpecDetails;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.dto.out.ShopSpecResponse;
import com.friendlyeshop.account.model.dto.request.ShopSpecUpdateRequest;
import com.friendlyeshop.account.model.enums.ContactMethod;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import com.friendlyeshop.account.repository.ShopSpecRepository;
import com.friendlyeshop.account.validation.EmailNormalizer;
import com.friendlyeshop.account.validation.ShopSpecDataValidator;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ShopSpecServiceTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID SHOP_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    @Mock
    private ShopRepository shopRepository;

    @Mock
    private ShopSpecRepository shopSpecRepository;

    @Mock
    private AccountRepository accountRepository;

    private ShopSpecService shopSpecService;

    private Shop shop;

    private ShopSpec shopSpec;

    @BeforeEach
    void setUp() {
        shopSpecService = new ShopSpecService(
                shopRepository,
                shopSpecRepository,
                accountRepository,
                new ShopSpecDataValidator(new EmailNormalizer()));
        shop = Shop.open(
                ACCOUNT_ID,
                new ShopDetails("Tienda", null),
                ShopIdentityDetails.from("tienda", "aB3x"),
                NOW);
        shopSpec = ShopSpec.open(
                shop.getId(), null, "owner@example.com", ContactMethod.EMAIL);
    }

    @Test
    void getsOwnSingleObjectForAccountWithShop() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));
        when(shopSpecRepository.findByShopId(shop.getId())).thenReturn(Optional.of(shopSpec));

        ShopSpecResponse response = shopSpecService.getOwn(ACCOUNT_ID);

        assertThat(response.id()).isEqualTo(shopSpec.getId());
        assertThat(response.shopId()).isEqualTo(shop.getId());
        assertThat(response.whatsappPhone()).isNull();
        assertThat(response.contactEmail()).isEqualTo("owner@example.com");
        assertThat(response.contactMethod()).isEqualTo("email");
        verify(shopSpecRepository, never()).save(any(ShopSpec.class));
    }

    @Test
    void reportsMissingOwnShopOnGet() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopSpecService.getOwn(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("Todavía no configuraste tu tienda.");
                });

        verifyNoInteractions(shopSpecRepository);
    }

    @Test
    void savesOwnSpecUpdatingOnlyTheThreeValuesAndKeepingIdAndShopId() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));
        when(shopSpecRepository.findByShopId(shop.getId())).thenReturn(Optional.of(shopSpec));
        when(shopSpecRepository.save(any(ShopSpec.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UUID originalId = shopSpec.getId();

        ShopSpecResponse response = shopSpecService.saveOwn(ACCOUNT_ID, new ShopSpecDetails(
                " +5491123456789 ", " sales@example.com ", "whatsapp"));

        assertThat(shopSpec.getId()).isEqualTo(originalId);
        assertThat(shopSpec.getShopId()).isEqualTo(shop.getId());
        assertThat(shopSpec.getWhatsappPhone()).isEqualTo("+5491123456789");
        assertThat(shopSpec.getContactEmail()).isEqualTo("sales@example.com");
        assertThat(shopSpec.getContactMethod()).isEqualTo(ContactMethod.WHATSAPP);
        assertThat(response.id()).isEqualTo(originalId);
        assertThat(response.shopId()).isEqualTo(shop.getId());
        assertThat(response.whatsappPhone()).isEqualTo("+5491123456789");
        assertThat(response.contactEmail()).isEqualTo("sales@example.com");
        assertThat(response.contactMethod()).isEqualTo("whatsapp");
        verify(shopSpecRepository).save(shopSpec);
    }

    @Test
    void savesOwnSpecWithEmptyWhatsappPhoneAsDisabled() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));
        when(shopSpecRepository.findByShopId(shop.getId())).thenReturn(Optional.of(shopSpec));
        when(shopSpecRepository.save(any(ShopSpec.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShopSpecResponse response = shopSpecService.saveOwn(
                ACCOUNT_ID, new ShopSpecDetails("   ", "owner@example.com", "email"));

        assertThat(response.whatsappPhone()).isNull();
        assertThat(shopSpec.getWhatsappPhone()).isNull();
    }

    @Test
    void reportsMissingOwnShopOnSaveWithoutSaving() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopSpecService.saveOwn(
                        ACCOUNT_ID, new ShopSpecDetails(null, "owner@example.com", "email")))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("Todavía no configuraste tu tienda.");
                });

        verifyNoInteractions(shopSpecRepository);
    }

    @Test
    void rejectsInvalidWhatsappEmailOrContactMethodWithoutChangingTheRow() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));
        when(shopSpecRepository.findByShopId(shop.getId())).thenReturn(Optional.of(shopSpec));

        assertThatThrownBy(() -> shopSpecService.saveOwn(
                        ACCOUNT_ID, new ShopSpecDetails("+1234567", "owner@example.com", "whatsapp")))
                .isInstanceOf(InvalidShopSpecRequestException.class);
        assertThatThrownBy(() -> shopSpecService.saveOwn(
                        ACCOUNT_ID, new ShopSpecDetails(null, "not-an-email", "email")))
                .isInstanceOf(InvalidShopSpecRequestException.class);
        assertThatThrownBy(() -> shopSpecService.saveOwn(
                        ACCOUNT_ID, new ShopSpecDetails(null, "owner@example.com", "sms")))
                .isInstanceOf(InvalidShopSpecRequestException.class);

        assertThat(shopSpec.getWhatsappPhone()).isNull();
        assertThat(shopSpec.getContactEmail()).isEqualTo("owner@example.com");
        assertThat(shopSpec.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
        verify(shopSpecRepository, never()).save(any(ShopSpec.class));
    }

    @Test
    void readsByAccountWithoutMutatingOrSaving() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));
        when(shopSpecRepository.findByShopId(shop.getId())).thenReturn(Optional.of(shopSpec));

        ShopSpecResponse response = shopSpecService.getByAccount(ACCOUNT_ID);

        assertThat(response.id()).isEqualTo(shopSpec.getId());
        assertThat(response.shopId()).isEqualTo(shop.getId());
        assertThat(response.whatsappPhone()).isNull();
        assertThat(response.contactEmail()).isEqualTo("owner@example.com");
        assertThat(response.contactMethod()).isEqualTo("email");
        assertThat(shopSpec.getContactEmail()).isEqualTo("owner@example.com");
        assertThat(shopSpec.getContactMethod()).isEqualTo(ContactMethod.EMAIL);
        verify(accountRepository).existsById(ACCOUNT_ID);
        verify(shopSpecRepository, never()).save(any(ShopSpec.class));
        verify(shopRepository, never()).save(any(Shop.class));
    }

    @Test
    void readsByAccountReportsMissingAccount() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(false);

        assertThatThrownBy(() -> shopSpecService.getByAccount(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("ACCOUNT_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("La cuenta indicada no existe.");
                });

        verifyNoInteractions(shopRepository, shopSpecRepository);
    }

    @Test
    void readsByAccountReportsAccountWithoutShop() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopSpecService.getByAccount(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("La tienda indicada no tiene configuración.");
                });

        verifyNoInteractions(shopSpecRepository);
    }

    @Test
    void readsByAccountReportsShopWithoutSpecRow() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));
        when(shopSpecRepository.findByShopId(shop.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopSpecService.getByAccount(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("La tienda indicada no tiene configuración.");
                });

        verify(shopSpecRepository, never()).save(any(ShopSpec.class));
    }

    @Test
    void rejectsRowListsBecauseTheContractIsASingleObjectWithThreeValues() {
        assertThat(ShopSpecUpdateRequest.class.getRecordComponents())
                .extracting(component -> component.getName())
                .containsExactly("whatsappPhone", "contactEmail", "contactMethod");
        assertThat(ShopSpecResponse.class.getRecordComponents())
                .extracting(component -> component.getName())
                .containsExactly("id", "shopId", "whatsappPhone", "contactEmail", "contactMethod");
    }
}
