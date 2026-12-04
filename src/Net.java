import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * 全工具唯一的 HTTP 出口。统一超时、编码、SSL 策略、响应读取与连接释放。
 * request() 供 CURL/监控等简单场景使用；requestEx() 供 API 测试器支持全部方法与接口类型。
 * 无任何第三方依赖。
 */
final class Net {
    static final int TIMEOUT_MS = 10000;

    static {
        // JDK HttpClient 会强制覆盖 endpointIdentificationAlgorithm=HTTPS。
        // 这里先关闭其内置主机名校验，再由本类按 spec.sslVerify() 显式控制：
        // 校验开启时设置 HTTPS，跳过时保持 null，从而让“免SSL”真正生效。
        System.setProperty("jdk.internal.httpclient.disableHostnameVerification", "true");
    }

    private Net() {
    }

    /** 请求结果。requestText 为实际发出的请求报文，便于界面展示与排错。 */
    record Result(int status, String message, String body, Map<String, String> headers,
                  long elapsedMs, String requestText) {
        Result(int status, String message, String body, Map<String, String> headers, long elapsedMs) {
            this(status, message, body, headers, elapsedMs, "");
        }

        boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    /** Body 类型枚举，覆盖常见接口类型。 */
    enum BodyType {
        NONE, JSON, FORM, MULTIPART, TEXT, XML;

        static BodyType of(String value) {
            if (value == null || value.isBlank()) {
                return NONE;
            }
            try {
                return valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return TEXT;
            }
        }
    }

    /**
     * 完整请求描述。
     *
     * @param method       HTTP 方法（GET/POST/PUT/DELETE/PATCH/HEAD/OPTIONS/TRACE）
     * @param rawUrl       目标 URL，可含 {name} 路径占位符
     * @param headers      自定义请求头
     * @param pathParams   路径参数，替换 URL 中的 {name}
     * @param queryParams  查询参数（追加到 URL 查询串）
     * @param cookies      Cookie 键值对
     * @param bodyType     Body 类型
     * @param body         原始 Body 文本（JSON/TEXT/XML）
     * @param formParams   表单字段（FORM/MULTIPART）
     * @param charset      字符编码
     * @param sslVerify    是否校验证书与主机名
     * @param timeoutMs    超时毫秒
     */
    record RequestSpec(String method, String rawUrl, Map<String, String> headers,
                       Map<String, String> pathParams, Map<String, String> queryParams,
                       Map<String, String> cookies, BodyType bodyType, String body,
                       Map<String, String> formParams, String charset,
                       boolean sslVerify, int timeoutMs) {
    }

    // ---------------- 简单请求（CURL / URL 监控） ----------------

    static Result request(String method, String rawUrl, Map<String, String> headers,
                          String body, Map<String, String> params, String defaultCharset,
                          boolean sslVerify) throws Exception {
        String url = appendQuery(rawUrl, params);
        HttpURLConnection connection = null;
        long start = System.currentTimeMillis();
        try {
            URL target = URI.create(url).toURL();
            connection = (HttpURLConnection) target.openConnection();
            if (!sslVerify && "https".equalsIgnoreCase(target.getProtocol())
                    && connection instanceof HttpsURLConnection https) {
                SSLContext context = SSLContext.getInstance("TLS");
                context.init(null, new TrustManager[]{TRUST_ALL}, new SecureRandom());
                https.setSSLSocketFactory(context.getSocketFactory());
                https.setHostnameVerifier((host, session) -> true);
            }

            connection.setRequestMethod(method.toUpperCase(Locale.ROOT));
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", Version.USER_AGENT);
            if (headers != null) {
                final HttpURLConnection targetConnection = connection;
                headers.forEach((key, value) -> {
                    if (key != null && value != null && !key.isBlank()) {
                        targetConnection.setRequestProperty(key.trim(), value);
                    }
                });
            }

            String charset = charsetOf(connection.getRequestProperty("Content-Type"), defaultCharset);
            if (body != null && !body.isEmpty()) {
                connection.setDoOutput(true);
                if (connection.getRequestProperty("Content-Type") == null) {
                    connection.setRequestProperty("Content-Type", "application/json; charset=" + charset);
                }
                writeBody(connection, body.getBytes(charset));
            } else if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)
                    && params != null && !params.isEmpty()) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                writeBody(connection, formBody(params).getBytes(StandardCharsets.UTF_8));
            }

            int status = connection.getResponseCode();
            String message = connection.getResponseMessage();
            String responseBody = readBody(connection, charsetOf(connection.getContentType(), defaultCharset));
            Map<String, String> responseHeaders = new LinkedHashMap<>();
            connection.getHeaderFields().forEach((key, values) -> {
                if (key != null && values != null && !values.isEmpty()) {
                    responseHeaders.put(key, values.get(0));
                }
            });
            return new Result(status, message, responseBody,
                    Collections.unmodifiableMap(responseHeaders), System.currentTimeMillis() - start);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // ---------------- 完整请求（API 测试器） ----------------

    /** 使用 JDK HttpClient 执行完整请求，支持 PATCH 等全部常用方法与所有 Body 类型。 */
    static Result requestEx(RequestSpec spec) throws Exception {
        String method = spec.method() == null ? "GET" : spec.method().trim().toUpperCase(Locale.ROOT);
        String charset = spec.charset() == null || spec.charset().isBlank() ? "UTF-8" : spec.charset();

        String url = replacePath(replacePathParams(spec.rawUrl(), spec.pathParams()), spec.queryParams());
        URI uri = URI.create(url);

        Map<String, String> headers = new LinkedHashMap<>();
        if (spec.headers() != null) {
            spec.headers().forEach((k, v) -> {
                if (k != null && !k.isBlank() && v != null) {
                    headers.put(k.trim(), v);
                }
            });
        }
        headers.putIfAbsent("User-Agent", Version.USER_AGENT);

        // Cookie
        if (spec.cookies() != null && !spec.cookies().isEmpty()) {
            StringBuilder cookie = new StringBuilder();
            for (Map.Entry<String, String> e : spec.cookies().entrySet()) {
                if (cookie.length() > 0) {
                    cookie.append("; ");
                }
                cookie.append(e.getKey()).append('=').append(e.getValue());
            }
            headers.put("Cookie", cookie.toString());
        }

        // Body 与 Content-Type
        byte[] payload = new byte[0];
        BodyType type = spec.bodyType() == null ? BodyType.NONE : spec.bodyType();
        switch (type) {
            case JSON -> {
                String text = spec.body() == null ? "" : spec.body();
                payload = text.getBytes(Charset.forName(charset));
                headers.putIfAbsent("Content-Type", "application/json; charset=" + charset);
            }
            case TEXT -> {
                String text = spec.body() == null ? "" : spec.body();
                payload = text.getBytes(Charset.forName(charset));
                headers.putIfAbsent("Content-Type", "text/plain; charset=" + charset);
            }
            case XML -> {
                String text = spec.body() == null ? "" : spec.body();
                payload = text.getBytes(Charset.forName(charset));
                headers.putIfAbsent("Content-Type", "application/xml; charset=" + charset);
            }
            case FORM -> {
                String text = formBody(spec.formParams());
                payload = text.getBytes(StandardCharsets.UTF_8);
                headers.putIfAbsent("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            }
            case MULTIPART -> {
                String boundary = "----NetworkToolkitBoundary" + Long.toHexString(System.nanoTime());
                String text = multipartBody(spec.formParams(), boundary);
                payload = text.getBytes(Charset.forName(charset));
                headers.put("Content-Type", "multipart/form-data; boundary=" + boundary);
            }
            case NONE -> {
                // 无 Body
            }
        }

        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(spec.timeoutMs()))
                .followRedirects(HttpClient.Redirect.NORMAL);
        SSLParameters sslParams = new SSLParameters();
        if (spec.sslVerify()) {
            // 正常模式：保留默认信任链，并显式启用 HTTPS 主机名校验
            sslParams.setEndpointIdentificationAlgorithm("HTTPS");
            builder.sslParameters(sslParams);
        } else {
            // 免 SSL 模式：信任所有证书，并关闭主机名校验（内网自签 / IP 证书场景）
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{TRUST_ALL}, new SecureRandom());
            sslParams.setEndpointIdentificationAlgorithm(null);
            builder.sslContext(ctx).sslParameters(sslParams);
        }

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(spec.timeoutMs()));
        headers.forEach(requestBuilder::header);

        HttpRequest.BodyPublisher publisher = payload.length == 0
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(payload);
        requestBuilder.method(method, publisher);

        String requestText = buildRequestText(method, uri, headers, payload, charset);

        long start = System.currentTimeMillis();
        HttpResponse<byte[]> response = builder.build().send(
                requestBuilder.build(), HttpResponse.BodyHandlers.ofByteArray());
        long elapsed = System.currentTimeMillis() - start;

        Map<String, String> responseHeaders = new LinkedHashMap<>();
        response.headers().map().forEach((k, v) -> {
            if (!v.isEmpty()) {
                responseHeaders.put(k, String.join(", ", v));
            }
        });
        String responseCharset = charsetOf(response.headers().firstValue("Content-Type").orElse(null), charset);
        String body = new String(response.body(), Charset.forName(responseCharset));
        String reason = switch (response.statusCode()) {
            case 200 -> "OK";
            case 201 -> "Created";
            case 204 -> "No Content";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 500 -> "Internal Server Error";
            default -> "";
        };
        return new Result(response.statusCode(), reason, body,
                Collections.unmodifiableMap(responseHeaders), elapsed, requestText);
    }

    private static String replacePathParams(String url, Map<String, String> pathParams) {
        if (pathParams == null || pathParams.isEmpty()) {
            return url;
        }
        String result = url;
        for (Map.Entry<String, String> e : pathParams.entrySet()) {
            result = result.replace("{" + e.getKey() + "}", encodePath(e.getValue()));
        }
        return result;
    }

    /** 追加查询串（用于 requestEx，不修改原始带路径参数 URL）。 */
    private static String replacePath(String url, Map<String, String> queryParams) {
        if (queryParams == null || queryParams.isEmpty()) {
            return url;
        }
        StringBuilder sb = new StringBuilder(url);
        sb.append(url.contains("?") ? '&' : '?');
        boolean first = true;
        for (Map.Entry<String, String> e : queryParams.entrySet()) {
            if (e.getKey() == null || e.getKey().isBlank()) {
                continue;
            }
            if (!first) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(e.getValue() == null ? "" : e.getValue(), StandardCharsets.UTF_8));
            first = false;
        }
        return sb.toString();
    }

    private static String encodePath(String value) {
        if (value == null) {
            return "";
        }
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String multipartBody(Map<String, String> fields, String boundary) {
        StringBuilder sb = new StringBuilder();
        if (fields != null) {
            for (Map.Entry<String, String> e : fields.entrySet()) {
                sb.append("--").append(boundary).append("\r\n")
                        .append("Content-Disposition: form-data; name=\"").append(e.getKey()).append("\"\r\n\r\n")
                        .append(e.getValue() == null ? "" : e.getValue()).append("\r\n");
            }
        }
        sb.append("--").append(boundary).append("--\r\n");
        return sb.toString();
    }

    private static String buildRequestText(String method, URI uri, Map<String, String> headers,
                                           byte[] payload, String charset) {
        StringBuilder sb = new StringBuilder();
        sb.append(method).append(' ').append(uri.getRawPath().isEmpty() ? "/" : uri.getRawPath());
        if (uri.getRawQuery() != null && !uri.getRawQuery().isEmpty()) {
            sb.append('?').append(uri.getRawQuery());
        }
        sb.append(" HTTP/1.1\n");
        sb.append("Host: ").append(uri.getHost());
        if (uri.getPort() != -1) {
            sb.append(':').append(uri.getPort());
        }
        sb.append('\n');
        headers.forEach((k, v) -> sb.append(k).append(": ").append(v).append('\n'));
        sb.append('\n');
        if (payload.length > 0) {
            sb.append(new String(payload, Charset.forName(charset)));
        }
        return sb.toString();
    }

    private static void writeBody(HttpURLConnection connection, byte[] bytes) throws IOException {
        try (OutputStream out = connection.getOutputStream()) {
            out.write(bytes);
            out.flush();
        }
    }

    private static String appendQuery(String url, Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return url;
        }
        StringBuilder sb = new StringBuilder(url);
        sb.append(url.contains("?") ? '&' : '?');
        boolean first = true;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            if (!first) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(entry.getValue() == null ? "" : entry.getValue(),
                            StandardCharsets.UTF_8));
            first = false;
        }
        return sb.toString();
    }

    private static String formBody(Map<String, String> params) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        if (params != null) {
            for (Map.Entry<String, String> entry : params.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank()) {
                    continue;
                }
                if (!first) {
                    sb.append('&');
                }
                sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                        .append('=')
                        .append(URLEncoder.encode(entry.getValue() == null ? "" : entry.getValue(),
                                StandardCharsets.UTF_8));
                first = false;
            }
        }
        return sb.toString();
    }

    private static String readBody(HttpURLConnection connection, String charset) throws IOException {
        InputStream stream = connection.getResponseCode() >= 200 && connection.getResponseCode() < 300
                ? connection.getInputStream() : connection.getErrorStream();
        if (stream == null) {
            return "";
        }
        Charset cs = Charset.forName(charset);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(stream, cs))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (IOException ignored) {
            // 部分实现关闭 errorStream 时抛异常，已读内容仍然有效
        }
        return sb.toString();
    }

    static String charsetOf(String contentType, String fallback) {
        if (contentType == null) {
            return fallback == null ? StandardCharsets.UTF_8.name() : fallback;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        int index = lower.indexOf("charset=");
        if (index < 0) {
            return fallback == null ? StandardCharsets.UTF_8.name() : fallback;
        }
        String value = contentType.substring(index + 8).trim();
        int semicolon = value.indexOf(';');
        if (semicolon >= 0) {
            value = value.substring(0, semicolon);
        }
        value = value.replace("\"", "").trim();
        try {
            Charset.forName(value);
            return value;
        } catch (Exception ignored) {
            return fallback == null ? StandardCharsets.UTF_8.name() : fallback;
        }
    }

    private static final X509TrustManager TRUST_ALL = new X509TrustManager() {
        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }
    };
}
