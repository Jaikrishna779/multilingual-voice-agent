package com.voiceagent.entity;

public final class Enums {

    private Enums() {}

    public enum DomainType {
        BANKING, REAL_ESTATE, MULTI
    }

    public enum BusinessType {
        BANKING, REAL_ESTATE
    }

    public enum LeadStatus {
        NEW, CONTACTED, QUALIFIED, SITE_VISIT_SCHEDULED, NEGOTIATION, CONVERTED, CLOSED, OPTED_OUT, LOST
    }

    public enum CallDirection {
        INCOMING, OUTGOING
    }

    public enum TelephonyProviderType {
        SIMULATOR, TWILIO, EXOTEL
    }

    public enum CallStatus {
        INITIATED, RINGING, IN_PROGRESS, TRANSFERRED, COMPLETED, MISSED, FAILED, NO_ANSWER, CANCELLED
    }

    public enum ConversationStatus {
        ACTIVE, CLOSED, TRANSFERRED
    }

    public enum MessageRole {
        SYSTEM, CUSTOMER, ASSISTANT, TOOL
    }

    public enum PropertyType {
        ONE_BHK("1BHK"),
        TWO_BHK("2BHK"),
        THREE_BHK("3BHK"),
        VILLA("VILLA"),
        PLOT("PLOT"),
        PENTHOUSE("PENTHOUSE");

        private final String label;

        PropertyType(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public static PropertyType fromLabel(String value) {
            if (value == null) return TWO_BHK;
            String normalized = value.trim().toUpperCase().replace(" ", "").replace("-", "");
            return switch (normalized) {
                case "1BHK", "ONEBHK", "ONE_BHK" -> ONE_BHK;
                case "2BHK", "TWOBHK", "TWO_BHK" -> TWO_BHK;
                case "3BHK", "THREEBHK", "THREE_BHK" -> THREE_BHK;
                case "VILLA" -> VILLA;
                case "PLOT" -> PLOT;
                case "PENTHOUSE" -> PENTHOUSE;
                default -> TWO_BHK;
            };
        }
    }

    public enum AvailabilityStatus {
        AVAILABLE, LIMITED, SOLD_OUT, COMING_SOON
    }

    public enum AccountType {
        SAVINGS, CURRENT, FIXED_DEPOSIT
    }

    public enum AccountStatus {
        ACTIVE, FROZEN, CLOSED
    }

    public enum TransactionType {
        CREDIT, DEBIT
    }

    public enum LoanType {
        HOME, PERSONAL, VEHICLE, EDUCATION, BUSINESS, GOLD
    }

    public enum ComplaintPriority {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    public enum ComplaintStatus {
        OPEN, IN_PROGRESS, ESCALATED, RESOLVED, CLOSED
    }

    public enum AppointmentStatus {
        SCHEDULED, CONFIRMED, COMPLETED, CANCELLED, RESCHEDULED
    }
}

