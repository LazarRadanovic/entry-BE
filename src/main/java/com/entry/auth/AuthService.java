package com.entry.auth;

import com.entry.auth.dto.LoginRequest;
import com.entry.auth.dto.NewEntranceRequest;
import com.entry.billing.trial.AddressKey;
import com.entry.billing.trial.TrialService;
import com.entry.auth.dto.RegisterRequest;
import com.entry.common.exception.ApiException;
import com.entry.entrance.Entrance;
import com.entry.entrance.EntranceRepository;
import com.entry.entrance.InviteCodeGenerator;
import com.entry.mail.AccountEmailEvent;
import com.entry.security.AuthUser;
import com.entry.security.JwtService;
import com.entry.user.Role;
import com.entry.user.User;
import com.entry.user.UserRepository;
import com.entry.user.UserStatus;
import com.entry.user.UserMapper;
import java.time.Instant;
import java.util.Locale;
import com.entry.user.event.JoinRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository users;
    private final EntranceRepository entrances;
    private final InviteCodeGenerator inviteCodes;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokens;
    private final EmailTokenService emailTokens;
    private final TrialService trials;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher events;

    @Transactional
    public AuthResult register(RegisterRequest req) {
        String email = normalizeEmail(req.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists");
        }

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFirstName(req.firstName().trim());
        user.setLastName(req.lastName().trim());
        user.setFloor(req.floor().trim());
        user.setApartment(req.apartment().trim());

        if (req.hasInviteCode()) {
            Entrance entrance = entrances.findByInviteCode(req.inviteCode().trim().toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> ApiException.badRequest("INVALID_INVITE_CODE", "Invite code is not valid"));
            user.setEntrance(entrance);
            user.setRole(Role.RESIDENT);
            user.setStatus(UserStatus.PENDING);
        } else {
            NewEntranceRequest ne = req.newEntrance();
            // No usable trial yet: it is granted (or refused) when the admin confirms their email, see TrialService.
            Entrance entrance = new Entrance(ne.name().trim(), ne.displayAddress(), inviteCodes.generateUnique(),
                    Instant.now());
            entrance.setStreet(ne.street().trim());
            entrance.setHouseNumber(ne.houseNumber().trim());
            entrance.setEntranceNumber(blankToNull(ne.entranceNumber()));
            entrance.setCity(ne.city().trim());
            entrance.setAddressKey(AddressKey.of(ne.street(), ne.houseNumber(), ne.entranceNumber(), ne.city()));
            user.setEntrance(entrances.save(entrance));
            user.setRole(Role.ENTRANCE_ADMIN);
            user.setStatus(UserStatus.ACTIVE);
        }

        user = users.save(user);
        // The admin hears about a join request only once the email is confirmed (see markEmailVerified).
        sendEmail(user, EmailTokenPurpose.VERIFY_EMAIL);
        return issueTokens(user);
    }

    /** Redeems the link from the verification email. Works without being logged in (link opened on another device). */
    @Transactional
    public void verifyEmail(String rawToken) {
        markEmailVerified(emailTokens.consume(rawToken, EmailTokenPurpose.VERIFY_EMAIL));
    }

    @Transactional
    public void resendVerification(AuthUser me) {
        User user = users.findById(me.id()).orElseThrow(() -> ApiException.notFound("User not found"));
        if (user.isEmailVerified()) {
            return;
        }
        if (emailTokens.sentRecently(user, EmailTokenPurpose.VERIFY_EMAIL)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RESEND_TOO_SOON",
                    "An email was just sent. Please wait a minute before asking for another one");
        }
        sendEmail(user, EmailTokenPurpose.VERIFY_EMAIL);
    }

    /** Always succeeds, so the response never reveals whether an account exists for the email. */
    @Transactional
    public void forgotPassword(String email) {
        users.findByEmail(normalizeEmail(email))
                .filter(u -> u.getStatus() != UserStatus.REJECTED)
                .filter(u -> !emailTokens.sentRecently(u, EmailTokenPurpose.RESET_PASSWORD))
                .ifPresent(u -> sendEmail(u, EmailTokenPurpose.RESET_PASSWORD));
    }

    /** Sets the new password and logs out every session. Opening the link also proves the email is theirs. */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        User user = emailTokens.consume(rawToken, EmailTokenPurpose.RESET_PASSWORD);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokens.revokeAll(user);
        markEmailVerified(user);
    }

    private void markEmailVerified(User user) {
        if (user.isEmailVerified()) {
            return;
        }
        user.setEmailVerifiedAt(Instant.now());
        trials.decideOnEmailConfirmed(user);
        if (user.getStatus() == UserStatus.PENDING) {
            events.publishEvent(new JoinRequestedEvent(user.getEntrance().getId(), user.getId()));
        }
    }

    private void sendEmail(User user, EmailTokenPurpose purpose) {
        String token = emailTokens.issue(user, purpose);
        events.publishEvent(new AccountEmailEvent(user.getEmail(), user.getFirstName(), purpose, token));
    }

    @Transactional
    public AuthResult login(LoginRequest req) {
        User user = users.findByEmail(normalizeEmail(req.email()))
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("INVALID_CREDENTIALS", "Invalid email or password"));
        ensureNotRejected(user);
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Session expired, please log in again");
        }
        User user = refreshTokens.consume(rawRefreshToken);
        ensureNotRejected(user);
        return issueTokens(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokens.revoke(rawRefreshToken);
        }
    }

    private AuthResult issueTokens(User user) {
        String access = jwtService.issueAccessToken(user);
        String refresh = refreshTokens.create(user);
        return new AuthResult(access, jwtService.accessTokenTtlSeconds(), refresh, userMapper.toUserDto(user));
    }

    private static void ensureNotRejected(User user) {
        if (user.getStatus() == UserStatus.REJECTED) {
            throw ApiException.forbidden("MEMBERSHIP_REJECTED",
                    "Your membership was rejected or removed by the entrance admin");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
