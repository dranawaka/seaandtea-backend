package com.seaandtea.service;

import com.seaandtea.dto.AuthResponse;
import com.seaandtea.dto.LoginRequest;
import com.seaandtea.dto.RegisterRequest;
import com.seaandtea.entity.User;
import com.seaandtea.oauth.OAuthIdentity;
import com.seaandtea.oauth.OAuthLoginException;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Email already registered");
        }
        
        User user = User.builder()
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .phone(request.getPhone())
                .dateOfBirth(request.getDateOfBirth())
                .nationality(firstText(request.getNationality(), request.getLocation()))
                .location(firstText(request.getLocation(), null))
                .role(roleFor(request.getUserType()))
                .build();
        
        User savedUser = userRepository.save(user);
        return tokensFor(savedUser);
    }

    public AuthResponse loginWithOAuth(OAuthIdentity identity) {
        if (!identity.emailVerified()) {
            throw new OAuthLoginException("The provider did not confirm this email address.");
        }
        User user = userRepository
                .findByAuthProviderAndProviderSubject(identity.storedProvider(), identity.subject())
                .orElse(null);
        if (user == null) {
            user = userRepository.findByEmailIgnoreCase(identity.email()).orElse(null);
            if (user != null && Boolean.FALSE.equals(user.getIsActive())) {
                throw new OAuthLoginException("This account is disabled.");
            }
            if (user == null) {
                user = userRepository.save(newSocialUser(identity));
            } else {
                linkSocialAccount(user, identity);
                user = userRepository.save(user);
            }
        } else if (Boolean.FALSE.equals(user.getIsActive())) {
            throw new OAuthLoginException("This account is disabled.");
        }
        if (identity.emailVerified() && !Boolean.TRUE.equals(user.getIsVerified())) {
            user.setIsVerified(true);
            user = userRepository.save(user);
        }
        return tokensFor(user);
    }
    
    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );
        
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        return tokensFor(user);
    }

    private AuthResponse tokensFor(User user) {
        String jwtToken = jwtService.generateTokenWithUserId(user, user.getId());
        return AuthResponse.builder()
                .accessToken(jwtToken)
                .refreshToken(jwtToken) // In production, implement proper refresh token
                .expiresIn(86400000L) // 24 hours
                .user(mapToUserDto(user))
                .build();
    }

    private User newSocialUser(OAuthIdentity identity) {
        return User.builder()
                .email(identity.email())
                .password(passwordEncoder.encode(randomPassword()))
                .firstName(identity.firstName())
                .lastName(identity.lastName())
                .profilePictureUrl(identity.pictureUrl())
                .isVerified(true)
                .isActive(true)
                .role(User.UserRole.USER)
                .authProvider(identity.storedProvider())
                .providerSubject(identity.subject())
                .build();
    }

    private void linkSocialAccount(User user, OAuthIdentity identity) {
        if (!Boolean.TRUE.equals(user.getIsVerified())) {
            // Nobody proved they own this address when the password was set, so it may
            // belong to someone else. The provider has now confirmed the real owner.
            user.setPassword(passwordEncoder.encode(randomPassword()));
        }
        if (user.getProviderSubject() == null || user.getProviderSubject().isBlank()) {
            user.setAuthProvider(identity.storedProvider());
            user.setProviderSubject(identity.subject());
        }
        if ((user.getProfilePictureUrl() == null || user.getProfilePictureUrl().isBlank())
                && identity.pictureUrl() != null) {
            user.setProfilePictureUrl(identity.pictureUrl());
        }
        if (identity.emailVerified()) {
            user.setIsVerified(true);
        }
        if (user.getIsActive() == null) {
            user.setIsActive(true);
        }
    }

    private static User.UserRole roleFor(String userType) {
        if (userType == null) {
            return User.UserRole.USER;
        }
        String type = userType.trim().toLowerCase(Locale.ROOT);
        if ("guide".equals(type) || "agency".equals(type)) {
            return User.UserRole.GUIDE;
        }
        return User.UserRole.USER;
    }

    private static String firstText(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback.trim();
        }
        return null;
    }

    private static String randomPassword() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    
    private com.seaandtea.dto.UserDto mapToUserDto(User user) {
        return com.seaandtea.dto.UserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phone(user.getPhone())
                .dateOfBirth(user.getDateOfBirth())
                .nationality(user.getNationality())
                .location(user.getLocation())
                .profilePictureUrl(user.getProfilePictureUrl())
                .isVerified(user.getIsVerified())
                .isActive(user.getIsActive())
                .role(user.getRole())
                .createdAt(toUtcLocal(user.getCreatedAt()))
                .updatedAt(toUtcLocal(user.getUpdatedAt()))
                .build();
    }

    private static LocalDateTime toUtcLocal(OffsetDateTime value) {
        return value == null ? null : value.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}

