package bridge360.domain;

public record JobApplication(long applicationId, long vacancyId, long candidateId, ApplicationStatus status) {
    public JobApplication withStatus(ApplicationStatus next) {
        return new JobApplication(applicationId, vacancyId, candidateId, next);
    }
}
