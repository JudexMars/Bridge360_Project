package bridge360.domain.matching;

public record Match(long candidateId, String name, int score, Criterion specialization,
                    Criterion experience, Criterion salary) {
    public record Criterion(boolean met, String explanation) {}
}
