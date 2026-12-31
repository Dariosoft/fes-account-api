package com.friendlyeshop.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.friendlyeshop.account.client.storage.ImageStorage;
import com.friendlyeshop.account.client.storage.StoredImage;
import com.friendlyeshop.account.config.AuthProperties;
import com.friendlyeshop.account.exception.InvalidShopImageException;
import com.friendlyeshop.account.exception.InvalidShopRequestException;
import com.friendlyeshop.account.exception.ShopNotFoundException;
import com.friendlyeshop.account.model.Account;
import com.friendlyeshop.account.model.Shop;
import com.friendlyeshop.account.model.dto.in.ShopDetails;
import com.friendlyeshop.account.model.dto.in.ShopIdentityDetails;
import com.friendlyeshop.account.model.dto.in.ShopImageContentDetails;
import com.friendlyeshop.account.model.dto.in.ShopThemeDetails;
import com.friendlyeshop.account.model.dto.out.ShopResponse;
import com.friendlyeshop.account.model.dto.out.ShopThemeResponse;
import com.friendlyeshop.account.repository.AccountRepository;
import com.friendlyeshop.account.repository.ShopRepository;
import com.friendlyeshop.account.validation.ShopSlugValidator;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class ShopServiceTest {
    private static final UUID ACCOUNT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID OTHER_ACCOUNT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final Instant NOW = Instant.parse("2026-09-26T12:00:00Z");

    private static final String BASE_URL = "http://api.example.test";

    private static final int MAX_LOGO_BYTES = 10_485_760;

    private static final ShopThemeDetails THEME = new ShopThemeDetails(
            "#111111", "#222222", "#333333", "#444444", "#555555");

    @Mock
    private ShopRepository shopRepository;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private ImageStorage imageStorage;

    @Mock
    private ShopPublicIdGenerator shopPublicIdGenerator;

    @Mock
    private ShopSpecSeeder shopSpecSeeder;

    private AuthProperties authProperties;

    private ShopService shopService;

    @BeforeEach
    void setUp() {
        authProperties = new AuthProperties();
        authProperties.setPublicApiBaseUrl(BASE_URL);
        shopService = new ShopService(
                shopRepository, accountRepository, imageStorage, authProperties,
                new ShopSlugService(new ShopSlugValidator()), shopPublicIdGenerator, shopSpecSeeder);
        lenient().when(shopPublicIdGenerator.generate()).thenReturn("aB3x");
        Account owner = Account.openManual("owner@example.com", "hash", "Owner", "User", NOW);
        lenient().when(accountRepository.findById(any(UUID.class))).thenReturn(Optional.of(owner));
    }

    @Test
    void firstSaveCreatesShopWithNameDescriptionAndColors() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShopResponse response = shopService.saveOwnShop(
                ACCOUNT_ID, details("  Tienda de Ada  ", "  Cosas  "));

        Shop saved = captureSavedShop();
        assertThat(saved.getAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(saved.getName()).isEqualTo("Tienda de Ada");
        assertThat(saved.getDescription()).isEqualTo("Cosas");
        assertThat(saved.getTheme().getPrimaryColor()).isEqualTo("#333333");
        assertThat(saved.getSlug()).isEqualTo("tienda-de-ada");
        assertThat(saved.getPublicId()).isEqualTo("aB3x");
        assertThat(response.logoUrl()).isNull();
        assertThat(response).isEqualTo(new ShopResponse(
                ACCOUNT_ID,
                "tienda-de-ada",
                "aB3x",
                "Tienda de Ada",
                "Cosas",
                new ShopThemeResponse("#111111", "#222222", "#333333", "#444444", "#555555"),
                null));
    }

    @Test
    void firstSaveWithValidSlugKeepsProvidedSlug() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShopResponse response = shopService.saveOwnShop(
                ACCOUNT_ID, detailsWithIdentity("Tienda de Ada", "mi-marca", null));

        Shop saved = captureSavedShop();
        assertThat(saved.getSlug()).isEqualTo("mi-marca");
        assertThat(saved.getPublicId()).isEqualTo("aB3x");
        assertThat(response.slug()).isEqualTo("mi-marca");
        assertThat(response.publicId()).isEqualTo("aB3x");
    }

    @Test
    void firstSaveIgnoresPublicIdProvidedByClient() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(ACCOUNT_ID, detailsWithIdentity("Tienda de Ada", null, "ZZZZ"));

        Shop saved = captureSavedShop();
        assertThat(saved.getPublicId()).isEqualTo("aB3x");
        assertThat(saved.getSlug()).isEqualTo("tienda-de-ada");
    }

    @Test
    void firstSaveRetriesPublicIdCollisionUntilFree() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(shopRepository.existsByPublicId(anyString())).thenReturn(true, false);
        ShopService serviceWithRealGenerator = new ShopService(
                shopRepository, accountRepository, imageStorage, authProperties,
                new ShopSlugService(new ShopSlugValidator()), new ShopPublicIdGenerator(shopRepository),
                shopSpecSeeder);

        serviceWithRealGenerator.saveOwnShop(ACCOUNT_ID, details("Tienda de Ada", null));

        Shop saved = captureSavedShop();
        assertThat(saved.getPublicId()).matches("^[A-Za-z0-9]{4}$");
        verify(shopRepository, times(2)).existsByPublicId(anyString());
    }

    @Test
    void rejectsInvalidOrReservedProvidedSlugWithoutSaving() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopService.saveOwnShop(
                        ACCOUNT_ID, detailsWithIdentity("Tienda", "Mi Tienda", null)))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage())
                                .startsWith("El slug solo puede tener minúsculas"));
        assertThatThrownBy(() -> shopService.saveOwnShop(
                        ACCOUNT_ID, detailsWithIdentity("Tienda", "admin", null)))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo("Ese slug está reservado. Elegí otro."));

        verify(shopRepository, never()).save(any(Shop.class));
        verifyNoInteractions(imageStorage);
    }

    @Test
    void secondSaveUpdatesTheSameShopWithoutCreatingAnother() {
        Shop existing = openShop(ACCOUNT_ID, details("Vieja", "Vieja descripción"));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShopResponse response = shopService.saveOwnShop(ACCOUNT_ID, details("Nueva", null));

        Shop saved = captureSavedShop();
        assertThat(saved.getId()).isEqualTo(existing.getId());
        assertThat(saved.getName()).isEqualTo("Nueva");
        assertThat(saved.getDescription()).isNull();
        assertThat(response.logoUrl()).isNull();
    }

    @Test
    void savingOnlyTouchesTheAccountPassedByTheController() {
        when(shopRepository.findByAccountId(OTHER_ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(OTHER_ACCOUNT_ID, details("Tienda B", null));

        verify(shopRepository, never()).findByAccountId(ACCOUNT_ID);
        assertThat(captureSavedShop().getAccountId()).isEqualTo(OTHER_ACCOUNT_ID);
    }

    @Test
    void updateKeepsPublicIdWhenOmitted() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShopResponse response = shopService.saveOwnShop(ACCOUNT_ID, details("Tienda nueva", null));

        Shop saved = captureSavedShop();
        assertThat(saved.getPublicId()).isEqualTo("aB3x");
        assertThat(saved.getSlug()).isEqualTo("tienda-nueva");
        assertThat(response.publicId()).isEqualTo("aB3x");
        assertThat(response.slug()).isEqualTo("tienda-nueva");
    }

    @Test
    void updateKeepsPublicIdWhenEqual() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(
                ACCOUNT_ID, detailsWithIdentity("Tienda nueva", "nueva-marca", "aB3x"));

        Shop saved = captureSavedShop();
        assertThat(saved.getPublicId()).isEqualTo("aB3x");
        assertThat(saved.getSlug()).isEqualTo("nueva-marca");
    }

    @Test
    void rejectsDifferentPublicIdWithoutSaving() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> shopService.saveOwnShop(
                        ACCOUNT_ID, detailsWithIdentity("Tienda nueva", null, "ZZZZ")))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage())
                                .isEqualTo("El identificador público de la tienda no se puede cambiar."));

        verify(shopRepository, never()).save(any(Shop.class));
        assertThat(existing.getName()).isEqualTo("Tienda");
        assertThat(existing.getPublicId()).isEqualTo("aB3x");
    }

    @Test
    void updateChangesSlugWhileKeepingPublicId() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(ACCOUNT_ID, detailsWithIdentity("Tienda nueva", "nueva-marca", null));

        Shop saved = captureSavedShop();
        assertThat(saved.getSlug()).isEqualTo("nueva-marca");
        assertThat(saved.getPublicId()).isEqualTo("aB3x");
    }

    @Test
    void readsOwnShopWithVisualFieldsAndNoLogo() {
        Shop shop = openShop(ACCOUNT_ID, details("Tienda", "Descripción"));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));

        ShopResponse response = shopService.readOwnShop(ACCOUNT_ID);

        assertThat(response.sellerAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(response.slug()).isEqualTo("tienda");
        assertThat(response.publicId()).isEqualTo("aB3x");
        assertThat(response.description()).isEqualTo("Descripción");
        assertThat(response.theme().headerBackground()).isEqualTo("#111111");
        assertThat(response.logoUrl()).isNull();
    }

    @Test
    void readsOwnShopReportsMissingShopWithoutSystemError() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopService.readOwnShop(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("Todavía no configuraste tu tienda.");
                });
    }

    @Test
    void readsPublicShopWithTheSameVisualFieldsAndNoPrivateData() {
        Shop shop = openShop(ACCOUNT_ID, details("Tienda", "Descripción"));
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(shop));

        ShopResponse response = shopService.readPublicShop(ACCOUNT_ID);

        assertThat(response.sellerAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(response.slug()).isEqualTo("tienda");
        assertThat(response.publicId()).isEqualTo("aB3x");
        assertThat(response.theme().background()).isEqualTo("#222222");
        assertThat(response.theme().card()).isEqualTo("#555555");
        assertThat(ShopResponse.class.getRecordComponents())
                .extracting(component -> component.getName())
                .containsExactly("sellerAccountId", "slug", "publicId", "name", "description", "theme", "logoUrl");
    }

    @Test
    void readsPublicShopReportsVendorWithoutShop() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> shopService.readPublicShop(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("Ese vendedor todavía no tiene tienda.");
                });
    }

    @Test
    void readsPublicShopReportsUnknownAccount() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(false);

        assertThatThrownBy(() -> shopService.readPublicShop(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("ACCOUNT_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("La cuenta indicada no existe.");
                });

        verifyNoInteractions(shopRepository);
    }

    @Test
    void readsPublicShopBySlugIgnoringReceivedSlugAndReturningCurrentSlug() {
        Shop shop = Shop.open(
                ACCOUNT_ID,
                details("Tienda", "Descripción"),
                ShopIdentityDetails.from("slug-actual", "aB3x"),
                NOW);
        when(shopRepository.findByPublicId("aB3x")).thenReturn(Optional.of(shop));

        ShopResponse response = shopService.readPublicShopBySlug("slug-viejo-aB3x");

        assertThat(response.slug()).isEqualTo("slug-actual");
        assertThat(response.publicId()).isEqualTo("aB3x");
        assertThat(response.sellerAccountId()).isEqualTo(ACCOUNT_ID);
        assertThat(shopService.readPublicShopBySlug("aB3x").slug()).isEqualTo("slug-actual");
    }

    @Test
    void rejectsUuidShortOrNonBase62ShopLinksWithoutTouchingRepository() {
        assertShopLinkMissing(() -> shopService.readPublicShopBySlug(ACCOUNT_ID.toString()));
        assertShopLinkMissing(() -> shopService.readPublicShopBySlug("abc"));
        assertShopLinkMissing(() -> shopService.readPublicShopBySlug("tienda-abc!"));

        verifyNoInteractions(shopRepository);
    }

    @Test
    void reportsMissingShopLinkWhenPublicIdDoesNotExist() {
        when(shopRepository.findByPublicId("aB3x")).thenReturn(Optional.empty());

        assertShopLinkMissing(() -> shopService.readPublicShopBySlug("tienda-aB3x"));
    }

    private static void assertShopLinkMissing(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("SHOP_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("La tienda indicada no existe.");
                });
    }

    @Test
    void storesNewLogoAndAssociatesItWithTheShop() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(imageStorage.store(any(UUID.class), any(MultipartFile.class)))
                .thenAnswer(invocation -> new StoredImage(
                        "shops/" + invocation.getArgument(0) + "/logo", "image/png"));

        ShopResponse response = shopService.saveOwnShop(ACCOUNT_ID, detailsWithLogo(logo("image/png", 4)));

        Shop saved = captureSavedShop();
        assertThat(saved.hasLogo()).isTrue();
        assertThat(saved.getLogoObjectKey()).isEqualTo("shops/" + saved.getId() + "/logo");
        assertThat(response.logoUrl()).isEqualTo(BASE_URL + "/accounts/shops/" + ACCOUNT_ID + "/image");
    }

    @Test
    void replacesLogoOnTheSameKeyWithoutDeleting() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        existing.assignLogo("shops/old/logo");
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(imageStorage.store(any(UUID.class), any(MultipartFile.class)))
                .thenAnswer(invocation -> new StoredImage(
                        "shops/" + invocation.getArgument(0) + "/logo", "image/webp"));

        shopService.saveOwnShop(ACCOUNT_ID, detailsWithLogo(logo("image/webp", 4)));

        assertThat(captureSavedShop().getLogoObjectKey()).isEqualTo("shops/" + existing.getId() + "/logo");
        verify(imageStorage, never()).delete(anyString());
    }

    @Test
    void removesLogoClearsReferenceAndDeletesObject() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        existing.assignLogo("shops/old/logo");
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(ACCOUNT_ID, removingLogo());

        assertThat(captureSavedShop().hasLogo()).isFalse();
        verify(imageStorage).delete("shops/old/logo");
        verify(imageStorage, never()).store(any(UUID.class), any(MultipartFile.class));
    }

    @Test
    void keepsLogoWhenNoFileAndNoRemoveFlag() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        existing.assignLogo("shops/old/logo");
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(ACCOUNT_ID, details("Nueva", null));

        assertThat(captureSavedShop().getLogoObjectKey()).isEqualTo("shops/old/logo");
        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsInvalidLogoTypeWithoutPersistingOrStoring() {

        assertThatThrownBy(() -> shopService.saveOwnShop(
                        ACCOUNT_ID, detailsWithLogo(logo("image/gif", 4))))
                .isInstanceOfSatisfying(InvalidShopImageException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo("El logo debe ser una imagen PNG, JPG o WebP."));

        verifyNoInteractions(shopRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void acceptsLogoOfExactlyTwoMegabytes() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(imageStorage.store(any(UUID.class), any(MultipartFile.class)))
                .thenAnswer(invocation -> new StoredImage("shops/x/logo", "image/png"));

        shopService.saveOwnShop(ACCOUNT_ID, detailsWithLogo(logo("image/png", MAX_LOGO_BYTES)));

        assertThat(captureSavedShop().hasLogo()).isTrue();
    }

    @Test
    void rejectsLogoLargerThanTwoMegabytesWithoutEffects() {

        assertThatThrownBy(() -> shopService.saveOwnShop(
                        ACCOUNT_ID, detailsWithLogo(logo("image/png", MAX_LOGO_BYTES + 1))))
                .isInstanceOfSatisfying(InvalidShopImageException.class, exception ->
                        assertThat(exception.getMessage()).isEqualTo("El logo no puede superar los 10 MB."));

        verifyNoInteractions(shopRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsLogoFileTogetherWithRemoveFlagWithoutEffects() {

        assertThatThrownBy(() -> shopService.saveOwnShop(
                        ACCOUNT_ID, detailsWithLogoAndRemove(logo("image/png", 4))))
                .isInstanceOfSatisfying(InvalidShopRequestException.class, exception ->
                        assertThat(exception.getMessage())
                                .isEqualTo("No puedes subir un logo y quitarlo en la misma operación."));

        verifyNoInteractions(shopRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void readsShopImageWithContentType() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        existing.assignLogo("shops/old/logo");
        ShopImageContentDetails content = ShopImageContentDetails.from(
                new ByteArrayInputStream("data".getBytes()), "image/png");
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(imageStorage.load("shops/old/logo")).thenReturn(content);

        assertThat(shopService.readShopImage(ACCOUNT_ID)).isEqualTo(content);
        verify(imageStorage).load("shops/old/logo");
    }

    @Test
    void readsShopImageReportsMissingLogo() {
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(true);
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> shopService.readShopImage(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception ->
                        assertThat(exception.getError()).isEqualTo("LOGO_NOT_FOUND"));
    }

    @Test
    void readsShopImageReportsUnknownAccount() {
        when(accountRepository.existsById(ACCOUNT_ID)).thenReturn(false);

        assertThatThrownBy(() -> shopService.readShopImage(ACCOUNT_ID))
                .isInstanceOfSatisfying(ShopNotFoundException.class, exception -> {
                    assertThat(exception.getError()).isEqualTo("ACCOUNT_NOT_FOUND");
                    assertThat(exception.getMessage()).isEqualTo("La cuenta indicada no existe.");
                });

        verifyNoInteractions(shopRepository);
        verifyNoInteractions(imageStorage);
    }

    @Test
    void buildsAbsoluteLogoUrlWithoutDoubleSlashWhenBaseHasTrailingSlash() {
        authProperties.setPublicApiBaseUrl(BASE_URL + "/");
        Shop existing = openShop(ACCOUNT_ID, details("Tienda", null));
        existing.assignLogo("shops/old/logo");
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));

        ShopResponse response = shopService.readOwnShop(ACCOUNT_ID);

        assertThat(response.logoUrl()).isEqualTo(BASE_URL + "/accounts/shops/" + ACCOUNT_ID + "/image");
    }

    @Test
    void firstSaveSeedsShopSpecsWithTheOwnerEmail() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Account owner = Account.openManual("ada@example.com", "hash", "Ada", "Lovelace", NOW);
        when(accountRepository.findById(ACCOUNT_ID)).thenReturn(Optional.of(owner));

        shopService.saveOwnShop(ACCOUNT_ID, details("Tienda", null));

        Shop saved = captureSavedShop();
        verify(shopSpecSeeder).seedForShop(saved.getId(), "ada@example.com");
    }

    @Test
    void updateDoesNotSeedShopSpecsAgain() {
        Shop existing = openShop(ACCOUNT_ID, details("Vieja", null));
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.of(existing));
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));

        shopService.saveOwnShop(ACCOUNT_ID, details("Nueva", null));

        verify(shopSpecSeeder, never()).seedForShop(any(UUID.class), anyString());
    }

    @Test
    void seederFailurePropagatesAfterSavingTheShop() {
        when(shopRepository.findByAccountId(ACCOUNT_ID)).thenReturn(Optional.empty());
        when(shopRepository.save(any(Shop.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new IllegalStateException("seeder failed"))
                .when(shopSpecSeeder).seedForShop(any(UUID.class), anyString());

        assertThatThrownBy(() -> shopService.saveOwnShop(ACCOUNT_ID, details("Tienda", null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("seeder failed");

        verify(shopRepository).save(any(Shop.class));
        verify(shopSpecSeeder).seedForShop(any(UUID.class), anyString());
    }

    private static Shop openShop(UUID accountId, ShopDetails details) {
        return Shop.open(accountId, details, ShopIdentityDetails.from("tienda", "aB3x"), NOW);
    }

    private static ShopDetails details(String name, String description) {
        return new ShopDetails(name, description, THEME, null, false);
    }

    private static ShopDetails detailsWithIdentity(String name, String slug, String publicId) {
        return new ShopDetails(name, null, slug, publicId, THEME, null, false);
    }

    private static ShopDetails detailsWithLogo(MultipartFile logo) {
        return new ShopDetails("Tienda", null, THEME, logo, false);
    }

    private static ShopDetails detailsWithLogoAndRemove(MultipartFile logo) {
        return new ShopDetails("Tienda", null, THEME, logo, true);
    }

    private static ShopDetails removingLogo() {
        return new ShopDetails("Tienda", null, THEME, null, true);
    }

    private static MultipartFile logo(String contentType, int size) {
        return new MockMultipartFile("logo", "logo.bin", contentType, new byte[size]);
    }

    private Shop captureSavedShop() {
        ArgumentCaptor<Shop> captor = ArgumentCaptor.forClass(Shop.class);
        verify(shopRepository).save(captor.capture());
        return captor.getValue();
    }
}
