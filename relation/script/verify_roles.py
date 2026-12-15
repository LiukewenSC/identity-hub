# -*- coding: utf-8 -*-
"""内置 RBAC 全角色验收脚本：对全新种子库逐用户真实登录后校验权限矩阵。

前置（详见同目录 README.md）：
  1. 用 db-init.sh 建全新库并种入基础种子；
  2. 把 seed_test_users.sql 种入该库（admin 之外的五个测试用户，口令同为 admin123）；
  3. 以该库连接启动 identity-hub（建议端口 9111 避免与已有实例冲突）；
  4. 在仓库根目录执行：python relation/script/verify_roles.py [用户名]
环境变量：
  IH_VERIFY_BASE_URL   应用基址，默认 http://127.0.0.1:9111
  IH_VERIFY_USER_PASSWORD  测试用户口令，默认 admin123
"""
import http.cookiejar
import json
import os
import re
import secrets
import sys
import urllib.error
import urllib.parse
import urllib.request

sys.stdout.reconfigure(encoding="utf-8")

BASE = os.environ.get("IH_VERIFY_BASE_URL", "http://127.0.0.1:9111")
PASSWORD = os.environ.get("IH_VERIFY_USER_PASSWORD", "admin123")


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

    def json(self, method, path, body=None):
        st, loc, raw = self.call(method, path, body)
        try:
            return st, json.loads(raw) if raw else None
        except Exception:
            return st, {"raw": raw[:300]}


def login(username, password):
    """复刻前端登录链路：授权跳转 -> 密码认证 -> 完成第一步 -> 取码 -> 换码建管理端会话。"""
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
    st, r = c.json("POST", "/api/bff/v2.0/public/authenticate/password/authenticate",
                   {"traceId": trace, "credential": {"type": "password",
                    "values": {"username": username, "password": password}}})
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
    for k, p in paths.items():
        st, _ = c.json("GET", p)
        out[k] = st
    st, mine = c.json("GET", "/api/admin/v1/auth/my-permissions")
    data = (mine or {}).get("data") or {}
    out["myPerm"] = st
    out["ops"] = len(data.get("operations") or [])
    out["groups"] = [m.get("name") for m in (data.get("menus") or [])]
    return out


USERS = [("admin", "platform-admin"), ("hruser", "hr-admin"), ("audituser", "audit-admin"),
         ("pluginuser", "plugin-admin"), ("permuser", "permission-admin"),
         ("plainuser", "无角色（应被管理端准入拒绝）")]

# 测试用户主键（与 seed_test_users.sql 对应）与应分配的内置角色 code。
TEST_ASSIGNMENTS = [(200001, "hr-admin"), (200002, "audit-admin"),
                    (200003, "plugin-admin"), (200004, "permission-admin")]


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
    # 前置自举：先以系统管理员登录并给测试用户分配角色，否则分工用户会被准入拒绝。
    admin_client, msg = login("admin", PASSWORD)
    print("bootstrap admin login:", msg, "->", assign_roles(admin_client) if msg == "OK" else "")
    for username, label in USERS:
        if only and username != only:
            continue
        c, msg = login(username, PASSWORD)
        print(f"== {username} ({label}) login: {msg}")
        if msg != "OK":
            continue
        print("  ", json.dumps(matrix(c), ensure_ascii=False))
        if username in ("permuser", "admin"):
            stamp = username
            st, created = c.json("POST", "/api/admin/v1/permission-systems",
                                 {"code": f"verify-{stamp}", "name": f"验证系统-{stamp}"})
            cid = ((created or {}).get("data") or {}).get("id")
            print(f"   create-system->{st} id={cid}")
            st2, _ = c.json("POST", "/api/admin/v1/permission-systems/10001/roles",
                            {"code": f"builtin-role-{stamp}", "name": "内置角色测试"})
            print(f"   create-builtin-role->{st2}")
            if cid:
                st3, _ = c.json("POST", f"/api/admin/v1/permission-systems/{cid}/roles",
                                {"code": "member", "name": "成员"})
                print(f"   create-custom-role->{st3}")


if __name__ == "__main__":
    main()
