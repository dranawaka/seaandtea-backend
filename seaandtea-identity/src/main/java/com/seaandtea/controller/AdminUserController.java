package com.seaandtea.controller;

import com.seaandtea.dto.AdminAccessRequest;
import com.seaandtea.dto.AdminUserResponse;
import com.seaandtea.entity.User;
import com.seaandtea.service.AdminUserService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin User Management", description = "Admin APIs to search, audit, ban, unban, grant admin access, and remove users")
public class AdminUserController {

    private static final Set<Integer> PAGE_SIZES = Set.of(10, 20, 50, 100);
    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "updatedAt");

    private final AdminUserService adminUserService;

    @GetMapping
    @Operation(summary = "List users", description = "Paginated users. Query params: q, role, status (active|banned), sort (createdAt,desc|createdAt,asc|updatedAt,desc), page, size.")
    public ResponseEntity<Page<AdminUserResponse>> listUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        User.UserRole roleEnum = parseRole(role);
        Boolean active = parseStatus(status, isActive);
        Page<AdminUserResponse> result = adminUserService.listUsers(roleEnum, active, q, adminPage(page, size, sort));
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get user by ID", description = "Get a single user with guide summary if they are a guide.")
    public ResponseEntity<AdminUserResponse> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.getUser(id));
    }

    @PostMapping("/{id}/verification/reset")
    @Operation(summary = "Reset guide verification", description = "Sets a guide's verification status back to PENDING and stamps updatedAt.")
    public ResponseEntity<AdminUserResponse> resetGuideVerification(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.resetGuideVerification(id));
    }

    @PatchMapping("/{id}/admin")
    @Operation(summary = "Grant or remove admin access", description = "admin=true gives this account the admin portal. admin=false removes admin access from another admin. A former admin with a guide profile becomes a guide; otherwise they become a regular user. You cannot remove your own admin access.")
    public ResponseEntity<AdminUserResponse> setAdminAccess(@PathVariable Long id, @Valid @RequestBody AdminAccessRequest request) {
        return ResponseEntity.ok(adminUserService.setAdminAccess(id, Boolean.TRUE.equals(request.getAdmin())));
    }

    @PatchMapping("/{id}/ban")
    @Operation(summary = "Ban user", description = "Deactivate the account and reject existing JWTs. Cannot ban an admin or your own account.")
    public ResponseEntity<AdminUserResponse> banUser(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.banUser(id));
    }

    @PatchMapping("/{id}/unban")
    @Operation(summary = "Unban user", description = "Reactivate a banned account.")
    public ResponseEntity<AdminUserResponse> unbanUser(@PathVariable Long id) {
        return ResponseEntity.ok(adminUserService.unbanUser(id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove user", description = "Permanently delete the user and related guide, tour, booking, and review data.")
    public ResponseEntity<Void> removeUser(@PathVariable Long id) {
        adminUserService.removeUser(id);
        return ResponseEntity.noContent().build();
    }

    private static User.UserRole parseRole(String role) {
        if (role == null || role.isBlank()) {
            return null;
        }
        try {
            return User.UserRole.valueOf(role.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Boolean parseStatus(String status, Boolean isActive) {
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toLowerCase(Locale.ROOT);
            if ("active".equals(normalized)) {
                return true;
            }
            if ("banned".equals(normalized)) {
                return false;
            }
            return isActive;
        }
        return isActive;
    }

    private static Pageable adminPage(int page, int size, String sort) {
        int pageSize = PAGE_SIZES.contains(size) ? size : 20;
        Sort parsed = Sort.unsorted();
        if (sort != null && !sort.isBlank()) {
            for (String token : sort.split(";")) {
                String[] parts = token.split(",");
                String property = parts[0].trim();
                if (!SORT_FIELDS.contains(property)) {
                    continue;
                }
                Sort.Direction direction = parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim())
                        ? Sort.Direction.ASC
                        : Sort.Direction.DESC;
                parsed = parsed.and(Sort.by(direction, property));
            }
        }
        if (parsed.isUnsorted()) {
            parsed = Sort.by(Sort.Direction.DESC, "createdAt");
        }
        return PageRequest.of(Math.max(page, 0), pageSize, parsed);
    }
}
