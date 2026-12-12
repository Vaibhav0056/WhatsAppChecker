package com.edupulse.personal;

import android.net.Network;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class AnalysisClient {
    private final String baseUrl;
    private final String token;
    private final Network network;

    AnalysisClient(String baseUrl, String token) {
        this(baseUrl, token, null);
    }

    AnalysisClient(String baseUrl, String token, Network network) {
        URI uri = URI.create(baseUrl);
        String host = uri.getHost();
        String path = uri.getPath();
        boolean local = "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host)
                || "10.0.2.2".equals(host);
        if (host == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null || path == null
                || (!"https".equalsIgnoreCase(uri.getScheme())
                    && !(local && "http".equalsIgnoreCase(uri.getScheme())))) {
            throw new IllegalArgumentException("Use an HTTPS server URL or a local development URL");
        }
        if (token.isEmpty() || token.chars().anyMatch(value -> value < 33 || value > 126)) {
            throw new IllegalArgumentException("Enter a valid API key");
        }
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.token = token;
        this.network = local ? null : network;
    }

    JSONObject request(String path, JSONObject payload) throws IOException, JSONException {
        URL url = URI.create(baseUrl + path).toURL();
        HttpURLConnection connection = (HttpURLConnection) (network == null
                ? url.openConnection() : network.openConnection(url));
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(payload == null ? 8000 : 120000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Accept", "application/json");
            if (payload != null) {
                byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(body.length);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
            }

            int status = connection.getResponseCode();
            if (status != 200) throw new HttpFailure(status);
            ByteArrayOutputStream response = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] chunk = new byte[4096];
                int size;
                while ((size = input.read(chunk)) != -1) {
                    if (response.size() + size > 256 * 1024) {
                        throw new IOException("The server response is too large");
                    }
                    response.write(chunk, 0, size);
                }
            }
            return new JSONObject(response.toString("UTF-8"));
        } finally {
            connection.disconnect();
        }
    }

    static final class HttpFailure extends IOException {
        final int status;

        HttpFailure(int status) {
            super(status == 401 || status == 403 ? "The server rejected the API key"
                    : String.format(Locale.ROOT, "Analysis server returned HTTP %d", status));
            this.status = status;
        }
    }
}
