package com.seaandtea.service;

import com.seaandtea.dto.AdminUserResponse;
import com.seaandtea.entity.Guide;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.BookingRepository;
import com.seaandtea.repository.GuideLanguageRepository;
import com.seaandtea.repository.GuideRepository;
import com.seaandtea.repository.GuideSpecialtyRepository;
import com.seaandtea.repository.MessageRepository;
import com.seaandtea.repository.PaymentRepository;
import com.seaandtea.repository.ReviewRepository;
import com.seaandtea.repository.TourRepository;
import com.seaandtea.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private GuideRepository guideRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private TourRepository tourRepository;
    @Mock
    private GuideSpecialtyRepository guideSpecialtyRepository;
    @Mock
    private GuideLanguageRepository guideLanguageRepository;

    @InjectMocks
    private AdminUserService adminUserService;

    @BeforeEach
    void signInAsAdmin() {
        User actor = account(1L, User.UserRole.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(actor, null, actor.getAuthorities()));
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void grantsAdminAccessToARegularUser() {
        User traveler = account(8L, User.UserRole.USER);
        when(userRepository.findById(8L)).thenReturn(Optional.of(traveler));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(guideRepository.findByUserId(8L)).thenReturn(Optional.empty());

        AdminUserResponse response = adminUserService.setAdminAccess(8L, true);

        assertEquals(User.UserRole.ADMIN, traveler.getRole());
        assertEquals(User.UserRole.ADMIN, response.getRole());
    }

    @Test
    void grantsAdminAccessToAGuide() {
        User guideUser = account(9L, User.UserRole.GUIDE);
        when(userRepository.findById(9L)).thenReturn(Optional.of(guideUser));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(guideRepository.findByUserId(9L)).thenReturn(Optional.of(guideProfile(9L)));

        AdminUserResponse response = adminUserService.setAdminAccess(9L, true);

        assertEquals(User.UserRole.ADMIN, response.getRole());
        assertEquals(44L, response.getGuideSummary().getGuideId());
    }

    @Test
    void removesAdminAccessAndRestoresAGuideProfile() {
        User otherAdmin = account(4L, User.UserRole.ADMIN);
        when(userRepository.findById(4L)).thenReturn(Optional.of(otherAdmin));
        when(guideRepository.findByUserId(4L)).thenReturn(Optional.of(guideProfile(4L)));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserResponse response = adminUserService.setAdminAccess(4L, false);

        assertEquals(User.UserRole.GUIDE, response.getRole());
    }

    @Test
    void removesAdminAccessAndLeavesARegularUser() {
        User otherAdmin = account(5L, User.UserRole.ADMIN);
        when(userRepository.findById(5L)).thenReturn(Optional.of(otherAdmin));
        when(guideRepository.findByUserId(5L)).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AdminUserResponse response = adminUserService.setAdminAccess(5L, false);

        assertEquals(User.UserRole.USER, response.getRole());
    }

    @Test
    void refusesToRemoveTheSignedInAdminsOwnAccess() {
        User self = account(1L, User.UserRole.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(self));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> adminUserService.setAdminAccess(1L, false));

        assertEquals("You cannot remove your own admin access", error.getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void refusesToRemoveAdminAccessFromSomeoneWhoIsNotAnAdmin() {
        User traveler = account(8L, User.UserRole.USER);
        when(userRepository.findById(8L)).thenReturn(Optional.of(traveler));

        assertThrows(IllegalArgumentException.class, () -> adminUserService.setAdminAccess(8L, false));
        verify(userRepository, never()).save(any());
    }

    @Test
    void reportsAMissingAccount() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> adminUserService.setAdminAccess(99L, true));
    }

    private static User account(Long id, User.UserRole role) {
        return User.builder()
                .id(id)
                .email("user" + id + "@example.com")
                .password("secret")
                .firstName("Ada")
                .lastName("Account")
                .role(role)
                .isActive(true)
                .build();
    }

    private static Guide guideProfile(Long userId) {
        Guide guide = new Guide();
        guide.setId(44L);
        guide.setUser(account(userId, User.UserRole.GUIDE));
        guide.setVerificationStatus(Guide.VerificationStatus.VERIFIED);
        guide.setIsAvailable(true);
        return guide;
    }
}
