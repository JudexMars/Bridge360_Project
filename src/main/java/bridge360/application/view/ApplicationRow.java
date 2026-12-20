package bridge360.application.view;

import bridge360.domain.ApplicationStatus;

public record ApplicationRow(long applicationId, long candidateId, ApplicationStatus status) {}
