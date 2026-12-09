package com.seaandtea.agency;

import com.seaandtea.entity.Agency;
import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.AccountMode;
import com.seaandtea.entity.AgencyVocabulary.AgencyRole;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import com.seaandtea.entity.AgencyVocabulary.MemberStatus;
import com.seaandtea.entity.User;
import com.seaandtea.exception.ResourceNotFoundException;
import com.seaandtea.repository.AgencyMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AgencyAccessService {

    private final AgencyMemberRepository members;

    public Optional<AgencyMember> activeMembership(User user) {
        if (user == null || user.getId() == null) {
            return Optional.empty();
        }
        return members.findByUserIdAndStatus(user.getId(), MemberStatus.ACTIVE);
    }

    public AccountMode mode(User user, boolean hasGuideProfile) {
        if (user == null) {
            return AccountMode.UNKNOWN;
        }
        Optional<AgencyMember> membership = activeMembership(user);
        if (membership.isPresent()) {
            return switch (membership.get().getRole()) {
                case OWNER -> AccountMode.AGENCY_OWNER;
                case MANAGER -> AccountMode.AGENCY_MANAGER;
                case GUIDE -> AccountMode.AGENCY_GUIDE;
            };
        }
        if (user.getRole() == User.UserRole.GUIDE && hasGuideProfile) {
            return AccountMode.SOLO;
        }
        if (user.getRole() == User.UserRole.GUIDE) {
            return AccountMode.NONE;
        }
        return AccountMode.NONE;
    }

    public List<String> permissions(User user, AgencyMember membership) {
        List<String> list = new ArrayList<>();
        if (user == null) {
            return list;
        }
        boolean suspended = membership != null && membership.getAgency() != null
                && membership.getAgency().getStatus() == AgencyStatus.SUSPENDED;
        if (user.getRole() == User.UserRole.GUIDE || user.getRole() == User.UserRole.ADMIN) {
            list.add("guide.bookings");
            list.add("guide.calendar");
            list.add("guide.earnings");
            list.add("guide.licence");
            list.add("guide.profile");
        }
        if (membership == null) {
            if (user.getRole() == User.UserRole.GUIDE) {
                list.add("agency.create");
            }
            if (user.getRole() == User.UserRole.ADMIN) {
                list.add("admin.agencies");
            }
            return list;
        }
        AgencyRole role = membership.getRole();
        list.add("agency.view");
        if (!suspended && (role == AgencyRole.OWNER || role == AgencyRole.MANAGER)) {
            list.add("agency.edit");
            list.add("agency.invite");
            list.add("agency.bookings");
            list.add("agency.assign");
            list.add("agency.calendar");
            list.add("agency.inbox");
            list.add("agency.members.remove");
        }
        if (!suspended
                && membership.getAgency().getStatus() == AgencyStatus.VERIFIED
                && (role == AgencyRole.OWNER || role == AgencyRole.MANAGER)) {
            list.add("agency.tours");
        }
        if (role == AgencyRole.OWNER || role == AgencyRole.MANAGER) {
            list.add("agency.earnings");
        }
        if (!suspended && role == AgencyRole.OWNER) {
            list.add("agency.legal");
            list.add("agency.documents");
            list.add("agency.members.role");
            list.add("agency.transfer");
            list.add("agency.earnings.totals");
            list.add("agency.commission");
        }
        if (role == AgencyRole.MANAGER) {
            list.add("agency.earnings");
        }
        if (role == AgencyRole.GUIDE) {
            list.add("agency.leave");
        }
        if (!suspended && role != AgencyRole.GUIDE) {
            list.add("agency.leave");
        }
        return list;
    }

    public void require(User user, Long agencyId, String permission) {
        if (user != null && user.getRole() == User.UserRole.ADMIN && permission.startsWith("admin.")) {
            return;
        }
        AgencyMember membership = activeMembership(user).orElse(null);
        if (agencyId != null && (membership == null || membership.getAgency() == null
                || !agencyId.equals(membership.getAgency().getId()))) {
            if (user == null || user.getRole() != User.UserRole.ADMIN) {
                throw new ResourceNotFoundException("Agency not found");
            }
        }
        if (!permissions(user, membership).contains(permission)
                && !(user != null && user.getRole() == User.UserRole.ADMIN)) {
            throw new AccessDeniedException("You cannot do that");
        }
    }

    public Agency requireAgency(User user, Long agencyId, String permission) {
        require(user, agencyId, permission);
        AgencyMember membership = activeMembership(user).orElse(null);
        if (membership != null && agencyId.equals(membership.getAgency().getId())) {
            return membership.getAgency();
        }
        throw new ResourceNotFoundException("Agency not found");
    }
}
