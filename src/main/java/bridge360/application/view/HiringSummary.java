package bridge360.application.view;

public record HiringSummary(VacancyCounts vacancies, ApplicationCounts applications) {
    public record VacancyCounts(long open, long closed) {}
    public record ApplicationCounts(long proposed, long accepted, long rejected, long offerConfirmed, long started) {}
}
