package bridge360.adapter.http;

public record Response(int status, Object body) {
    public Response {
        if (status != 200 && status != 201) {
            throw new IllegalArgumentException("Throw an exception for errors so the transaction rolls back");
        }
    }

    record Csv(String content) {}

    public static Response csv(String content) {
        return ok(new Csv(content));
    }

    public static Response ok(Object body) {
        return new Response(200, body);
    }

    public static Response created(Object body) {
        return new Response(201, body);
    }
}
