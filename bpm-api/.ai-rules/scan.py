#!/usr/bin/env python3
"""
alibaba-java-review 启发式预扫描脚本

用法:
    python3 scan.py <文件或目录> [<文件或目录> ...]

输出: JSON 数组，每项包含 file, line, rule, severity, message。
注意: 本脚本只是启发式粗筛（正则匹配），存在误报/漏报，
     结果必须由审查者结合源码人工确认后方可写入审查报告。
"""

import json
import re
import sys
from pathlib import Path

# (规则编号, 级别, 说明, 编译后的正则)
PATTERNS = [
    ("LOG-10", "强制", "禁止使用 System.out.println 输出日志",
     re.compile(r"\bSystem\s*\.\s*out\s*\.\s*print|System\s*\.\s*err\s*\.\s*print")),
    ("LOG-10", "强制", "禁止使用 e.printStackTrace() 输出异常",
     re.compile(r"\.printStackTrace\s*\(\s*\)")),
    ("CONCURRENT-2", "强制", "禁止显式 new Thread 创建线程，应使用线程池",
     re.compile(r"new\s+Thread\s*\(")),
    ("CONCURRENT-3", "强制", "禁止使用 Executors 创建线程池，应使用 ThreadPoolExecutor",
     re.compile(r"Executors\s*\.\s*(newFixedThreadPool|newSingleThreadExecutor|newCachedThreadPool|newScheduledThreadPool|newWorkStealingPool)")),
    ("CONCURRENT-4", "强制", "static SimpleDateFormat 线程不安全，应使用 DateTimeFormatter",
     re.compile(r"(static|static\s+final)\s+SimpleDateFormat")),
    ("OOP-7", "强制", "包装类型（Integer/Long 等）建议使用 equals 而非 == 比较（疑似）",
     re.compile(r"\b(?:Integer|Long|Double|Float|Short|Byte)\s+\w+\s*(?:==|!=)\s*(?!\s*null)")),
    ("OOP-6", "强制", "疑似变量在前的 equals 调用，建议常量在前避免 NPE（疑似）",
     re.compile(r"(?<!\")\b\w+\s*\.\s*equals\s*\(\s*\"")),
    ("CONST-1", "强制", "疑似魔法值：if/循环条件中直接比较数字字面量（人工确认）",
     re.compile(r"if\s*\(\s*\w+\s*(==|!=|>|<|>=|<=)\s*\d{2,}\s*\)")),
    ("EXCEPT-6", "强制", "禁止在 finally 块中使用 return",
     re.compile(r"finally\s*\{[^{}]*\breturn\b", re.S)),
    ("EXCEPT-14", "推荐", "建议使用 try-with-resources 关闭资源（疑似 new 流对象）",
     re.compile(r"new\s+(FileInputStream|FileOutputStream|BufferedReader|BufferedWriter|InputStreamReader)")),
    ("EXCEPT-1", "推荐", "疑似捕获 RuntimeException（NPE/IOOBE 等）应预先判空规避（人工确认）",
     re.compile(r"catch\s*\(\s*(NullPointerException|IndexOutOfBoundsException|ClassCastException)\b")),
    ("EXCEPT-11", "推荐", "避免直接抛出 Exception/Throwable，应使用业务自定义异常",
     re.compile(r"throw\s+new\s+(Exception|Throwable)\s*\(")),
    ("LOG-1", "强制", "疑似直接使用日志实现（LoggerFactory 之外的 Logger 获取方式），应使用 SLF4J 门面",
     re.compile(r"Logger\s*\.\s*getLogger\s*\(|LogManager\s*\.\s*getLogger")),
    ("SEC-1", "强制", "疑似字符串拼接构造 SQL，存在 SQL 注入风险",
     re.compile(r"\"(SELECT|INSERT|UPDATE|DELETE|select|insert|update|delete)[^\"]*\"?\s*\+\s*\w+|\"\s*\+\s*\w+\s*\+\s*\".*(WHERE|where)")),
    ("CONCURRENT-5", "推荐", "疑似 ThreadLocal 使用，需确保在使用后调用 remove()",
     re.compile(r"new\s+ThreadLocal\s*<")),
    ("MYSQL-14", "推荐", "建议使用 count(*) 统计行数，而非 count(列名)/count(常量)（人工确认）",
     re.compile(r"count\s*\(\s*\w+\s*\)|count\s*\(\s*[1-9]")),
    ("NAMING-12", "强制", "POJO 布尔属性疑似 is 前缀，RPC 序列化可能出问题（人工确认）",
     re.compile(r"private\s+(?:static\s+)?boolean\s+is[A-Z]\w*")),
    ("CTRL-1", "推荐", "switch 块疑似缺少 default 分支（人工确认）",
     re.compile(r"\bswitch\s*\(")),
    ("LOG-3", "推荐", "疑似日志字符串拼接，应使用 {} 占位符（人工确认）",
     re.compile(r"(log|LOG|LOGGER|logger)\s*\.\s*(debug|info|warn|error)\s*\([^)]*\"\s*\+\s*\w+")),
    ("SEC-6", "强制", "疑似硬编码密码/凭证，禁止在代码中明文存储",
     re.compile(r"(password|passwd|secret|accessKey|secretKey|token)\s*=\s*\"[^\"{}]{3,}\"", re.I)),
]


def scan_file(path: Path):
    findings = []
    try:
        text = path.read_text(encoding="utf-8", errors="replace")
    except OSError as e:
        print(f"无法读取 {path}: {e}", file=sys.stderr)
        return findings
    for idx, line in enumerate(text.splitlines(), start=1):
        # 跳过纯注释行
        stripped = line.strip()
        if stripped.startswith("*") or stripped.startswith("//"):
            continue
        for rule, severity, msg, pattern in PATTERNS:
            if pattern.search(line):
                findings.append({
                    "file": str(path),
                    "line": idx,
                    "rule": rule,
                    "severity": severity,
                    "message": msg,
                })
    return findings


def collect_targets(paths):
    for p in paths:
        path = Path(p)
        if path.is_file() and path.suffix == ".java":
            yield path
        elif path.is_dir():
            for sub in path.rglob("*.java"):
                # 排除构建产物
                parts = set(sub.parts)
                if not parts & {"target", "build", "generated"}:
                    yield sub


def main():
    if len(sys.argv) < 2:
        print("用法: python3 scan.py <文件或目录> [...]", file=sys.stderr)
        sys.exit(1)
    findings = []
    for f in collect_targets(sys.argv[1:]):
        findings.extend(scan_file(f))
    findings.sort(key=lambda x: (x["severity"] != "强制", x["file"], x["line"]))
    print(json.dumps(findings, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
