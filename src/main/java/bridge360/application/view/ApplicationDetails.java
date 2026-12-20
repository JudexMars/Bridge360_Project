package bridge360.application.view;

import bridge360.domain.ApplicationStatus;
import bridge360.domain.Candidate;

public record ApplicationDetails(long applicationId, ApplicationStatus status, Candidate candidate) {}
