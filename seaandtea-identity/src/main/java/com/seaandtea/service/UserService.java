package com.seaandtea.service;

import com.seaandtea.dto.UserDto;
import com.seaandtea.dto.UserRoleUpdateRequest;
import com.seaandtea.entity.User;
import com.seaandtea.repository.UserRepository;
import com.seaandtea.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class UserService {
    
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    
    public UserDto getUserProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        return mapToUserDto(user);
    }
    
    public UserDto updateUserProfile(Long userId, UserDto updateRequest) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        // Update only the fields that are provided
        if (updateRequest.getFirstName() != null) {
            user.setFirstName(updateRequest.getFirstName());
        }
        if (updateRequest.getLastName() != null) {
            user.setLastName(updateRequest.getLastName());
        }
        if (updateRequest.getPhone() != null) {
            user.setPhone(updateRequest.getPhone());
        }
        if (updateRequest.getNationality() != null) {
            user.setNationality(updateRequest.getNationality());
        }
        if (updateRequest.getDateOfBirth() != null) {
            user.setDateOfBirth(updateRequest.getDateOfBirth());
        }
        if (updateRequest.getLocation() != null) {
            user.setLocation(blank(updateRequest.getLocation()));
        }
        
        User savedUser = userRepository.save(user);
        return mapToUserDto(savedUser);
    }
    
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        // Verify current password
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new RuntimeException("Current password is incorrect");
        }
        
        // Update password
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }
    
    public UserDto updateUserRole(Long userId, UserRoleUpdateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        if (request.getRole() == null || request.getRole().isBlank()) {
            throw new RuntimeException("Invalid role");
        }
        User.UserRole newRole;
        try {
            newRole = User.UserRole.valueOf(request.getRole().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Invalid role: " + request.getRole());
        }
        if (newRole != User.UserRole.GUIDE || user.getRole() == User.UserRole.ADMIN) {
            throw new AccessDeniedException("You cannot change this account to that role");
        }
        user.setRole(User.UserRole.GUIDE);
        return mapToUserDto(userRepository.save(user));
    }
    
    public UserDto updateProfilePicture(Long userId, String profilePictureUrl) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        user.setProfilePictureUrl(profilePictureUrl);
        User savedUser = userRepository.save(user);
        return mapToUserDto(savedUser);
    }
    
    public UserDto updateProfilePictureByEmail(String email, String profilePictureUrl) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        user.setProfilePictureUrl(profilePictureUrl);
        User savedUser = userRepository.save(user);
        return mapToUserDto(savedUser);
    }
    
    private UserDto mapToUserDto(User user) {
        return UserDto.builder()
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

    private static String blank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
