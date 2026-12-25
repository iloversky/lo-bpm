# -*- coding: utf-8 -*-
"""lo-bpm 全流程验证用的外部系统 mock 服务。

监听 127.0.0.1:18080，模拟四类外部依赖：
1. 远程身份（RemoteIdentityProvider 契约）：POST /bpm/identity/{user,roleUsers,leader,roleGroupUsers,nodeApprover}
   返回 {"state":"S","data":[{"userId":"..","userName":".."}]}
2. 人员组织接口目录（接口配置页“测试”按钮）：GET /users/{id}、/orgs/{id}/tree、/users/{id}/leaders、
   /orgs/{id}/leaders、/roles/{id}/users，返回 {"code":0,"data":...}
3. 统一待办：POST /todo/push、POST /todo/complete
4. Webhook：POST /webhook（打印签名头，返回 {"code":0}）

额外提供 GET /__logs 查看收到的请求，GET /__health 健康检查。
"""
import json
import os
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse

LOG_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "mock-requests.log")
RECORDS = []

USERS = {
    "ZHANGSAN": {"userId": "ZHANGSAN", "userName": "张三", "deptId": "D10", "deptName": "研发部",
                 "email": "zhangsan@demo.local", "mobile": "13800000001"},
    "TESTLEADER": {"userId": "TESTLEADER", "userName": "测试部门领导", "deptId": "D10", "deptName": "研发部",
                   "email": "leader@demo.local", "mobile": "13800000002"},
    "WANGWU": {"userId": "WANGWU", "userName": "王五", "deptId": "D20", "deptName": "人力资源部",
               "email": "wangwu@demo.local", "mobile": "13800000003"},
    "LISI": {"userId": "LISI", "userName": "李四", "deptId": "D10", "deptName": "研发部",
             "email": "lisi@demo.local", "mobile": "13800000004"},
    "ADMIN": {"userId": "ADMIN", "userName": "系统管理员", "deptId": "D01", "deptName": "信息中心",
              "email": "admin@demo.local", "mobile": "13800000000"},
}

ROLE_USERS = {
    "MANAGER": ["TESTLEADER"],
    "DEPT_LEADER": ["TESTLEADER"],
    "HRBP": ["WANGWU"],
    "HR": ["WANGWU"],
    "ADMIN": ["ADMIN"],
}

LEADERS = {
    "ZHANGSAN": [{"userId": "TESTLEADER", "userName": "测试部门领导", "level": 1}],
    "LISI": [{"userId": "TESTLEADER", "userName": "测试部门领导", "level": 1}],
    "TESTLEADER": [{"userId": "ADMIN", "userName": "系统管理员", "level": 1}],
    "WANGWU": [{"userId": "ADMIN", "userName": "系统管理员", "level": 1}],
}

ORG_TREE = [
    {"orgId": "D10", "orgName": "研发部", "parentId": "D00",
     "children": [{"orgId": "D11", "orgName": "研发一组", "parentId": "D10", "children": []}]},
    {"orgId": "D20", "orgName": "人力资源部", "parentId": "D00", "children": []},
]

ORG_LEADERS = {
    "D10": [{"orgId": "D10", "leaderId": "TESTLEADER", "leaderName": "测试部门领导"}],
    "D20": [{"orgId": "D20", "leaderId": "WANGWU", "leaderName": "王五"}],
}


def log(rec):
    rec["ts"] = time.strftime("%Y-%m-%d %H:%M:%S")
    RECORDS.append(rec)
    if len(RECORDS) > 500:
        del RECORDS[0:100]
    with open(LOG_FILE, "a", encoding="utf-8") as f:
        f.write(json.dumps(rec, ensure_ascii=False) + "\n")


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def _send(self, obj, code=200):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _read_chunked(self):
        chunks = []
        while True:
            line = self.rfile.readline().strip()
            if not line:
                continue
            try:
                size = int(line.split(b";")[0], 16)
            except Exception:
                break
            if size == 0:
                self.rfile.readline()
                break
            chunks.append(self.rfile.read(size))
            self.rfile.read(2)
        return b"".join(chunks)

    def _body(self):
        if (self.headers.get("Transfer-Encoding") or "").lower().find("chunked") >= 0:
            raw = self._read_chunked()
            if not raw:
                return {}
            try:
                return json.loads(raw.decode("utf-8"))
            except Exception:
                return {"_raw": raw.decode("utf-8", "ignore")}
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return {}
        raw = self.rfile.read(length)
        try:
            return json.loads(raw.decode("utf-8"))
        except Exception:
            return {"_raw": raw.decode("utf-8", "ignore")}

    def _handle(self, method):
        path = urlparse(self.path).path
        body = self._body() if method == "POST" else {}
        headers = {k: v for k, v in self.headers.items()}
        log({"method": method, "path": path, "body": body, "headers": headers})

        if path == "/__health":
            return self._send({"status": "UP", "records": len(RECORDS)})
        if path == "/__logs":
            return self._send({"total": len(RECORDS), "records": RECORDS[-50:]})

        # 1) 远程身份契约
        if path == "/bpm/identity/user":
            uid = body.get("userId")
            u = USERS.get(uid)
            return self._send({"state": "S", "data": [u] if u else []})
        if path == "/bpm/identity/roleUsers":
            role = (body.get("roleCode") or "").upper()
            users = [USERS[u] for u in ROLE_USERS.get(role, []) if u in USERS]
            return self._send({"state": "S", "data": users})
        if path == "/bpm/identity/leader":
            uid = body.get("userId")
            return self._send({"state": "S", "data": LEADERS.get(uid, [])})
        if path == "/bpm/identity/roleGroupUsers":
            return self._send({"state": "S", "data": [USERS["TESTLEADER"]]})
        if path == "/bpm/identity/nodeApprover":
            return self._send({"state": "S", "data": [USERS["TESTLEADER"]]})

        # 2) 人员组织接口目录（接口配置页测试按钮）
        if path.startswith("/users/") and path.endswith("/leaders"):
            uid = path.split("/")[2]
            return self._send({"code": 0, "data": LEADERS.get(uid, [])})
        if path.startswith("/users/"):
            uid = path.split("/")[2]
            u = USERS.get(uid)
            if not u:
                u = {"userId": uid, "userName": uid, "email": uid.lower() + "@demo.local"}
            return self._send({"code": 0, "data": u})
        if path.startswith("/orgs/") and path.endswith("/tree"):
            return self._send({"code": 0, "data": ORG_TREE})
        if path.startswith("/orgs/") and path.endswith("/leaders"):
            oid = path.split("/")[2]
            return self._send({"code": 0, "data": ORG_LEADERS.get(oid, [])})
        if path.startswith("/roles/") and path.endswith("/users"):
            role = path.split("/")[2].upper()
            return self._send({"code": 0, "data": [USERS[u] for u in ROLE_USERS.get(role, []) if u in USERS]})

        # 3) 统一待办
        if path in ("/todo/push", "/todo/complete"):
            return self._send({"code": 0, "message": "ok", "received": path})

        # 4) Webhook
        if path == "/webhook":
            return self._send({"code": 0, "message": "ok"})

        return self._send({"code": 404, "message": "not found: " + path}, 404)

    def do_GET(self):
        self._handle("GET")

    def do_POST(self):
        self._handle("POST")

    def log_message(self, fmt, *args):
        sys.stderr.write("%s %s\n" % (time.strftime("%H:%M:%S"), fmt % args))


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 18080
    server = ThreadingHTTPServer(("127.0.0.1", port), Handler)
    print("mock external server listening on http://127.0.0.1:%d" % port)
    server.serve_forever()