package bridge360.adapter.http;

import bridge360.domain.Actor;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.StreamWriteFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.EnumFeature;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;

import java.io.IOException;
import java.util.regex.Pattern;

record Request(Actor actor, Long id, byte[] payload) {
    private static final Pattern FIELD_NAME = Pattern.compile("[a-zA-Z0-9_]{1,64}");
    static final JsonMapper JSON = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .enable(EnumFeature.WRITE_ENUMS_TO_LOWERCASE)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .withCoercionConfig(LogicalType.Textual, config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .build();

    private record Empty() {}

    void requireNoFields() {
        requireNoFields(payload);
    }

    static void requireNoFields(byte[] payload) {
        if (payload.length > 0) {
            parse(payload, Empty.class);
        }
    }

    <T> T body(Class<T> type) {
        return parse(payload, type);
    }

    private static <T> T parse(byte[] payload, Class<T> type) {
        try {
            T value = JSON.readValue(payload, type);
            if (value == null) {
                throw new ApiException(400, "JSON body is required");
            }
            return value;
        } catch (UnrecognizedPropertyException e) {
            String name = e.getPropertyName();
            throw new ApiException(400, FIELD_NAME.matcher(name).matches()
                    ? "Unknown field " + name : "Unknown field");
        } catch (MismatchedInputException e) {
            String field = e.getPath().isEmpty() ? null : e.getPath().get(0).getFieldName();
            throw new ApiException(400, field == null ? "Expected one JSON object" : "Invalid value for " + field);
        } catch (IOException e) {
            throw new ApiException(400, "Invalid JSON");
        }
    }

    static long positiveId(String raw, String field) {
        try {
            long value = Long.parseLong(raw);
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // Invalid syntax and overflow have the same client-facing error.
        }
        throw new ApiException(400, field + " must be a positive integer");
    }
}
