package com.seaandtea.agency;

import com.seaandtea.entity.User;
import com.seaandtea.exception.UnauthorizedException;
import com.seaandtea.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CurrentUser {

    private final UserRepository users;

    public User require(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || "anonymousUser".equals(authentication.getName())) {
            throw new UnauthorizedException("Sign in to continue");
        }
        return users.findByEmail(authentication.getName())
                .orElseThrow(() -> new UnauthorizedException("Sign in to continue"));
    }
}
