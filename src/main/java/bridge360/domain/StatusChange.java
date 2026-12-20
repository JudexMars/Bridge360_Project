package bridge360.domain;

public record StatusChange(String changedAt, ApplicationStatus fromStatus, ApplicationStatus toStatus,
                           Actor.Role actorRole, String reason) {}
