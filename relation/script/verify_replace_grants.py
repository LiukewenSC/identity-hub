# -*- coding: utf-8 -*-
"""菜单授权链路验收：平台管理员批量替换角色授权后预览即时变化，且平台角色授权受保护。

前置与启动方式同 verify_roles.py（同目录 README.md）。在仓库根目录执行：
    python relation/script/verify_replace_grants.py
    # admin 已改密时：IH_VERIFY_ADMIN_PASSWORD=<新口令> python relation/script/verify_replace_grants.py

警告：脚本硬编码全新种子库的角色/功能/用户 ID（系统 10001、审计角色 10003、功能 10010、用户 200002），
且会先清空审计角色授权再恢复（恢复已放入 finally）。仅限对全新种子库指向的应用执行，
禁止指向已投入使用的库。
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.stdout.reconfigure(encoding="utf-8")

from verify_roles import ADMIN_PASSWORD, assign_roles, login  # noqa: E402


def main():
    c, msg = login("admin", ADMIN_PASSWORD)
    print("login:", msg)
    if msg != "OK":
        return
    print("bootstrap assignments:", assign_roles(c))

    def preview_ops(uid):
        st, r = c.json("GET", f"/api/admin/v1/permission-systems/10001/preview/users/{uid}")
        ops = [o.get("functionCode") + "." + o.get("operationCode")
               for o in ((r or {}).get("data") or {}).get("operations") or []]
        return st, ops

    print("before:", preview_ops(200002))
    st, _ = c.json("PUT", "/api/admin/v1/permission-systems/10001/roles/10003/grants", {"grants": []})
    print("clear audit grants ->", st)
    try:
        print("after clear:", preview_ops(200002))
    finally:
        # 无论中间预览是否异常都恢复种子授权，避免中断后审计角色被留下无授权状态。
        st, _ = c.json("PUT", "/api/admin/v1/permission-systems/10001/roles/10003/grants",
                       {"grants": [{"functionId": "10010", "operationCode": "read"}]})
        print("restore audit.read ->", st)
    print("after restore:", preview_ops(200002))
    st, r = c.json("PUT", "/api/admin/v1/permission-systems/10001/roles/10001/grants", {"grants": []})
    print("replace platform grants ->", st, (r or {}).get("code"))


if __name__ == "__main__":
    main()
