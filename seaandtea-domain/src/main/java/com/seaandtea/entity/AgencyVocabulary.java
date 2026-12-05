package com.seaandtea.entity;

public final class AgencyVocabulary {
    private AgencyVocabulary() {
    }

    public enum AgencyStatus { DRAFT, PENDING, VERIFIED, REJECTED, SUSPENDED, CLOSED }
    public enum AgencyRole { OWNER, MANAGER, GUIDE }
    public enum MemberKind { MEMBER, PARTNER }
    public enum MemberStatus { ACTIVE, LEFT, REMOVED }
    public enum InviteStatus { PENDING, ACCEPTED, DECLINED, REVOKED, EXPIRED }
    public enum DocStatus { PENDING, VERIFIED, REJECTED, EXPIRED }
    public enum AgencyDocType { BUSINESS_REGISTRATION, SLTDA_REGISTRATION, INSURANCE, OTHER }
    public enum GuideLicenceCategory { NATIONAL, CHAUFFEUR, AREA, SITE }
    public enum AgencyKind { TRAVEL_AGENT, TOUR_OPERATOR, OTHER }
    public enum TourOwnerType { GUIDE, AGENCY }
    public enum AssignmentStatus { UNASSIGNED, OFFERED, ACCEPTED, DECLINED, NEEDS_REASSIGNMENT }
    public enum AssignmentMode { GUIDE_MUST_ACCEPT, AUTO_ACCEPT }
    public enum CommissionType { PERCENT_BPS, FIXED_PER_BOOKING }
    public enum CommissionScope { AGENCY_DEFAULT, MEMBER, TOUR }
    public enum SplitStatus { ESTIMATED, CONFIRMED, VOID, SETTLED }
    public enum PayeeType { GUIDE, AGENCY }
    public enum FeeStatus { DUE, PAID, WAIVED }
    public enum FeeSubjectType { GUIDE, AGENCY }
    public enum BlockType { PERSONAL, ANOTHER_JOB, LEAVE, OTHER }
    public enum RuleSource { TOUR, MEMBER, AGENCY_DEFAULT, NONE }
    public enum AccountMode { SOLO, AGENCY_GUIDE, AGENCY_MANAGER, AGENCY_OWNER, NONE, UNKNOWN }
}
