#!/usr/bin/env python3
"""Local STDIO probe: initialize, tools/list, optional tools/call."""
import json
import os
import subprocess
import sys
import threading

JAVA = sys.argv[1]
CLASSPATH = sys.argv[2]
CONFIG = sys.argv[3]
TOOL_CALL = json.loads(sys.argv[4]) if len(sys.argv) > 4 else None

env = dict(os.environ)
env["JIRA_PAT"] = "probe-pat-abc"
env["CONFLUENCE_PAT"] = "probe-pat-xyz"

proc = subprocess.Popen(
    [JAVA, "-cp", CLASSPATH, "com.company.fas.mcp.application.Application", "--config", CONFIG],
    stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, env=env, text=True, bufsize=1
)


def read_stderr():
    for line in proc.stderr:
        sys.stderr.write("STDERR| " + line)


threading.Thread(target=read_stderr, daemon=True).start()


def send(payload):
    proc.stdin.write(json.dumps(payload) + "\n")
    proc.stdin.flush()


def recv():
    line = proc.stdout.readline()
    if not line:
        raise RuntimeError("server closed stdout")
    return json.loads(line)


send({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {
    "protocolVersion": "2024-11-05", "capabilities": {},
    "clientInfo": {"name": "probe", "version": "1.0"}}})
init = recv()
print("INIT OK:", init["result"]["serverInfo"], "tools:", list(init["result"]["capabilities"].get("tools", {}).keys()))

send({"jsonrpc": "2.0", "method": "notifications/initialized"})
send({"jsonrpc": "2.0", "id": 2, "method": "tools/list"})
tools = recv()
names = [tool["name"] for tool in tools["result"]["tools"]]
print("TOOLS:", names)

if TOOL_CALL:
    send({"jsonrpc": "2.0", "id": 3, "method": "tools/call", "params": TOOL_CALL})
    result = recv()
    print("CALL RESULT:")
    print(json.dumps(result, ensure_ascii=False, indent=2))

proc.stdin.close()
proc.wait(timeout=15)
print("EXIT CODE:", proc.returncode)
