import java.util.LinkedHashMap;
import java.util.Map;

/**
 * API 接口测试样例库与配置说明。每种接口类型包含完整可运行的报文样例，
 * 既供界面"快速样例"一键加载，也通过 fullHelp() 在界面内展示说明文档。
 */
final class ApiSamples {
    private ApiSamples() {
    }

    /** 一个样例：URL/方法/Body 类型/头/Body 文本 + 四类参数 + 说明。 */
    record Sample(String name, String url, String method, String bodyType,
                  String headers, String body, Map<String, String> query,
                  Map<String, String> path, Map<String, String> cookie,
                  Map<String, String> form, String description) {
    }

    private static final Map<String, Sample> SAMPLES = build();

    private static Map<String, Sample> build() {
        Map<String, Sample> map = new LinkedHashMap<>();

        map.put("1. GET 查询参数", new Sample(
                "GET 查询参数",
                "https://jsonplaceholder.typicode.com/posts",
                "GET", "NONE",
                "Accept: application/json",
                "",
                kv("userId", "1"), kv(), kv(), kv(),
                "用途：查询资源列表，参数全部放在 URL 查询串。\n"
                        + "配置：Method=GET，Body 类型=NONE，Query 参数填 userId=1。\n"
                        + "请求报文：GET /posts?userId=1 HTTP/1.1  Host: jsonplaceholder.typicode.com  Accept: application/json\n"
                        + "响应样例：200 OK，返回 JSON 数组，每个元素含 userId/id/title/body。\n"
                        + "curl 对照：curl -X GET 'https://jsonplaceholder.typicode.com/posts?userId=1'"
        ));

        map.put("2. GET 路径参数", new Sample(
                "GET 路径参数",
                "https://jsonplaceholder.typicode.com/users/{id}",
                "GET", "NONE",
                "Accept: application/json",
                "",
                kv(), kv("id", "1"), kv(), kv(),
                "用途：RESTful 单资源查询，id 写在 URL 路径中。\n"
                        + "配置：URL 用 {id} 占位，Path 参数填 id=1，Method=GET。\n"
                        + "请求报文：GET /users/1 HTTP/1.1  Host: jsonplaceholder.typicode.com\n"
                        + "响应样例：200 OK，返回该用户的 JSON 对象（id/name/email/address 等）。\n"
                        + "curl 对照：curl 'https://jsonplaceholder.typicode.com/users/1'"
        ));

        map.put("3. POST JSON", new Sample(
                "POST JSON",
                "https://jsonplaceholder.typicode.com/posts",
                "POST", "JSON",
                "Content-Type: application/json; charset=UTF-8\nAccept: application/json",
                "{\n  \"title\": \"测试标题\",\n  \"body\": \"这是请求体内容\",\n  \"userId\": 1\n}",
                kv(), kv(), kv(), kv(),
                "用途：创建资源，最常见的 REST 接口类型。\n"
                        + "配置：Method=POST，Body 类型=JSON，Headers 设 Content-Type: application/json，Body 填 JSON。\n"
                        + "请求报文：POST /posts HTTP/1.1  Content-Type: application/json\n\n"
                        + "{\"title\":\"测试标题\",\"body\":\"这是请求体内容\",\"userId\":1}\n"
                        + "响应样例：201 Created，返回含 id 的新资源对象。\n"
                        + "curl 对照：curl -X POST -H 'Content-Type: application/json' -d '{\"title\":\"测试标题\"}' https://jsonplaceholder.typicode.com/posts"
        ));

        map.put("4. POST 表单", new Sample(
                "POST 表单",
                "https://httpbin.org/post",
                "POST", "FORM",
                "Content-Type: application/x-www-form-urlencoded",
                "",
                kv(), kv(), kv(), kv("username", "admin"),
                "用途：传统表单提交（application/x-www-form-urlencoded）。\n"
                        + "配置：Method=POST，Body 类型=FORM，在「表单字段」页签填 username=admin。\n"
                        + "请求报文：POST /post HTTP/1.1  Content-Type: application/x-www-form-urlencoded\n\nusername=admin\n"
                        + "响应样例：200 OK，httpbin 回显 form 字段。\n"
                        + "curl 对照：curl -X POST -d 'username=admin' https://httpbin.org/post"
        ));

        map.put("5. POST Multipart", new Sample(
                "POST Multipart",
                "https://httpbin.org/post",
                "POST", "MULTIPART",
                "Accept: application/json",
                "",
                kv(), kv(), kv(), kv("file", "示例文件内容"),
                "用途：文件上传/多字段提交（multipart/form-data），工具自动生成 boundary。\n"
                        + "配置：Method=POST，Body 类型=MULTIPART，在「表单字段」页签填字段名与值（或文件内容）。\n"
                        + "请求报文：POST /post HTTP/1.1  Content-Type: multipart/form-data; boundary=----...\n\n"
                        + "------...\r\nContent-Disposition: form-data; name=\"file\"\r\n\r\n示例文件内容\r\n------...--\n"
                        + "响应样例：200 OK，回显 files/form 字段。\n"
                        + "curl 对照：curl -F 'file=示例文件内容' https://httpbin.org/post"
        ));

        map.put("6. PUT 更新", new Sample(
                "PUT 更新",
                "https://jsonplaceholder.typicode.com/posts/{id}",
                "PUT", "JSON",
                "Content-Type: application/json; charset=UTF-8",
                "{\n  \"id\": 1,\n  \"title\": \"更新后的标题\",\n  \"body\": \"更新后的内容\",\n  \"userId\": 1\n}",
                kv(), kv("id", "1"), kv(), kv(),
                "用途：整体更新资源（幂等）。\n"
                        + "配置：URL 用 {id}，Path 参数 id=1，Method=PUT，Body 类型=JSON。\n"
                        + "请求报文：PUT /posts/1 HTTP/1.1  Content-Type: application/json\n\n{...}\n"
                        + "响应样例：200 OK，返回更新后的资源对象。\n"
                        + "curl 对照：curl -X PUT -H 'Content-Type: application/json' -d '{...}' https://jsonplaceholder.typicode.com/posts/1"
        ));

        map.put("7. PATCH 局部更新", new Sample(
                "PATCH 局部更新",
                "https://jsonplaceholder.typicode.com/posts/{id}",
                "PATCH", "JSON",
                "Content-Type: application/json; charset=UTF-8",
                "{\n  \"title\": \"仅更新标题\"\n}",
                kv(), kv("id", "1"), kv(), kv(),
                "用途：局部更新资源。JDK 内置 HttpURLConnection 不支持 PATCH，本工具使用 HttpClient 完整支持。\n"
                        + "配置：Method=PATCH，Body 类型=JSON，只提交需要修改的字段。\n"
                        + "请求报文：PATCH /posts/1 HTTP/1.1  Content-Type: application/json\n\n{\"title\":\"仅更新标题\"}\n"
                        + "响应样例：200 OK，返回更新后的资源对象。\n"
                        + "curl 对照：curl -X PATCH -H 'Content-Type: application/json' -d '{\"title\":\"仅更新标题\"}' https://jsonplaceholder.typicode.com/posts/1"
        ));

        map.put("8. DELETE 删除", new Sample(
                "DELETE 删除",
                "https://jsonplaceholder.typicode.com/posts/{id}",
                "DELETE", "NONE",
                "Accept: application/json",
                "",
                kv(), kv("id", "1"), kv(), kv(),
                "用途：删除资源。\n"
                        + "配置：URL 用 {id}，Path 参数 id=1，Method=DELETE，Body 类型=NONE。\n"
                        + "请求报文：DELETE /posts/1 HTTP/1.1  Host: jsonplaceholder.typicode.com\n"
                        + "响应样例：200 OK，返回空对象 {}。\n"
                        + "curl 对照：curl -X DELETE https://jsonplaceholder.typicode.com/posts/1"
        ));

        map.put("9. HEAD 请求头", new Sample(
                "HEAD 请求头",
                "https://www.example.com",
                "HEAD", "NONE",
                "Accept: */*",
                "",
                kv(), kv(), kv(), kv(),
                "用途：只取响应头，不返回响应体（常用于探测资源是否存在/大小）。\n"
                        + "配置：Method=HEAD，Body 类型=NONE。\n"
                        + "请求报文：HEAD / HTTP/1.1  Host: www.example.com\n"
                        + "响应样例：200 OK，仅响应头（Content-Type/Content-Length 等），响应体为空。\n"
                        + "curl 对照：curl -I https://www.example.com"
        ));

        map.put("10. OPTIONS 预检", new Sample(
                "OPTIONS 预检",
                "https://httpbin.org/get",
                "OPTIONS", "NONE",
                "Origin: https://example.com\nAccess-Control-Request-Method: POST",
                "",
                kv(), kv(), kv(), kv(),
                "用途：CORS 跨域预检，查询服务器允许的方法与头。\n"
                        + "配置：Method=OPTIONS，Headers 填 Origin 与 Access-Control-Request-Method。\n"
                        + "请求报文：OPTIONS /get HTTP/1.1  Origin: https://example.com  Access-Control-Request-Method: POST\n"
                        + "响应样例：200 OK，响应头含 Access-Control-Allow-Methods/Allow-Headers。\n"
                        + "curl 对照：curl -X OPTIONS -H 'Origin: https://example.com' https://httpbin.org/get"
        ));

        map.put("11. TRACE 回显", new Sample(
                "TRACE 回显",
                "https://httpbin.org/get",
                "TRACE", "NONE",
                "Max-Forwards: 5",
                "",
                kv(), kv(), kv(), kv(),
                "用途：诊断代理链路，服务器回显收到的请求报文。许多服务器出于安全会禁用 TRACE。\n"
                        + "配置：Method=TRACE，Body 类型=NONE。\n"
                        + "请求报文：TRACE /get HTTP/1.1  Max-Forwards: 5\n"
                        + "响应样例：200 OK，响应体回显请求行与请求头；若被禁用返回 405 Method Not Allowed。\n"
                        + "curl 对照：curl -X TRACE https://httpbin.org/get"
        ));

        map.put("12. Bearer 令牌", new Sample(
                "Bearer 令牌鉴权",
                "https://httpbin.org/bearer",
                "GET", "NONE",
                "Accept: application/json\nAuthorization: Bearer your_token_here",
                "",
                kv(), kv(), kv(), kv(),
                "用途：OAuth2 / JWT  Bearer 令牌鉴权接口。\n"
                        + "配置：在 Headers 填 Authorization: Bearer <令牌>。保存配置时该值会脱敏为 <redacted>。\n"
                        + "请求报文：GET /bearer HTTP/1.1  Authorization: Bearer your_token_here\n"
                        + "响应样例：200 OK，回显认证状态与令牌。\n"
                        + "curl 对照：curl -H 'Authorization: Bearer <token>' https://httpbin.org/bearer"
        ));

        map.put("13. Cookie 会话", new Sample(
                "Cookie 会话",
                "https://httpbin.org/cookies",
                "GET", "NONE",
                "Accept: application/json",
                "",
                kv(), kv(), kv("sessionid", "abc123"), kv(),
                "用途：携带会话 Cookie 访问需登录接口。\n"
                        + "配置：在「Cookie」页签填 sessionid=abc123，工具会生成 Cookie 请求头。\n"
                        + "请求报文：GET /cookies HTTP/1.1  Cookie: sessionid=abc123\n"
                        + "响应样例：200 OK，回显收到的 cookies。\n"
                        + "curl 对照：curl -b 'sessionid=abc123' https://httpbin.org/cookies"
        ));

        map.put("14. XML 接口", new Sample(
                "XML 接口",
                "https://httpbin.org/post",
                "POST", "XML",
                "Content-Type: application/xml; charset=UTF-8\nAccept: application/xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<request>\n  <name>张三</name>\n  <age>30</age>\n</request>",
                kv(), kv(), kv(), kv(),
                "用途：SOAP / XML 报文接口。\n"
                        + "配置：Method=POST，Body 类型=XML，Headers 设 Content-Type: application/xml。\n"
                        + "请求报文：POST /post HTTP/1.1  Content-Type: application/xml\n\n<?xml version=\"1.0\"?><request>...</request>\n"
                        + "响应样例：200 OK，回显 XML 或按服务端约定返回。\n"
                        + "curl 对照：curl -X POST -H 'Content-Type: application/xml' -d '<request>...</request>' https://httpbin.org/post"
        ));

        map.put("15. 纯文本", new Sample(
                "纯文本接口",
                "https://httpbin.org/post",
                "POST", "TEXT",
                "Content-Type: text/plain; charset=UTF-8",
                "这是一段纯文本请求内容，支持中文。",
                kv(), kv(), kv(), kv(),
                "用途：日志上报、简单文本推送等接口。\n"
                        + "配置：Method=POST，Body 类型=TEXT，Headers 设 Content-Type: text/plain。\n"
                        + "请求报文：POST /post HTTP/1.1  Content-Type: text/plain; charset=UTF-8\n\n这是一段纯文本请求内容\n"
                        + "响应样例：200 OK，回显 data 字段。\n"
                        + "curl 对照：curl -X POST -H 'Content-Type: text/plain' -d '文本' https://httpbin.org/post"
        ));

        return map;
    }

    static String[] names() {
        return SAMPLES.keySet().toArray(new String[0]);
    }

    static Sample get(String name) {
        return SAMPLES.get(name);
    }

    static String fullHelp() {
        StringBuilder sb = new StringBuilder();
        sb.append(HELP_HEADER);
        for (Sample s : SAMPLES.values()) {
            sb.append("\n").append("=".repeat(70)).append("\n");
            sb.append("【").append(s.name()).append("】\n");
            sb.append(s.description()).append("\n\n");
            sb.append("请求方法: ").append(s.method()).append("\n");
            sb.append("URL: ").append(s.url()).append("\n");
            sb.append("Body 类型: ").append(s.bodyType()).append("\n");
            sb.append("请求头:\n").append(indent(s.headers())).append("\n");
            if (!s.query().isEmpty()) {
                sb.append("Query 参数: ").append(s.query()).append("\n");
            }
            if (!s.path().isEmpty()) {
                sb.append("Path 参数: ").append(s.path()).append("\n");
            }
            if (!s.cookie().isEmpty()) {
                sb.append("Cookie: ").append(s.cookie()).append("\n");
            }
            if (!s.form().isEmpty()) {
                sb.append("表单字段: ").append(s.form()).append("\n");
            }
            sb.append("请求体:\n").append(indent(s.body())).append("\n");
        }
        return sb.toString();
    }

    private static String indent(String text) {
        if (text == null || text.isEmpty()) {
            return "  （无）";
        }
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\\R", -1)) {
            sb.append("    ").append(line).append('\n');
        }
        String value = sb.toString();
        return value.replaceAll("\\s+$", "");
    }

    private static Map<String, String> kv(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    private static final String HELP_HEADER = """
            API 接口测试工具 — 配置说明与报文样例
            版本 5.0  ·  支持 GET/POST/PUT/DELETE/PATCH/HEAD/OPTIONS/TRACE

            一、界面字段说明
              · URL       ：目标地址，可含 {id} 形式的路径占位符
              · Method    ：HTTP 方法，全部标准方法均支持
              · Body 类型 ：NONE(无体) / JSON / FORM(表单) / MULTIPART(文件上传) / TEXT(文本) / XML
              · Headers   ：请求头，每行 "名称: 值"，敏感值保存时默认脱敏
              · Query 参数：追加到 URL 的查询串（?a=1&b=2）
              · Path 参数 ：替换 URL 中的 {name} 占位符，如 /users/{id} + id=123
              · Cookie    ：以 Cookie 请求头发送
              · 表单字段  ：FORM/MULTIPART 时的字段键值对
              · 请求报文  ：实际发出的 HTTP 报文预览，便于核对
              · 超时      ：连接与读取超时秒数，默认 10 秒

            二、使用方法
              1) 从"快速样例"下拉选择一个接口类型，点"加载样例"；
              2) 按需修改 URL、参数、请求头、Body；
              3) 点 Send Request，查看响应状态、响应头与格式化响应体；
              4) 可用 Save 保存配置（令牌默认脱敏），用 Load 载入历史。

            三、安全提示
              · HTTPS 证书默认校验；"跳过SSL证书验证"仅用于可信内网自签名环境。
              · 含令牌的配置默认脱敏为 <redacted>，需重新填写才能调用接口。
            """;
}
