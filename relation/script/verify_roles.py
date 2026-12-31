# -*- coding: utf-8 -*-
"""内置 RBAC 全角色验收脚本：对全新种子库逐用户真实登录后校验权限矩阵。

前置（详见同目录 README.md）：
  1. 用 db-init.sh 建全新库并种入基础种子；
  2. 把 seed_test_users.sql 种入该库（admin 之外的五个测试用户，口令均为 admin123）；
  3. 以该库连接启动 identity-hub（建议端口 9111 避免与已有实例冲突）；
  4. 在仓库根目录执行：python relation/script/verify_roles.py [用户名]（admin 已改密时用 IH_VERIFY_ADMIN_PASSWORD 传入新口令）
  5. 密码登录使用前端同款 SM2 加密 helper（frontend/scripts/encrypt-login-credential.mjs），需已安装 Node.js 并执行过 `npm install`（frontend/node_modules 存在）
环境变量：
  IH_VERIFY_BASE_URL   应用基址，默认 http://127.0.0.1:9111
  IH_VERIFY_USER_PASSWORD  测试用户口令，默认 admin123
  IH_VERIFY_ADMIN_PASSWORD 种子管理员 admin 口令，默认 admin123（首次登录后改过密则须传入新口令）
"""
import http.cookiejar
import json
import os
import re
import secrets
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request

sys.stdout.reconfigure(encoding="utf-8")

BASE = os.environ.get("IH_VERIFY_BASE_URL", "http://127.0.0.1:9111")
ENCRYPT_HELPER = os.path.abspath(os.path.join(
    os.path.dirname(__file__), "..", "..", "frontend", "scripts", "encrypt-login-credential.mjs"))
PASSWORD = os.environ.get("IH_VERIFY_USER_PASSWORD", "admin123")
ADMIN_PASSWORD = os.environ.get("IH_VERIFY_ADMIN_PASSWORD", PASSWORD)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class Client:
    """带独立 Cookie 罐的 HTTP 客户端：每个用户一份登录态，互不串扰。"""

    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(self.jar), NoRedirect())

    def csrf(self):
        for c in self.jar:
            if c.name == "idaas_csrf_token":
                return c.value
        return ""

    def call(self, method, path, body=None):
        url = BASE + path
        if method != "GET":
            tok = self.csrf()
            if tok:
                url += ("&" if "?" in url else "?") + "__csrf_token=" + urllib.parse.quote(tok, safe="")
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(url, data=data, method=method,
                                       headers={"Content-Type": "application/json"} if data else {})
        try:
            with self.opener.open(req) as resp:
                return resp.status, resp.headers.get("Location"), resp.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as e:
            return e.code, e.headers.get("Location"), e.read().decode("utf-8", "replace")
        except urllib.error.URLError as e:
            # 网络不可达计为普通失败项（状态码 -1），由 main 的期望矩阵统一报告并以非零退出。
            return -1, None, f"URLError: {e}"

    def json(self, method, path, body=None):
        st, loc, raw = self.call(method, path, body)
        try:
            return st, json.loads(raw) if raw else None
        except Exception:
            return st, {"raw": raw[:300]}


def encrypt_login_credential(key_info, trace_id, username, password):
    """调用与前端一致的 SM2 加密 helper，返回 iha1.SM2.login-credential 信封。"""
    request = {
        "payload": {"traceId": trace_id, "username": username, "password": password},
        "keyInfo": {
            "keyName": key_info.get("keyName"),
            "keyId": key_info.get("keyId"),
            "algorithm": key_info.get("algorithm"),
            "publicKey": key_info.get("publicKey"),
        },
    }
    try:
        completed = subprocess.run(
            ["node", ENCRYPT_HELPER],
            input=json.dumps(request, ensure_ascii=False),
            text=True,
            capture_output=True,
            check=True,
        )
    except FileNotFoundError:
        return None, "node 不可用：请安装 Node.js 并在 frontend/ 执行 npm install"
    except subprocess.CalledProcessError as exc:
        return None, "encrypt_login_credential failed: " + (exc.stderr or "").strip()
    return completed.stdout.strip(), None


def login(username, password):
    """复刻前端登录链路：授权跳转 -> 公钥加密密码认证 -> 完成第一步 -> 取码 -> 换码建管理端会话。"""
    c = Client()
    c.json("GET", "/api/open/v2.0/public/portal/user/index")  # 下发 CSRF Cookie
    state, nonce = secrets.token_hex(16), secrets.token_hex(16)
    qs = urllib.parse.urlencode({
        "client_id": "identity-hub-admin", "response_type": "code",
        "scope": "openid profile email", "redirect_uri": "/frontend/admin/#/oidc/callback",
        "state": state, "nonce": nonce})
    st, loc, raw = c.call("GET", "/application/oidc/authorize?" + qs)
    m = re.search(r"loginStateId=([^&#]+)", loc or "")
    if not m:
        return c, f"authorize->{st} loc={loc} body={raw[:200]}"
    login_state = m.group(1)
    st, begun = c.json("GET", "/api/open/v2.0/public/login/begin_first_auth?loginStateId="
                       + login_state + "&authenticationPluginInstanceId=password")
    trace = (begun.get("data") or {}).get("traceId")
    if not trace:
        return c, f"begin->{st} {begun}"
    st, key_response = c.json("GET", "/api/open/v2.0/public/login/credential-key")
    key_info = (key_response or {}).get("data") if isinstance(key_response, dict) else None
    if st != 200 or not key_info:
        return c, f"credential-key->{st} {key_response}"
    envelope, encrypt_error = encrypt_login_credential(key_info, trace, username, password)
    if encrypt_error:
        return c, encrypt_error
    st, r = c.json("POST", "/api/bff/v2.0/public/authenticate/password/authenticate",
                   {"traceId": trace, "credential": {"type": "password",
                    "values": {"encryptedCredential": envelope}}})
    if st != 200:
        return c, f"authenticate->{st} {r}"
    st, r = c.json("POST", "/api/open/v2.0/public/login/finish_first_auth",
                   {"loginStateId": login_state, "traceId": trace})
    if st != 200:
        return c, f"finish->{st} {r}"
    st, r = c.json("POST", "/api/open/v2.0/public/login/fetch_result", {"loginStateId": login_state})
    directive = ((r or {}).get("data") or {}).get("crossSiteRedirectDirective") or {}
    params = {p.get("key"): p.get("value") for p in (directive.get("parameters") or [])}
    code = params.get("code")
    if not code:
        return c, f"fetch_result->{st} {str(r)[:400]}"
    st, r = c.json("POST", "/api/admin/v1/auth/exchange",
                   {"code": code, "redirectUri": "/frontend/admin/#/oidc/callback",
                    "nonce": nonce, "state": state, "expectedState": state})
    if st != 200:
        return c, f"exchange->{st} {r}"
    return c, "OK"


def matrix(c):
    paths = {
        "users": "/api/admin/v1/users?size=1",
        "deptTree": "/api/admin/v1/departments/tree",
        "policy": "/api/admin/v1/user-policy",
        "audit": "/api/admin/v1/audit/events?page=1&size=1",
        "keys": "/api/admin/v1/signing-keys",
        "permSystems": "/api/admin/v1/permission-systems",
        "authSources": "/api/admin/v1/authentication-sources",
        "appInstances": "/api/admin/v1/application-plugin-instances",
        "notifSources": "/api/admin/v1/notification-sources",
        "userOptions": "/api/admin/v1/application-access/user-options?limit=1",
    }
    out = {}
    parse_error = False
    for k, p in paths.items():
        st, body = c.json("GET", p)
        out[k] = st
        if isinstance(body, dict) and "raw" in body:
            parse_error = True
    st, mine = c.json("GET", "/api/admin/v1/auth/my-permissions")
    if isinstance(mine, dict) and "raw" in mine:
        parse_error = True
    data = (mine or {}).get("data") or {}
    out["myPerm"] = st
    out["ops"] = len(data.get("operations") or [])
    out["groups"] = [m.get("name") for m in (data.get("menus") or [])]
    out["parseError"] = parse_error
    return out


USERS = [("admin", "platform-admin"), ("hruser", "hr-admin"), ("audituser", "audit-admin"),
         ("pluginuser", "plugin-admin"), ("permuser", "permission-admin"),
         ("plainuser", "无角色（应被管理端准入拒绝）")]

# 测试用户主键（与 seed_test_users.sql 对应）与应分配的内置角色 code。
TEST_ASSIGNMENTS = [(200001, "hr-admin"), (200002, "audit-admin"),
                    (200003, "plugin-admin"), (200004, "permission-admin")]

# 期望矩阵：未列路径一律期望 403；ops 为按种子功能目录展开后的操作数（目录变更时同步更新）。
PATH_KEYS = ["users", "deptTree", "policy", "audit", "keys", "permSystems",
             "authSources", "appInstances", "notifSources", "userOptions"]
LOGIN_MUST_FAIL = {"plainuser"}
EXPECT = {
    "admin": {"status": {k: 200 for k in PATH_KEYS}, "ops": 71,
              "groups": ["账号管理", "认证管理", "授权管理", "应用管理", "审计管理", "设置"]},
    "hruser": {"status": {"users": 200, "deptTree": 200, "policy": 200}, "ops": 15,
               "groups": ["账号管理"]},
    "audituser": {"status": {"audit": 200}, "ops": 1, "groups": ["审计管理"]},
    "pluginuser": {"status": {"authSources": 200, "appInstances": 200, "notifSources": 200},
                   "ops": 18, "groups": ["认证管理", "应用管理", "设置"]},
    "permuser": {"status": {"permSystems": 200, "userOptions": 200}, "ops": 28,
                 "groups": ["授权管理"]},
}
# 建系统链路期望：admin 两条写路径俱可；permuser 仅可建自定义系统内角色，写内置系统被拒。
CREATE_EXPECT = {
    "admin": {"create-system": 200, "builtin-role": 200, "custom-role": 200},
    "permuser": {"create-system": 200, "builtin-role": 403, "custom-role": 200},
}


def check_matrix(username, m):
    """纯函数：按期望矩阵核对一个用户的 matrix() 结果，返回失败项列表（空列表表示通过）。"""
    exp = EXPECT[username]
    failures = []
    if m.get("parseError"):
        failures.append(f"{username}: 响应 JSON 解析失败")
    for k in PATH_KEYS:
        want = exp["status"].get(k, 403)
        if m.get(k) != want:
            failures.append(f"{username}.{k}: want {want}, got {m.get(k)}")
    if m.get("myPerm") != 200:
        failures.append(f"{username}.myPerm: want 200, got {m.get('myPerm')}")
    if m.get("ops") != exp["ops"]:
        failures.append(f"{username}.ops: want {exp['ops']}, got {m.get('ops')}")
    if m.get("groups") != exp["groups"]:
        failures.append(f"{username}.groups: want {exp['groups']}, got {m.get('groups')}")
    return failures


def assign_roles(client):
    """以已登录的系统管理员会话给测试用户分配分工角色（准入行已由种子预置）。"""
    st, roles = client.json("GET", "/api/admin/v1/permission-systems/10001/roles")
    by_code = {r.get("code"): str(r.get("id")) for r in (roles or {}).get("data") or []}
    results = {}
    for uid, code in TEST_ASSIGNMENTS:
        st, _ = client.json("PUT", f"/api/admin/v1/permission-systems/10001/users/{uid}/roles",
                            {"roleIds": [by_code[code]]})
        results[code] = st
    return results


def main():
    only = sys.argv[1] if len(sys.argv) > 1 else None
    failures = []
    # 前置自举：先以系统管理员登录并给测试用户分配角色，否则分工用户会被准入拒绝。
    admin_client, msg = login("admin", ADMIN_PASSWORD)
    if msg != "OK":
        failures.append(f"bootstrap admin login failed: {msg}")
        print("bootstrap admin login:", msg)
    else:
        assigned = assign_roles(admin_client)
        print("bootstrap admin login: OK ->", assigned)
        for code, st in (assigned or {}).items():
            if st != 200:
                failures.append(f"assign_roles.{code}: want 200, got {st}")
    for username, label in USERS:
        if only and username != only:
            continue
        c, msg = login(username, ADMIN_PASSWORD if username == "admin" else PASSWORD)
        print(f"== {username} ({label}) login: {msg}")
        if msg != "OK":
            if username not in LOGIN_MUST_FAIL:
                failures.append(f"{username} login failed: {msg}")
            continue
        if username in LOGIN_MUST_FAIL:
            failures.append(f"{username} should be rejected at admission but logged in")
            continue
        result = matrix(c)
        print("  ", json.dumps(result, ensure_ascii=False))
        failures.extend(check_matrix(username, result))
        if username in ("permuser", "admin"):
            stamp = username
            want = CREATE_EXPECT[username]
            st, created = c.json("POST", "/api/admin/v1/permission-systems",
                                 {"code": f"verify-{stamp}", "name": f"验证系统-{stamp}"})
            cid = ((created or {}).get("data") or {}).get("id")
            print(f"   create-system->{st} id={cid}")
            if st != want["create-system"]:
                failures.append(f"{stamp}.create-system: want {want['create-system']}, got {st}")
            st2, _ = c.json("POST", "/api/admin/v1/permission-systems/10001/roles",
                            {"code": f"builtin-role-{stamp}", "name": "内置角色测试"})
            print(f"   create-builtin-role->{st2}")
            if st2 != want["builtin-role"]:
                failures.append(f"{stamp}.builtin-role: want {want['builtin-role']}, got {st2}")
            if cid:
                st3, _ = c.json("POST", f"/api/admin/v1/permission-systems/{cid}/roles",
                                {"code": "member", "name": "成员"})
                print(f"   create-custom-role->{st3}")
                if st3 != want["custom-role"]:
                    failures.append(f"{stamp}.custom-role: want {want['custom-role']}, got {st3}")
    if failures:
        print("FAILURES:")
        for f in failures:
            print(" -", f)
        sys.exit(1)
    print("ALL CHECKS PASSED")


if __name__ == "__main__":
    main()
