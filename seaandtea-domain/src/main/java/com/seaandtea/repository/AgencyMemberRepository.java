package com.seaandtea.repository;

import com.seaandtea.entity.AgencyMember;
import com.seaandtea.entity.AgencyVocabulary.MemberStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AgencyMemberRepository extends JpaRepository<AgencyMember, Long> {
    Optional<AgencyMember> findByUserIdAndStatus(Long userId, MemberStatus status);
    Optional<AgencyMember> findByActiveUserKey(String activeUserKey);
    List<AgencyMember> findByAgencyIdAndStatus(Long agencyId, MemberStatus status);
    List<AgencyMember> findByAgencyIdInAndStatus(Collection<Long> agencyIds, MemberStatus status);
    List<AgencyMember> findByAgencyId(Long agencyId);
    long countByAgencyIdAndRoleAndStatus(Long agencyId, com.seaandtea.entity.AgencyVocabulary.AgencyRole role, MemberStatus status);
}
