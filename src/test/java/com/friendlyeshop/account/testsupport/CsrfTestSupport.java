package com.friendlyeshop.account.testsupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.friendlyeshop.account.constants.AuthCookies;
import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public record CsrfTestSupport(Cookie cookie, String token) {
    public static CsrfTestSupport fetch(MockMvc mockMvc) throws Exception {
        MvcResult result = mockMvc.perform(get("/accounts/session"))
                .andExpect(status().isOk())
                .andReturn();
        return from(result);
    }

    public static CsrfTestSupport from(MvcResult result) {
        List<String> cookies = result.getResponse().getHeaders("Set-Cookie");
        String value = cookies.stream()
                .filter(cookie -> cookie.startsWith(AuthCookies.CSRF + "="))
                .findFirst()
                .map(CsrfTestSupport::cookieValue)
                .orElseThrow();
        return new CsrfTestSupport(new Cookie(AuthCookies.CSRF, value), value);
    }

    public RequestPostProcessor postProcessor() {
        return request -> {
            MockHttpServletRequest httpRequest = (MockHttpServletRequest) request;
            Map<String, Cookie> cookies = new LinkedHashMap<>();
            Cookie[] existing = httpRequest.getCookies();
            if (existing != null) {
                for (Cookie current : existing) {
                    cookies.put(current.getName(), current);
                }
            }
            cookies.put(cookie.getName(), cookie);
            httpRequest.setCookies(cookies.values().toArray(Cookie[]::new));
            httpRequest.addHeader(AuthCookies.CSRF_HEADER, token);
            return request;
        };
    }

    private static String cookieValue(String setCookie) {
        String prefix = AuthCookies.CSRF + "=";
        int start = setCookie.indexOf(prefix) + prefix.length();
        int end = setCookie.indexOf(';', start);
        return setCookie.substring(start, end);
    }
}
