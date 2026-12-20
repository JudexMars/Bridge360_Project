package bridge360.application.port;

/** These repositories share one transaction and must not escape its callback. */
public record Repositories(VacancyRepository vacancies, CandidateRepository candidates,
                           ApplicationRepository applications, RelocationRepository relocation,
                           AnalyticsRepository analytics) {}
