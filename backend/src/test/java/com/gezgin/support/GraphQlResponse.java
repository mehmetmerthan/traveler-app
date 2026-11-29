package com.gezgin.support;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

/** A raw HTTP response of the GraphQL endpoint with JSON path helpers. */
public record GraphQlResponse(int status, Map<String, List<String>> headers, String body) {

    static GraphQlResponse of(HttpResponse<String> response) {
        return new GraphQlResponse(response.statusCode(), response.headers().map(), response.body());
    }

    public DocumentContext json() {
        return JsonPath.parse(body);
    }

    public <T> T path(String jsonPath) {
        return json().read(jsonPath);
    }

    /** The value at the path, or {@code null} when the path is absent or JSON null. */
    public Object value(String jsonPath) {
        try {
            return json().read(jsonPath);
        } catch (PathNotFoundException e) {
            return null;
        }
    }

    /** The first error's {@code extensions.code}. */
    public String errorCode() {
        return path("$.errors[0].extensions.code");
    }

    /** The first error's code, or null when the response has no error. */
    public String errorCodeOrNull() {
        Object code = value("$.errors[0].extensions.code");
        return code == null ? null : code.toString();
    }

    public String header(String name) {
        return headers.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name))
                .flatMap(e -> e.getValue().stream())
                .findFirst()
                .orElse(null);
    }
}
