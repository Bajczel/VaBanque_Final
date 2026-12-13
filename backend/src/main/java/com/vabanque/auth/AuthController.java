package com.vabanque.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Host login: JSON endpoints for the SPA; the session lives in an HttpOnly cookie. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final SecurityContextRepository contextRepository;
    private final CsrfTokenRepository csrfTokenRepository;

    public AuthController(AuthService auth, SecurityContextRepository contextRepository,
                          CsrfTokenRepository csrfTokenRepository) {
        this.auth = auth;
        this.contextRepository = contextRepository;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    /** Who is logged in (user is null when nobody). Also sets the CSRF cookie for the SPA. */
    @GetMapping("/session")
    public SessionInfo session(@AuthenticationPrincipal HostPrincipal host) {
        return new SessionInfo(host == null ? null : UserInfo.of(host), auth.registrationCodeRequired());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserInfo register(@RequestBody RegisterRequest body, HttpServletRequest request,
                             HttpServletResponse response) {
        HostPrincipal host = auth.register(body.username(), body.password(), body.registrationCode());
        logIn(host, request, response);
        return UserInfo.of(host);
    }

    @PostMapping("/login")
    public UserInfo login(@RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        HostPrincipal host = auth.authenticate(body.username(), body.password(), request.getRemoteAddr());
        logIn(host, request, response);
        return UserInfo.of(host);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        new CsrfLogoutHandler(csrfTokenRepository).logout(request, response, authentication);
    }

    private void logIn(HostPrincipal host, HttpServletRequest request, HttpServletResponse response) {
        // New session id on login (session fixation protection).
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(host, null,
                List.of(new SimpleGrantedAuthority("ROLE_HOST")));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        // New CSRF token for the logged-in session (sent as a cookie with this response).
        csrfTokenRepository.saveToken(csrfTokenRepository.generateToken(request), request, response);
    }

    public record SessionInfo(UserInfo user, boolean registrationCodeRequired) {
    }

    public record UserInfo(UUID id, String username) {
        static UserInfo of(HostPrincipal host) {
            return new UserInfo(host.id(), host.username());
        }
    }

    public record LoginRequest(String username, String password) {
    }

    public record RegisterRequest(String username, String password, String registrationCode) {
    }
}
