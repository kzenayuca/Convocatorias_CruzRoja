package pe.cruzroja.convocatorias.membership.infrastructure.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AuthController.class)
@Import({SecurityConfig.class, JwtConfiguration.class, AccessTokens.class})
class JwtSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccessTokens tokens;
    @Autowired JwtEncoder encoder;
    @MockBean AuthenticationManager manager;
    @MockBean JdbcUserDetailsService users;

    final AuthenticatedUser user =
            new AuthenticatedUser(
                    UUID.randomUUID(),
                    "Ana",
                    "ana@demo.pe",
                    "not-exposed",
                    "VOLUNTARIO",
                    false,
                    true);

    @BeforeEach
    void givenActiveAccount() {
        when(users.loadById(user.id())).thenReturn(user);
        when(manager.authenticate(any()))
                .thenReturn(
                        UsernamePasswordAuthenticationToken.authenticated(
                                user, null, user.getAuthorities()));
    }

    @Test
    void loginIssuesBearerWithoutCreatingSessionOrCookie() throws Exception {
        var result =
                mvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType("application/json")
                                        .content(
                                                "{\"email\":\"ana@demo.pe\",\"password\":\"valid-password\"}"))
                        .andExpect(status().isOk())
                        .andExpect(header().string("Cache-Control", "no-store"))
                        .andExpect(header().doesNotExist("Set-Cookie"))
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresIn").value(900))
                        .andExpect(jsonPath("$.user.id").value(user.id().toString()))
                        .andExpect(jsonPath("$.user.password").doesNotExist())
                        .andReturn();
        assertNull(result.getRequest().getSession(false));
        var token =
                json.readTree(result.getResponse().getContentAsString())
                        .get("accessToken")
                        .asText();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(user.email()));
    }

    @Test
    void invalidPasswordDoesNotIssueToken() throws Exception {
        when(manager.authenticate(any())).thenThrow(new BadCredentialsException("invalid"));
        mvc.perform(
                        post("/api/v1/auth/login")
                                .contentType("application/json")
                                .content("{\"email\":\"ana@demo.pe\",\"password\":\"incorrect\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(
                        jsonPath("$.mensaje")
                                .value("Credenciales incorrectas o cuenta no activa."));
    }

    @Test
    void missingBearerIsRejectedEvenWithAnOldSession() throws Exception {
        var session = new MockHttpSession();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        user, null, user.getAuthorities()));
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        mvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @Test
    void malformedBearerIsRejectedWithJson() throws Exception {
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    private String signed(String issuer, String subject, Instant expiresAt) {
        var claims =
                JwtClaimsSet.builder()
                        .issuer(issuer)
                        .subject(subject)
                        .issuedAt(Instant.now().minusSeconds(600))
                        .expiresAt(expiresAt)
                        .build();
        return encoder.encode(
                        JwtEncoderParameters.from(
                                JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        mvc.perform(
                        get("/api/v1/auth/me")
                                .header(
                                        "Authorization",
                                        "Bearer "
                                                + signed(
                                                        "convocatorias",
                                                        user.id().toString(),
                                                        Instant.now().minusSeconds(120))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongIssuerIsRejected() throws Exception {
        mvc.perform(
                        get("/api/v1/auth/me")
                                .header(
                                        "Authorization",
                                        "Bearer "
                                                + signed(
                                                        "another-api",
                                                        user.id().toString(),
                                                        Instant.now().plusSeconds(600))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidSubjectIsRejected() throws Exception {
        mvc.perform(
                        get("/api/v1/auth/me")
                                .header(
                                        "Authorization",
                                        "Bearer "
                                                + signed(
                                                        "convocatorias",
                                                        "not-a-uuid",
                                                        Instant.now().plusSeconds(600))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void modifiedSignatureIsRejected() throws Exception {
        var token = tokens.issue(user).value();
        var parts = token.split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        mvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + String.join(".", parts)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void disabledAccountCannotKeepUsingPreviouslyIssuedToken() throws Exception {
        var token = tokens.issue(user).value();
        when(users.loadById(user.id()))
                .thenReturn(
                        new AuthenticatedUser(
                                user.id(),
                                user.name(),
                                user.email(),
                                user.password(),
                                user.role(),
                                false,
                                false));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deletedAccountCannotKeepUsingPreviouslyIssuedToken() throws Exception {
        var token = tokens.issue(user).value();
        when(users.loadById(user.id())).thenReturn(null);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void currentRoleIsUsedInsteadOfPrivilegesAtIssueTime() throws Exception {
        var chief =
                new AuthenticatedUser(
                        user.id(),
                        user.name(),
                        user.email(),
                        user.password(),
                        "JEFATURA",
                        false,
                        true);
        var token = tokens.issue(chief).value();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("VOLUNTARIO"));
        mvc.perform(get("/api/v1/inventory/items").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutNeedsNoCsrfAndDoesNotPretendToRevokeTokens() throws Exception {
        var token = tokens.issue(user).value();
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Set-Cookie"));
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void signingConfigurationRejectsWeakKeysAndUnsafeLifetime() {
        var configuration = new JwtConfiguration();
        assertThrows(IllegalArgumentException.class, () -> configuration.jwtSigningKey("c2hvcnQ="));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AccessTokens(encoder, "convocatorias", 0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AccessTokens(encoder, "convocatorias", 86400));
    }
}
