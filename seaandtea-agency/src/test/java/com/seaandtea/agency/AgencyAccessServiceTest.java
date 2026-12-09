package com.seaandtea.agency;

import com.seaandtea.entity.Agency;
import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.AgencyRole;
import com.seaandtea.entity.AgencyVocabulary.AgencyStatus;
import com.seaandtea.entity.User;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgencyAccessServiceTest {

    private final AgencyAccessService access = new AgencyAccessService(null);

    @Test
    void matrixMatchesSoloOwnerManagerAndGuide() {
        User guide = user(User.UserRole.GUIDE);
        assertTrue(access.permissions(guide, null).contains("agency.create"));
        assertFalse(access.permissions(guide, member(AgencyRole.GUIDE, AgencyStatus.VERIFIED)).contains("agency.create"));
        assertFalse(access.permissions(guide, member(AgencyRole.GUIDE, AgencyStatus.VERIFIED)).contains("agency.earnings.totals"));
        assertTrue(access.permissions(guide, member(AgencyRole.OWNER, AgencyStatus.VERIFIED)).contains("agency.tours"));
        assertFalse(access.permissions(guide, member(AgencyRole.OWNER, AgencyStatus.PENDING)).contains("agency.tours"));
        assertFalse(access.permissions(guide, member(AgencyRole.OWNER, AgencyStatus.SUSPENDED)).contains("agency.tours"));
        assertTrue(access.permissions(guide, member(AgencyRole.OWNER, AgencyStatus.VERIFIED)).contains("agency.commission"));
        assertFalse(access.permissions(guide, member(AgencyRole.MANAGER, AgencyStatus.VERIFIED)).contains("agency.commission"));
        assertTrue(access.permissions(guide, member(AgencyRole.MANAGER, AgencyStatus.VERIFIED)).contains("agency.bookings"));
        assertFalse(access.permissions(guide, member(AgencyRole.OWNER, AgencyStatus.SUSPENDED)).contains("agency.assign"));
        assertTrue(access.permissions(guide, member(AgencyRole.OWNER, AgencyStatus.SUSPENDED)).contains("agency.view"));
        List<String> anon = access.permissions(null, null);
        assertTrue(anon.isEmpty());
    }

    private static User user(User.UserRole role) {
        User user = new User();
        user.setId(1L);
        user.setRole(role);
        return user;
    }

    private static AgencyMember member(AgencyRole role, AgencyStatus status) {
        Agency agency = new Agency();
        agency.setId(3L);
        agency.setStatus(status);
        AgencyMember member = new AgencyMember();
        member.setRole(role);
        member.setAgency(agency);
        return member;
    }
}
