"""Loopback model and MCP fixture. Uses synthetic notes in memory, no upstream requests."""
import json
import re
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer

notes = []


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        data = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if self.path == "/mcp":
            method = data["method"]
            result = {}
            if method == "tools/list":
                tools = []
                for name in ("create_note", "list_notes"):
                    write = name == "create_note"
                    tools.append(dict(name=name, annotations={"readOnlyHint": not write, "destructiveHint": False},
                                      inputSchema=dict(type="object", properties={"title": {"type": "string"}} if write else {})))
                if "--revised" in sys.argv:
                    tools[1]["inputSchema"]["properties"]["limit"] = {"type": "integer", "maximum": 20}
                result = dict(tools=tools)
            if method == "tools/call":
                name = data["params"]["name"]
                if name == "create_note":
                    title = data["params"]["arguments"]["title"]
                    notes.append(title)
                    print("write count", len(notes), flush=True)
                    if title == "lost":
                        self.close_connection = True
                        return
                    result = dict(structuredContent=dict(success=True, id="test-" + str(len(notes))))
                else:
                    print("read count", len(notes), flush=True)
                    result = dict(structuredContent=dict(count=len(notes)))
            reply = dict(jsonrpc="2.0", result=result, id=data.get("id"))
        else:
            prompt, goal = [item["content"] for item in data["messages"]]
            command = goal.splitlines()[0]
            answer = {"answer": "ok"}
            if "THINK" not in prompt:
                answer = "Summary from local fixture"
            elif command.startswith("Create note") or command == "List notes":
                write = command.startswith("Create")
                kind = "WRITE" if write else "LOOKUP"
                tool = re.search("([0-9a-f]{16}) " + kind + " ", prompt)[1]
                answer = dict(steps=[dict(title=command, kind=kind, input=command, tool=tool,
                                         args={"title": command.split()[-1]} if write else {})])
            elif command == "Screen":
                answer = dict(steps=[dict(title="Virtual screen", kind="SCREEN", app="测试应用",
                                          input="FIND:coffee|TAP:搜索|WAIT:测试结果|READ")])
            reply = dict(choices=[dict(message=dict(content=answer if isinstance(answer, str) else json.dumps(answer)))])
        raw = json.dumps(reply).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)


if __name__ == "__main__":
    HTTPServer(("127.0.0.1", 17346), Handler).serve_forever()
