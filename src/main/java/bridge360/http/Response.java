package bridge360.http;

public record Response(int status, Object body) {
    public Response {
        if (status != 200 && status != 201) {
            throw new IllegalArgumentException("Use ApiException for errors so the transaction rolls back");
        }
    }

    public static Response ok(Object body) {
        return new Response(200, body);
    }

    public static Response created(Object body) {
        return new Response(201, body);
    }
}
