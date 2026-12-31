package org.rawedit.ai.llm;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSource;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * What the models behind an HTTP interface have in common: a streamed answer, line by line.
 */
abstract class HttpModel implements ChatModel {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // A local model may first have to be loaded, and reads a long prompt before its first word
            .readTimeout(10, TimeUnit.MINUTES)
            .build();

    interface LineReader {
        /** @return whether to read on */
        boolean line(String line) throws IOException;
    }

    private volatile okhttp3.Call running;

    @Override
    public void cancel() {
        okhttp3.Call call = running;
        if (call != null) call.cancel();
    }

    /**
     * Sends a request and hands every line of the answer to the reader.
     */
    void post(String url, Map<String, String> headers, JSONObject body, LineReader reader) throws IOException {
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null) throw new IOException("Not a valid address: " + url);
        Request.Builder request = new Request.Builder().url(parsed).post(RequestBody.create(body.toString(), JSON));
        headers.forEach(request::header);
        okhttp3.Call call = CLIENT.newCall(request.build());
        running = call;
        try (Response response = call.execute()) {
            BufferedSource source = response.body().source();
            if (!response.isSuccessful()) {
                throw new HttpException(response.code(), errorOf(source.readUtf8()));
            }
            String line;
            while ((line = source.readUtf8Line()) != null) {
                if (!line.isBlank() && !reader.line(line)) break;
            }
        } catch (ConnectException e) {
            throw new IOException("%s:%d is not reachable. Is the server running?".formatted(parsed.host(), parsed.port()), e);
        } catch (SocketTimeoutException e) {
            throw new IOException("The model did not answer in time.", e);
        } finally {
            running = null;
        }
    }

    /** An answer other than success. */
    static final class HttpException extends IOException {
        final int code;

        HttpException(int code, String message) {
            super("%s (HTTP %d)".formatted(message, code));
            this.code = code;
        }
    }

    private static String errorOf(String body) {
        try {
            Object error = new JSONObject(body).opt("error");
            if (error instanceof JSONObject o) return o.optString("message", body);
            if (error != null) return error.toString();
        } catch (JSONException e) {
            // Not every server answers in JSON
        }
        return body.isBlank() ? "The server refused the request" : body.length() > 300 ? body.substring(0, 300) : body;
    }

    static JSONObject arguments(Object value) {
        if (value instanceof JSONObject o) return o;
        try {
            return value == null || value.toString().isBlank() ? new JSONObject() : new JSONObject(value.toString());
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    static String trimUrl(String url, String fallback) {
        String result = url == null || url.isBlank() ? fallback : url.trim();
        if (!result.contains("://")) result = "http://" + result;
        return result.replaceFirst("/+$", "");
    }
}
