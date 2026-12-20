package bridge360.adapter.http;

record Response(int status, Object body) {
    public Response {
        if (status != 200 && status != 201) {
            throw new IllegalArgumentException("Throw an exception for errors so the transaction rolls back");
        }
    }

    record Csv(String content) {}

    static Response csv(String content) {
        return ok(new Csv(content));
    }

    static Response ok(Object body) {
        return new Response(200, body);
    }

    static Response created(Object body) {
        return new Response(201, body);
    }
}
