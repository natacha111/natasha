package com.example.a24rp15916_exampractices;

import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

public final class ApiClient {
    public static final String BASE_URL = "http://printcenter.atwebpages.com/api/";

    private ApiClient() {}

    public static ApiResult postJson(String path, JSONObject body, String token) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(authenticatedUrl(path, token)).openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.setRequestProperty("X-Auth-Token", token);
            }
            connection.setDoOutput(true);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            OutputStreamWriter writer = new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8);
            writer.write(body.toString());
            writer.flush();
            writer.close();
            return readResult(connection);
        } catch (Exception error) {
            Log.e("ApiClient", "POST failed", error);
            return networkFailure(error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static ApiResult get(String path, String token) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(authenticatedUrl(path, token)).openConnection();
            connection.setRequestMethod("GET");
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.setRequestProperty("X-Auth-Token", token);
            }
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            return readResult(connection);
        } catch (Exception error) {
            Log.e("ApiClient", "GET failed", error);
            return networkFailure(error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static ApiResult putJson(String path, JSONObject body, String token) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(authenticatedUrl(path, token)).openConnection();
            connection.setRequestMethod("PUT");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("X-Auth-Token", token);
            connection.setDoOutput(true);
            OutputStreamWriter writer = new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8);
            writer.write(body.toString());
            writer.flush();
            writer.close();
            return readResult(connection);
        } catch (Exception error) {
            Log.e("ApiClient", "PUT failed", error);
            return networkFailure(error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static ApiResult uploadPdf(String path, String token, String title, int pages,
                                      int copies, String mode, File pdf) {
        HttpURLConnection connection = null;
        String boundary = "----Android" + UUID.randomUUID();
        try {
            connection = (HttpURLConnection) new URL(authenticatedUrl(path, token)).openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("X-Auth-Token", token);
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setDoOutput(true);
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(30000);

            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8));
            writeField(writer, boundary, "api_token", token);
            writeField(writer, boundary, "document_title", title);
            writeField(writer, boundary, "page_count", String.valueOf(pages));
            writeField(writer, boundary, "copies", String.valueOf(copies));
            writeField(writer, boundary, "print_mode", mode);
            writer.flush();

            OutputStream output = connection.getOutputStream();
            String fileHeader = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"pdf\"; filename=\"" + pdf.getName() + "\"\r\n"
                    + "Content-Type: application/pdf\r\n\r\n";
            output.write(fileHeader.getBytes(StandardCharsets.UTF_8));

            FileInputStream input = new FileInputStream(pdf);
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            input.close();
            output.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            output.flush();
            output.close();
            return readResult(connection);
        } catch (Exception error) {
            Log.e("ApiClient", "Upload failed", error);
            return networkFailure(error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static ApiResult downloadPdf(int requestId, String token, File destination) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(
                    authenticatedUrl("requests.php?file=" + requestId, token)).openConnection();
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("X-Auth-Token", token);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);

            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                return new ApiResult(false, code, readErrorBody(connection));
            }
            try (java.io.InputStream input = connection.getInputStream();
                 java.io.FileOutputStream output = new java.io.FileOutputStream(destination)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
            }
            return new ApiResult(true, code, "");
        } catch (Exception error) {
            Log.e("ApiClient", "PDF download failed", error);
            destination.delete();
            return networkFailure(error);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void writeField(BufferedWriter writer, String boundary, String name, String value)
            throws Exception {

        writer.write("--" + boundary + "\r\n");
        writer.write("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n");
        writer.write(value + "\r\n");
        writer.flush();
    }

    private static String authenticatedUrl(String path, String token) throws Exception {
        String url = BASE_URL + path;
        if (token == null || token.isEmpty()) return url;
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + "api_token=" + URLEncoder.encode(token, "UTF-8");
    }

    private static ApiResult networkFailure(Exception error) {
        Throwable cause = error;
        while (cause != null) {
            if (cause instanceof SSLHandshakeException
                    || cause instanceof SSLPeerUnverifiedException) {
                return new ApiResult(false, 0,
                        "HTTPS certificate mismatch. Ask AwardSpace to enable a valid SSL certificate for printcenter.atwebpages.com.");
            }
            cause = cause.getCause();
        }
        return new ApiResult(false, 0, "Server cannot be reached: " + error.getMessage());
    }

    private static ApiResult readResult(HttpURLConnection connection) throws Exception {
        int code = connection.getResponseCode();
        String body = code >= 400 ? readErrorBody(connection) : readSuccessBody(connection);
        if (body.isEmpty()) body = "{}";
        return new ApiResult(code >= 200 && code < 300, code, body);
    }

    private static String readSuccessBody(HttpURLConnection connection) throws Exception {
        return readStream(connection.getInputStream());
    }

    private static String readErrorBody(HttpURLConnection connection) throws Exception {
        return readStream(connection.getErrorStream());
    }

    private static String readStream(java.io.InputStream stream) throws Exception {
        if (stream == null) return "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) response.append(line);
        reader.close();
        return response.toString();
    }

    public static class ApiResult {
        public final boolean success;
        public final int code;
        public final String body;

        ApiResult(boolean success, int code, String body) {
            this.success = success;
            this.code = code;
            this.body = body;
        }
    }
}
