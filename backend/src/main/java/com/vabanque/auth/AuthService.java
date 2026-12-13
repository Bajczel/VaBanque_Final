package com.vabanque.auth;

import com.vabanque.board.BoardValidationException;
import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Host accounts: registration (optionally behind a registration code) and password check. */
@Service
public class AuthService {

    static final int USERNAME_MIN = 3;
    static final int USERNAME_MAX = 30;
    static final int PASSWORD_MIN = 8;
    /** BCrypt uses at most 72 bytes of the password. */
    static final int PASSWORD_MAX_BYTES = 72;
    private static final Pattern USERNAME = Pattern.compile("[\\p{L}\\p{N}_.\\-]+");

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final LoginThrottle throttle;
    private final StarterContent starterContent;
    private final Clock clock;
    private final String registrationCode;
    /** Compared against when the username does not exist, so the answer takes as long as for a wrong password. */
    private final String dummyHash;

    public AuthService(AppUserRepository users, PasswordEncoder passwordEncoder, LoginThrottle throttle,
                       StarterContent starterContent, Clock clock,
                       @Value("${vabanque.auth.registration-code:}") String registrationCode) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.throttle = throttle;
        this.starterContent = starterContent;
        this.clock = clock;
        this.registrationCode = registrationCode == null ? "" : registrationCode.strip();
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    public boolean registrationCodeRequired() {
        return !registrationCode.isEmpty();
    }

    @Transactional
    public HostPrincipal register(String username, String password, String code) {
        if (registrationCodeRequired() && !constantTimeEquals(registrationCode, code == null ? "" : code.strip())) {
            throw new GameException(ErrorCode.INVALID_REGISTRATION_CODE,
                    "Nieprawidłowy kod rejestracji. Poproś o niego właściciela serwera.");
        }
        String name = username == null ? "" : username.strip();
        List<String> errors = new ArrayList<>();
        if (name.length() < USERNAME_MIN || name.length() > USERNAME_MAX || !USERNAME.matcher(name).matches()) {
            errors.add("Login musi mieć od " + USERNAME_MIN + " do " + USERNAME_MAX
                    + " znaków: litery, cyfry, kropka, myślnik lub podkreślenie.");
        }
        String pass = password == null ? "" : password;
        if (pass.length() < PASSWORD_MIN) {
            errors.add("Hasło musi mieć co najmniej " + PASSWORD_MIN + " znaków.");
        } else if (pass.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            errors.add("Hasło jest za długie (najwyżej " + PASSWORD_MAX_BYTES + " znaków bez polskich liter).");
        }
        if (!errors.isEmpty()) {
            throw new BoardValidationException("Popraw dane konta.", errors);
        }
        if (users.existsByUsernameKey(AppUser.key(name))) {
            throw taken();
        }
        AppUser user;
        try {
            user = users.saveAndFlush(new AppUser(name, passwordEncoder.encode(pass), clock.instant()));
        } catch (DataIntegrityViolationException e) {
            throw taken(); // registered at the same moment by someone else
        }
        starterContent.setUp(user);
        return new HostPrincipal(user.getId(), user.getUsername());
    }

    /** @param address the client's IP address (failed attempts are also limited per address) */
    @Transactional(readOnly = true)
    public HostPrincipal authenticate(String username, String password, String address) {
        String key = AppUser.key(username == null ? "" : username);
        if (throttle.isBlocked(key, address)) {
            throw new GameException(ErrorCode.TOO_MANY_ATTEMPTS,
                    "Za dużo nieudanych prób logowania. Spróbuj ponownie za kilkanaście minut.");
        }
        AppUser user = users.findByUsernameKey(key).orElse(null);
        String pass = password == null ? "" : password;
        boolean ok = passwordEncoder.matches(pass, user == null ? dummyHash : user.getPasswordHash()) && user != null;
        if (!ok) {
            throttle.recordFailure(key, address);
            throw new GameException(ErrorCode.INVALID_CREDENTIALS, "Nieprawidłowy login lub hasło.");
        }
        throttle.recordSuccess(key);
        return new HostPrincipal(user.getId(), user.getUsername());
    }

    private static GameException taken() {
        return new GameException(ErrorCode.USERNAME_TAKEN, "Ten login jest już zajęty.");
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }
}
