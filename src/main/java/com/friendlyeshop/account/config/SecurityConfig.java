package com.friendlyeshop.account.config;

import com.friendlyeshop.account.constants.AuthCookies;
import com.friendlyeshop.account.security.AccountAccessDeniedHandler;
import com.friendlyeshop.account.security.AccountAuthenticationEntryPoint;
import com.friendlyeshop.account.security.AccountUserDetailsService;
import com.friendlyeshop.account.security.CsrfCookieFilter;
import com.friendlyeshop.account.security.GoogleAuthFailureHandler;
import com.friendlyeshop.account.security.GoogleAuthSuccessHandler;
import com.friendlyeshop.account.security.GoogleReturnToFilter;
import com.friendlyeshop.account.security.SameSiteCsrfTokenRepository;
import com.friendlyeshop.account.security.SessionCookieSerializer;
import com.friendlyeshop.account.validation.ReturnToValidator;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    private static final String GOOGLE_REGISTRATION_ID = "google";

    private static final String GOOGLE_LOGIN_PATH = "/accounts/login";

    private static final String GOOGLE_CALLBACK_PATH = "/accounts/login/google/callback";

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            CorsConfigurationSource corsConfigurationSource,
            CsrfTokenRepository csrfTokenRepository,
            CsrfTokenRequestAttributeHandler csrfTokenRequestHandler,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            AccountAuthenticationEntryPoint authenticationEntryPoint,
            AccountAccessDeniedHandler accessDeniedHandler,
            LogoutHandler authCookiesLogoutHandler,
            ReturnToValidator returnToValidator,
            GoogleAuthSuccessHandler googleAuthSuccessHandler,
            GoogleAuthFailureHandler googleAuthFailureHandler) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository)
                        .csrfTokenRequestHandler(csrfTokenRequestHandler))
                .securityContext(context -> context
                        .securityContextRepository(securityContextRepository)
                        .requireExplicitSave(true))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionAuthenticationStrategy(sessionAuthenticationStrategy))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                HttpMethod.POST,
                                "/accounts/register",
                                "/accounts/login",
                                "/accounts/verify-email",
                                "/accounts/verify-email/resend",
                                "/accounts/password/forgot",
                                "/accounts/password/reset",
                                "/accounts/logout")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.GET,
                                GOOGLE_LOGIN_PATH + "/google",
                                GOOGLE_CALLBACK_PATH,
                                "/accounts/session",
                                "/accounts/shops/**",
                                "/accounts/shop-specs/by-account/**")
                        .permitAll()
                        .requestMatchers("/actuator/**", "/error").permitAll()
                        .requestMatchers("/accounts/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .oauth2Login(oauth -> oauth
                        .authorizationEndpoint(endpoint -> endpoint.baseUri(GOOGLE_LOGIN_PATH))
                        .redirectionEndpoint(endpoint -> endpoint.baseUri(GOOGLE_CALLBACK_PATH))
                        .successHandler(googleAuthSuccessHandler)
                        .failureHandler(googleAuthFailureHandler))
                .logout(logout -> logout
                        .logoutRequestMatcher(logoutRequestMatcher())
                        .addLogoutHandler(authCookiesLogoutHandler)
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .logoutSuccessHandler((request, response, authentication) ->
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT))
                        .permitAll())
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .addFilterBefore(
                        new GoogleReturnToFilter(returnToValidator), OAuth2AuthorizationRequestRedirectFilter.class)
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);
        return http.build();
    }

    private static RequestMatcher logoutRequestMatcher() {
        return PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/accounts/logout");
    }

    @Bean
    public DefaultCookieSerializer defaultCookieSerializer(AuthProperties authProperties) {
        DefaultCookieSerializer serializer = new SessionCookieSerializer(
                authProperties.getSessionCookieDomain());
        serializer.setCookieName(AuthCookies.SESSION);
        serializer.setCookiePath("/");
        serializer.setUseHttpOnlyCookie(true);
        serializer.setUseSecureCookie(authProperties.isCookieSecure());
        serializer.setSameSite("Lax");
        serializer.setCookieMaxAge((int) AuthCookies.SESSION_MAX_AGE.toSeconds());
        return serializer;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AuthProperties authProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.copyOf(authProperties.getBrowserOrigins()));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/accounts/**", configuration);
        return source;
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository(AuthProperties authProperties) {
        // CSRF cookie must be readable by JS so frontends can send X-XSRF-TOKEN.
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse(); // NOSONAR
        repository.setCookieName(AuthCookies.CSRF);
        repository.setHeaderName(AuthCookies.CSRF_HEADER);
        repository.setCookiePath("/");
        return new SameSiteCsrfTokenRepository(repository, authProperties);
    }

    @Bean
    public CsrfTokenRequestAttributeHandler csrfTokenRequestHandler() {
        return new CsrfTokenRequestAttributeHandler();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SessionAuthenticationStrategy sessionAuthenticationStrategy() {
        return new ChangeSessionIdAuthenticationStrategy();
    }

    @Bean
    public DaoAuthenticationProvider daoAuthenticationProvider(
            AccountUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(DaoAuthenticationProvider authenticationProvider) {
        return new ProviderManager(authenticationProvider);
    }

    @Bean
    public ClientRegistrationRepository clientRegistrationRepository(AuthProperties authProperties) {
        String baseUrl = stripTrailingSlash(authProperties.getPublicApiBaseUrl());
        ClientRegistration registration = ClientRegistration.withRegistrationId(GOOGLE_REGISTRATION_ID)
                .clientId(authProperties.getGoogleClientId())
                .clientSecret(authProperties.getGoogleClientSecret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(baseUrl + GOOGLE_CALLBACK_PATH)
                .scope("openid", "profile", "email")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .issuerUri("https://accounts.google.com")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .clientName("Google")
                .build();
        return new InMemoryClientRegistrationRepository(registration);
    }

    @Bean
    public LogoutHandler authCookiesLogoutHandler(AuthProperties authProperties) {
        return (request, response, authentication) -> {
            response.addHeader(HttpHeaders.SET_COOKIE, clearedCookie(
                    AuthCookies.SESSION, true, authProperties).toString());
            response.addHeader(HttpHeaders.SET_COOKIE, clearedCookie(
                    AuthCookies.CSRF, false, authProperties).toString());
        };
    }

    private static ResponseCookie clearedCookie(
            String name, boolean httpOnly, AuthProperties authProperties) {
        return ResponseCookie.from(name, "")
                .httpOnly(httpOnly)
                .sameSite("Lax")
                .path("/")
                .domain(authProperties.getSessionCookieDomain())
                .secure(authProperties.isCookieSecure())
                .maxAge(Duration.ZERO)
                .build();
    }

    private static String stripTrailingSlash(String url) {
        if (url.endsWith("/")) {
            return url.substring(0, url.length() - 1);
        }
        return url;
    }
}
