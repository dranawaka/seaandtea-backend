package com.seaandtea.entity;

public final class EnquiryVocabulary {

    private EnquiryVocabulary() {
    }

    public enum ArrangedState {
        NONE, PROPOSED_BY_PROVIDER, PROPOSED_BY_TRAVELLER, CONFIRMED_BY_BOTH, DISPUTED
    }

    public enum ClosedBy {
        TRAVELLER, PROVIDER, ADMIN, SYSTEM
    }

    public enum SourceChannel {
        FORM, GENERAL_CHAT, LEGACY
    }

    public enum BookingOrigin {
        SITE, LEGACY
    }

    public enum PaymentArrangement {
        DIRECT, ON_SITE
    }

    public enum ConversationType {
        ENQUIRY, GENERAL
    }

    public enum ProviderType {
        GUIDE, AGENCY
    }

    public enum ConversationStatus {
        OPEN, CLOSED
    }

    public enum ParticipantRole {
        TRAVELLER, STAFF
    }

    public enum MessageKind {
        USER, ENQUIRY_CARD, SYSTEM
    }

    public enum ReportType {
        SPAM, SCAM_OR_PAYMENT_CONCERN, HARASSMENT, NOT_ARRANGED, OTHER, AUTO_FLAG
    }

    public enum ReportStatus {
        OPEN, IN_REVIEW, RESOLVED
    }

    public enum BlockerType {
        USER, GUIDE, AGENCY
    }

    public enum OutboxStatus {
        PENDING, SENT, FAILED, SKIPPED
    }

    public enum EmailMode {
        BATCHED, HOURLY, OFF
    }

    public enum ContactRevealMode {
        OFF, AFTER_ARRANGED, PUBLIC
    }
}
