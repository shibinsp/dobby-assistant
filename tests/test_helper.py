import base64
import json
import socket
import struct
import sys
import threading
import time
from datetime import datetime, timedelta
from http.server import BaseHTTPRequestHandler, HTTPServer
from io import BytesIO
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).parents[1]))
import mac_review
from dobby_agent import tools, web
from dobby_agent.engine import MAX_STEPS, Engine
from dobby_agent import llm
from dobby_agent.llm import Nvidia, Ollama
from dobby_agent.service import Service
from dobby_agent.store import Store


def call(name, **args):
    return {"content": "", "tool_calls": [{"function": {"name": name, "arguments": args}}]}


class Script:
    def __init__(self, *replies):
        self.replies, self.seen, self.offered = list(replies), [], []

    def chat(self, messages, tools=None, schema=None, predict=0):
        self.seen.append(json.loads(json.dumps(messages)))
        self.offered.append([t["function"]["name"] for t in tools or []])
        reply = self.replies.pop(0) if len(self.replies) > 1 else self.replies[0]
        if isinstance(reply, Exception):
            raise reply
        return reply


@pytest.fixture
def make(tmp_path):
    def build(*replies, **options):
        engine = Engine(Store(tmp_path / "state"), Script(*replies), **options)
        return engine, engine.create_project("Demo", "Be brief")
    return build


def wait(engine, run, *states):
    for _ in range(500):
        view = engine.view(run)
        if view["status"] in states:
            return view
        time.sleep(0.01)
    raise AssertionError(view)


END = ("done", "failed", "waiting")


def test_read_tool_then_answer(make):
    engine, project = make(call("read_file", path="a.txt"), {"content": "It says hello [a.txt]"})
    engine.add_file(project, "a.txt", b"hello")
    view = wait(engine, engine.start(project, "Read it"), *END)
    assert (view["status"], view["steps"][0]["result"]) == ("done", "hello")
    assert "Be brief" in engine.model.seen[0][0]["content"]


def test_write_waits_for_approval_and_runs_once(make):
    engine, project = make(call("write_file", path="out.md", content="hi"), {"content": "Saved out.md"})
    run = engine.start(project, "Write")
    view = wait(engine, run, *END)
    assert view["status"] == "waiting" and engine.names(project) == []
    engine.decide(view["steps"][0]["id"], True)
    with pytest.raises(ValueError):
        engine.decide(view["steps"][0]["id"], True)
    assert wait(engine, run, "done", "failed")["status"] == "done"
    assert engine.names(project) == ["out.md"] == engine.view(run)["saved"]


def test_unsupported_claim_shows_nothing_saved(make):
    engine, project = make({"content": "I saved report.md"})
    assert wait(engine, engine.start(project, "Write"), *END)["saved"] == []


def test_model_replies_become_actions(monkeypatch):
    model, sent = Ollama(), []
    replies = iter(['{"tool":"list_files","arguments":{}}', '{"tool":"finish","answer":"Done"}', '{"answer":"Plain"}'])
    monkeypatch.setattr(model, "request", lambda messages, schema, predict: sent.append(messages) or next(replies))
    history = [{"role": "system", "content": "S"}]
    first = model.chat(history, tools=tools.SPECS)
    assert first["tool_calls"][0]["function"]["name"] == "list_files"
    history += [{"role": "assistant", **first}, {"role": "tool", "tool_name": "list_files", "content": "a.txt"}]
    assert model.chat(history, tools=tools.SPECS) == {"content": "Done"}
    assert sent[1][2]["content"].endswith("a.txt") and history[0]["content"] == "S"
    assert model.chat(history[:1]) == {"content": "Plain"}


def test_decline_changes_nothing(make):
    engine, project = make(call("write_file", path="out.md", content="hi"), {"content": "Understood"})
    run = engine.start(project, "Write")
    engine.decide(wait(engine, run, *END)["steps"][0]["id"], False)
    assert wait(engine, run, "done", "failed")["steps"][0]["status"] == "declined"
    assert engine.names(project) == []


def test_declined_tool_is_not_asked_again(make):
    engine, project = make(call("write_file", path="out.md", content="hi"))
    run = engine.start(project, "Write")
    engine.decide(wait(engine, run, *END)["steps"][0]["id"], False)
    view = wait(engine, run, "done", "failed")
    assert view["status"] == "failed" and len(view["steps"]) == 1 and engine.names(project) == []
    assert "write_file" not in engine.model.offered[-1]


def test_cancel_blocks_late_approval(make):
    engine, project = make(call("write_file", path="out.md", content="hi"))
    run = engine.start(project, "Write")
    step = wait(engine, run, *END)["steps"][0]["id"]
    engine.cancel(run)
    with pytest.raises(ValueError):
        engine.decide(step, True)
    assert engine.names(project) == []


def test_loop_is_bounded_and_model_failure_is_reported(make):
    engine, project = make(call("list_files"))
    view = wait(engine, engine.start(project, "Loop"), *END)
    assert view["status"] == "failed" and len(view["steps"]) == MAX_STEPS
    assert "list_files" in engine.model.offered[1] and "list_files" not in engine.model.offered[2]
    engine.model.replies = [ConnectionError("offline")]
    assert "offline" in wait(engine, engine.start(project, "Again"), *END)["answer"]


def test_restart_reports_interrupted_and_keeps_approval(tmp_path):
    store = Store(tmp_path)
    engine = Engine(store, Script(call("write_file", path="x.md", content="1"), {"content": "ok"}))
    project = engine.create_project("P")
    run = engine.start(project, "Write")
    step = wait(engine, run, *END)["steps"][0]["id"]
    store.db.execute("INSERT INTO runs VALUES('old',?,'g',NULL,'running','','[]',NULL,0,0)", (project,))
    engine.pool.shutdown()
    store.close()
    again = Engine(Store(tmp_path), Script({"content": "ok"}))
    assert again.view("old")["status"] == "interrupted"
    again.decide(step, True)
    assert wait(again, run, "done", "failed")["status"] == "done"


def test_audit_detects_edits(make):
    engine, _ = make({"content": "x"})
    assert engine.store.verify_audit()
    engine.store.db.execute("UPDATE audit SET detail='{}' WHERE seq=2")
    assert not engine.store.verify_audit()


@pytest.mark.parametrize("path", ["../x.md", "/etc/x.md", "a/../../x.md", "."])
def test_paths_stay_in_project(tmp_path, path):
    with pytest.raises(ValueError):
        tools.save(tmp_path, path, "x")


def test_symlink_escape_and_overwrite_blocked(tmp_path):
    folder = tmp_path / "p"
    folder.mkdir()
    (tmp_path / "secret.txt").write_text("s")
    (folder / "link.txt").symlink_to(tmp_path / "secret.txt")
    with pytest.raises(ValueError):
        tools.execute(folder, "read_file", {"path": "link.txt"})
    assert "link" not in tools.execute(folder, "list_files", {})
    tools.save(folder, "a.md", "1")
    with pytest.raises(ValueError):
        tools.save(folder, "a.md", "2")
    assert (folder / "a.md").read_text() == "1" and len(list(folder.iterdir())) == 2


def test_analysis_is_exact(tmp_path):
    (tmp_path / "s.csv").write_text("region,amount\nN,0.1\nN,0.2\nS,\"1,000\"\nS,bad\n")
    result = json.loads(tools.analyze(tmp_path, "s.csv", "region", "amount"))
    assert result["groups"] == {"S": "1000", "N": "0.3"} and result["rows_skipped"] == 1


def test_xlsx_analysis(tmp_path):
    from openpyxl import Workbook
    book = Workbook()
    for row in (["due", "paid"], [10, 4], [5, 5]):
        book.active.append(row)
    book.save(tmp_path / "b.xlsx")
    assert json.loads(tools.analyze(tmp_path, "b.xlsx"))["columns"]["due"]["total"] == "15"


def test_generated_pages_escape_content(tmp_path):
    tools.execute(tmp_path, "create_slides", {"path": "d.html", "title": "<script>x</script>", "slides": [{"heading": "A", "points": ["<b>"]}]})
    tools.execute(tmp_path, "create_website", {"path": "w.html", "title": "Site", "sections": [{"heading": "H", "text": "<img src=x>"}]})
    tools.execute(tmp_path, "create_chart", {"path": "c.svg", "title": "T", "bars": [{"label": "<a>", "value": 3}]})
    joined = "".join(p.read_text() for p in tmp_path.iterdir())
    assert "<script>" not in joined and "<img" not in joined and "&lt;a&gt;" in joined
    import xml.dom.minidom
    xml.dom.minidom.parse(str(tmp_path / "c.svg"))


def test_erp_lookup(tmp_path):
    (tmp_path / "brighterp.json").write_text(json.dumps({"as_of": "2026-12-22T10:00", "company": "C", "currency": "INR", "sales": "50",
        "customers": {"1": {"name": "Ravi", "amount": "7"}, "2": {"name": "Ravi Kumar", "amount": "9"}}}))
    assert "owes 7 INR" in tools.erp(tmp_path, "ravi")
    assert "owes 9" in tools.erp(tmp_path, "kumar")
    assert "No customer" in tools.erp(tmp_path, "zed")


def test_web_is_off_by_default_and_private_hosts_refused(make):
    engine, project = make({"content": "x"})
    wait(engine, engine.start(project, "hi"), *END)
    assert "web_fetch" not in engine.model.offered[0]
    with pytest.raises(ValueError, match="turned off"):
        tools.execute(".", "web_fetch", {"url": "https://example.com"})
    for url in ("http://127.0.0.1/", "http://[::1]/", "http://10.0.0.1/", "file:///etc/passwd", "http://u:p@example.com/"):
        with pytest.raises(ValueError):
            web.fetch(url)


def test_web_reader_on_local_server():
    class Page(BaseHTTPRequestHandler):
        def do_GET(self):
            self.send_response(200)
            self.send_header("Content-Type", "text/html")
            self.end_headers()
            self.wfile.write(b"<h1>Title</h1><script>bad()</script><p>Body</p>")

        def log_message(self, *a):
            pass
    with HTTPServer(("127.0.0.1", 0), Page) as server:
        threading.Thread(target=server.handle_request, daemon=True).start()
        assert web.fetch(f"http://localhost:{server.server_port}/", lambda h, p: "127.0.0.1") == "Title\nBody"


def test_daily_and_file_automations(make):
    engine, project = make({"content": "ok"})
    now = datetime(2026, 12, 22, 8, 0)
    engine.automate(project, "Brief", "daily", "09:00", now)
    assert engine.tick(now) == []
    assert len(engine.tick(now + timedelta(hours=1))) == 1
    assert engine.tick(now + timedelta(hours=2)) == []
    engine.automate(project, "Review", "file", "", now)
    engine.add_file(project, "n.txt", b"x")
    assert len(engine.tick(now + timedelta(hours=3))) == 1
    assert engine.tick(now + timedelta(hours=4)) == []
    with pytest.raises(ValueError):
        engine.automate(project, "x", "daily", "25:00")


def test_branch_keeps_original(make):
    engine, project = make({"content": "first"}, {"content": "second"})
    run = engine.start(project, "One")
    wait(engine, run, "done")
    other = engine.branch(run, "Two")
    assert wait(engine, other, "done")["answer"] == "second" and engine.view(run)["answer"] == "first"


def test_research_names_unreadable_files(make):
    engine, project = make({"content": "note"})
    engine.add_file(project, "a.txt", b"alpha")
    engine.add_file(project, "b.pdf", b"not a pdf")
    result = engine.research(project, "What?")
    assert result["files"] == ["a.txt", "b.pdf"] and "[b.pdf] Could not be read" in engine.model.seen[-1][1]["content"]


def test_minutes_merge_parts(make):
    engine, _ = make({"content": json.dumps({"summary": "S", "decisions": ["D", ", "],
                                               "actions": [{"task": "T", "owner": "", "due": ""}, {"task": " ", "owner": "", "due": ""}]})})
    result = engine.minutes("word " * 4000)
    assert len(result["actions"]) == 2 and result["decisions"] == ["D", "D"]


def test_service_rejects_bad_requests(make):
    engine, project = make({"content": "x"})
    service = Service(engine)
    ask = lambda **r: json.loads(service.handle(json.dumps(r)))
    assert not ask(op="nope")["ok"] and not ask(op="start")["ok"] and not ask(op="__class__")["ok"]
    assert not json.loads(service.handle(b"\xff"))["ok"]
    assert not ask(op="decide", step="x", approve="yes")["ok"]
    assert ask(op="add_file", project=project, name="a.txt", data=base64.b64encode(b"x").decode())["ok"]
    assert ask(op="read", project=project, path="a.txt")["result"] == "x"
    assert not ask(op="read", project=project, path="../../dobby.db")["ok"]
    assert ask(op="status")["result"]["audit_ok"]


def test_cloud_models_refused():
    with pytest.raises(ValueError):
        Ollama("glm-4.7:cloud")


def test_nvidia_client_errors_and_redirects(monkeypatch):
    seen, plan = [], []

    class Api(BaseHTTPRequestHandler):
        def do_POST(self):
            seen.append((self.path, self.headers["Authorization"], json.loads(self.rfile.read(int(self.headers["Content-Length"])))))
            code, body = plan.pop(0)
            self.send_response(code)
            if code == 302:
                self.send_header("Location", "/elsewhere")
            self.end_headers()
            self.wfile.write(json.dumps(body).encode())

        def log_message(self, *a):
            pass
    good = {"choices": [{"finish_reason": "stop", "message": {"content": '{"answer":"Hi"}'}}]}
    cut = {"choices": [{"finish_reason": "length", "message": {"content": '{"ans'}}]}
    monkeypatch.setattr(llm.time, "sleep", lambda s: None)
    with HTTPServer(("127.0.0.1", 0), Api) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        model = Nvidia("secret-key", timeout=5)
        model.url = f"http://127.0.0.1:{server.server_port}/v1"
        ask = [{"role": "user", "content": "x"}]
        plan[:] = [(503, {}), (200, good)]
        assert model.chat(ask) == {"content": "Hi"} and seen[-1][1] == "Bearer secret-key"
        for answers, words in (([(401, {})], "rejected"), ([(429, {})] * 3, "limit"), ([(302, {})], "302"), ([(200, cut)], "incomplete")):
            plan[:] = answers
            with pytest.raises(ValueError, match=words) as caught:
                model.chat(ask)
            assert "secret-key" not in str(caught.value)
        assert all(path == "/v1" for path, *_ in seen)
        server.shutdown()


def test_existing_protocol_and_agent_requests(make, monkeypatch):
    engine, _ = make({"content": "x"})
    monkeypatch.setattr(mac_review, "service", Service(engine))
    with mac_review.socketserver.ThreadingTCPServer(("127.0.0.1", 0), mac_review.Handler) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()

        def send(kind, data, token=mac_review.TOKEN):
            with socket.create_connection(server.server_address) as s:
                s.sendall(token.encode() + b"\n" + kind + b"\n" + struct.pack(">I", len(data)) + data)
                s.shutdown(socket.SHUT_WR)
                return b"".join(iter(lambda: s.recv(4096), b""))
        assert send(b"ping", b"") == b"Mac connected"
        assert json.loads(send(b"agent", b'{"op":"projects"}'))["result"][0]["name"] == "Demo"
        try:
            assert send(b"ping", b"", "wrong") == b""
        except ConnectionResetError:
            pass
        server.shutdown()


def test_existing_xlsx_review_still_finds_outstanding():
    from openpyxl import Workbook
    book, out = Workbook(), BytesIO()
    for row in (["due", "paid"], [10, 4]):
        book.active.append(row)
    book.save(out)
    assert "= 6" in mac_review.review("xlsx", out.getvalue())
