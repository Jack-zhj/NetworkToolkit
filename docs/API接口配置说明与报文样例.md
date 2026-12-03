# API 接口测试工具 — 配置说明与报文样例

适用版本：NetworkToolkit v5.0 · 支持全部标准 HTTP 方法

---

## 一、界面字段速查

| 字段 | 作用 |
|---|---|
| URL | 目标地址，可含 `{id}` 形式的路径占位符 |
| Method | GET / POST / PUT / DELETE / PATCH / HEAD / OPTIONS / TRACE |
| Body 类型 | NONE / JSON / FORM / MULTIPART / TEXT / XML |
| Headers | 请求头，每行 `名称: 值`；敏感值保存时自动脱敏 |
| Query 参数 | 追加到 URL 的查询串 `?a=1&b=2` |
| Path 参数 | 替换 URL 中的 `{name}` 占位符 |
| Cookie | 生成 `Cookie` 请求头 |
| 表单字段 | FORM / MULTIPART 时的字段键值对 |
| 请求报文 | 实际发出的 HTTP 报文预览，便于核对 |
| 超时 | 连接与读取超时秒数，默认 10 秒 |

**操作流程**：选择「快速样例」→ 点「加载样例」→ 修改参数 → 点 `Send Request` → 查看响应与「请求报文」页签。点「接口样例说明」可在程序内查看完整文档。

---

## 二、各接口类型完整样例

### 1. GET 查询参数

- **用途**：查询资源列表，参数放 URL 查询串。
- **配置**：Method=GET，Body 类型=NONE，Query 参数 `userId=1`。
- **请求报文**：
```http
GET /posts?userId=1 HTTP/1.1
Host: jsonplaceholder.typicode.com
Accept: application/json
User-Agent: NetworkToolkit/5.0
```
- **响应样例**（200 OK）：
```json
[
  {"userId": 1, "id": 1, "title": "sunt aut...", "body": "quia et suscipit..."}
]
```
- **curl 对照**：`curl -X GET 'https://jsonplaceholder.typicode.com/posts?userId=1'`

### 2. GET 路径参数

- **用途**：RESTful 单资源查询。
- **配置**：URL 填 `https://jsonplaceholder.typicode.com/users/{id}`，Path 参数 `id=1`。
- **请求报文**：
```http
GET /users/1 HTTP/1.1
Host: jsonplaceholder.typicode.com
Accept: application/json
```
- **响应样例**（200 OK）：`{"id": 1, "name": "Leanne Graham", "email": "Sincere@april.biz", ...}`
- **curl 对照**：`curl 'https://jsonplaceholder.typicode.com/users/1'`

### 3. POST JSON（最常用）

- **用途**：创建资源。
- **配置**：Method=POST，Body 类型=JSON，Headers 设 `Content-Type: application/json; charset=UTF-8`。
- **请求报文**：
```http
POST /posts HTTP/1.1
Host: jsonplaceholder.typicode.com
Content-Type: application/json; charset=UTF-8
Accept: application/json

{
  "title": "测试标题",
  "body": "这是请求体内容",
  "userId": 1
}
```
- **响应样例**（201 Created）：`{"id": 101, "title": "测试标题", ...}`
- **curl 对照**：`curl -X POST -H 'Content-Type: application/json' -d '{"title":"测试标题"}' https://jsonplaceholder.typicode.com/posts`

### 4. POST 表单（x-www-form-urlencoded）

- **用途**：传统 HTML 表单提交。
- **配置**：Body 类型=FORM，在「表单字段」页签填 `username=admin`。
- **请求报文**：
```http
POST /post HTTP/1.1
Host: httpbin.org
Content-Type: application/x-www-form-urlencoded; charset=UTF-8

username=admin
```
- **响应样例**（200 OK）：`{"form": {"username": "admin"}, ...}`
- **curl 对照**：`curl -X POST -d 'username=admin' https://httpbin.org/post`

### 5. POST Multipart（文件上传）

- **用途**：文件上传 / 多字段提交，工具自动生成 boundary。
- **配置**：Body 类型=MULTIPART，「表单字段」填字段名与内容。
- **请求报文**：
```http
POST /post HTTP/1.1
Host: httpbin.org
Content-Type: multipart/form-data; boundary=----NetworkToolkitBoundary1a2b3c

------NetworkToolkitBoundary1a2b3c
Content-Disposition: form-data; name="file"

示例文件内容
------NetworkToolkitBoundary1a2b3c--
```
- **响应样例**（200 OK）：`{"files": {"file": "示例文件内容"}, ...}`
- **curl 对照**：`curl -F 'file=示例文件内容' https://httpbin.org/post`

### 6. PUT 整体更新

- **用途**：整体替换资源（幂等）。
- **配置**：URL 用 `{id}`，Path 参数 `id=1`，Method=PUT，Body=JSON。
- **请求报文**：
```http
PUT /posts/1 HTTP/1.1
Host: jsonplaceholder.typicode.com
Content-Type: application/json; charset=UTF-8

{"id": 1, "title": "更新后的标题", "body": "更新后的内容", "userId": 1}
```
- **响应样例**（200 OK）：返回更新后的资源对象。
- **curl 对照**：`curl -X PUT -H 'Content-Type: application/json' -d '{...}' https://jsonplaceholder.typicode.com/posts/1`

### 7. PATCH 局部更新

- **用途**：只更新部分字段。注：JDK 原生 `HttpURLConnection` 不支持 PATCH，本工具用 `HttpClient` 完整支持。
- **配置**：Method=PATCH，Body=JSON，只提交需修改的字段。
- **请求报文**：
```http
PATCH /posts/1 HTTP/1.1
Host: jsonplaceholder.typicode.com
Content-Type: application/json; charset=UTF-8

{"title": "仅更新标题"}
```
- **响应样例**（200 OK）：返回更新后的资源对象。
- **curl 对照**：`curl -X PATCH -H 'Content-Type: application/json' -d '{"title":"仅更新标题"}' https://jsonplaceholder.typicode.com/posts/1`

### 8. DELETE 删除

- **请求报文**：
```http
DELETE /posts/1 HTTP/1.1
Host: jsonplaceholder.typicode.com
```
- **响应样例**（200 OK）：`{}`
- **curl 对照**：`curl -X DELETE https://jsonplaceholder.typicode.com/posts/1`

### 9. HEAD 请求头探测

- **用途**：只取响应头，不返回响应体（探测资源存在性/大小）。
- **请求报文**：`HEAD / HTTP/1.1  Host: www.example.com`
- **响应样例**（200 OK）：仅响应头（Content-Type / Content-Length 等），响应体为空。
- **curl 对照**：`curl -I https://www.example.com`

### 10. OPTIONS CORS 预检

- **用途**：查询服务器允许的方法与头。
- **配置**：Method=OPTIONS，Headers 填 `Origin: https://example.com` 与 `Access-Control-Request-Method: POST`。
- **请求报文**：
```http
OPTIONS /get HTTP/1.1
Host: httpbin.org
Origin: https://example.com
Access-Control-Request-Method: POST
```
- **响应样例**（200 OK）：响应头含 `Access-Control-Allow-Methods`、`Access-Control-Allow-Headers`。
- **curl 对照**：`curl -X OPTIONS -H 'Origin: https://example.com' https://httpbin.org/get`

### 11. TRACE 链路诊断

- **用途**：诊断代理链路，服务器回显收到的请求。许多服务器出于安全禁用 TRACE。
- **请求报文**：`TRACE /get HTTP/1.1  Host: httpbin.org  Max-Forwards: 5`
- **响应样例**：200 OK 回显请求报文；若禁用返回 405 Method Not Allowed。
- **curl 对照**：`curl -X TRACE https://httpbin.org/get`

### 12. Bearer 令牌鉴权

- **用途**：OAuth2 / JWT 鉴权。
- **配置**：Headers 填 `Authorization: Bearer your_token_here`。保存配置时令牌自动脱敏为 `<redacted>`。
- **请求报文**：
```http
GET /bearer HTTP/1.1
Host: httpbin.org
Authorization: Bearer your_token_here
```
- **响应样例**（200 OK）：`{"authenticated": true, "token": "..."}`
- **curl 对照**：`curl -H 'Authorization: Bearer <token>' https://httpbin.org/bearer`

### 13. Cookie 会话

- **用途**：携带会话 Cookie 访问需登录接口。
- **配置**：「Cookie」页签填 `sessionid=abc123`。
- **请求报文**：
```http
GET /cookies HTTP/1.1
Host: httpbin.org
Cookie: sessionid=abc123
```
- **响应样例**（200 OK）：`{"cookies": {"sessionid": "abc123"}}`
- **curl 对照**：`curl -b 'sessionid=abc123' https://httpbin.org/cookies`

### 14. XML / SOAP 接口

- **配置**：Body 类型=XML，Headers 设 `Content-Type: application/xml; charset=UTF-8`。
- **请求报文**：
```http
POST /post HTTP/1.1
Host: httpbin.org
Content-Type: application/xml; charset=UTF-8

<?xml version="1.0" encoding="UTF-8"?>
<request>
  <name>张三</name>
  <age>30</age>
</request>
```
- **响应样例**：按服务端约定返回 XML 或 JSON。
- **curl 对照**：`curl -X POST -H 'Content-Type: application/xml' -d '<request>...</request>' https://httpbin.org/post`

### 15. 纯文本接口

- **用途**：日志上报、文本推送。
- **配置**：Body 类型=TEXT，Headers 设 `Content-Type: text/plain; charset=UTF-8`。
- **请求报文**：
```http
POST /post HTTP/1.1
Host: httpbin.org
Content-Type: text/plain; charset=UTF-8

这是一段纯文本请求内容，支持中文。
```
- **响应样例**（200 OK）：`{"data": "这是一段纯文本请求内容，支持中文。", ...}`
- **curl 对照**：`curl -X POST -H 'Content-Type: text/plain' -d '文本' https://httpbin.org/post`

---

## 三、常见问题

| 问题 | 原因与处理 |
|---|---|
| 中文显示成小方框 | 已内置中文字体适配；若仍出现，检查系统是否安装微软雅黑/宋体 |
| 响应中文乱码 | 工具优先按响应头 charset 解码；服务端未声明时按界面「响应编码」下拉框解码，可切换 GBK/UTF-8 |
| PATCH 方法报 405 | 服务端不支持，非工具问题；可尝试 POST + `_method=PATCH` 覆盖 |
| HTTPS 证书错误 | 仅可信内网自签名环境勾选「跳过SSL证书验证」，公网请导入证书 |
| 保存配置后令牌变成 `<redacted>` | 安全设计；需重新填写令牌才能调用，或勾选「保存凭据」（不推荐） |
| 请求超时 | 调整「超时(秒)」输入框，默认 10 秒 |
| Path 参数未替换 | 确认 URL 中占位符写法为 `{name}`，Path 参数 Key 与占位符名一致 |

---

## 四、安全说明

- HTTPS 证书默认校验，跳过验证仅当前请求生效，不写入配置。
- 含 `token/secret/password/appkey/authorization/cookie` 的字段保存时默认脱敏。
- 配置存放于程序同目录 `history_record\`，请妥善保管，勿外发。
