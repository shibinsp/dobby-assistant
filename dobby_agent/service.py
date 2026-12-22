"""JSON operations offered to the phone. Unknown operations and fields are rejected."""
import base64
import inspect
import json

from . import tools


class Service:
    def __init__(self, engine):
        self.engine, self.store = engine, engine.store

    def handle(self, raw):
        try:
            request = json.loads(raw)
            method = getattr(self, "op_" + str(request.pop("op", "")), None)
            if method is None:
                raise ValueError("Unknown request")
            inspect.signature(method).bind(**request)
            return json.dumps({"ok": True, "result": method(**request)}, ensure_ascii=False)
        except TypeError:
            return json.dumps({"ok": False, "error": "The request is missing or has unexpected details"})
        except Exception as error:
            return json.dumps({"ok": False, "error": str(error)[:400] or type(error).__name__}, ensure_ascii=False)

    def op_status(self):
        return {"model": getattr(self.engine.model, "model", "test"), "cloud": getattr(self.engine.model, "cloud", False),
                "network": self.engine.network, "audit_ok": self.store.verify_audit(),
                "waiting": self.store.one("SELECT COUNT(*) n FROM runs WHERE status='waiting'")["n"]}

    def op_projects(self):
        return self.store.rows("SELECT * FROM projects ORDER BY created DESC")

    def op_create_project(self, name, instructions=""):
        return self.engine.create_project(name, instructions)

    def op_add_file(self, project, name, data):
        return self.engine.add_file(project, name, base64.b64decode(data, validate=True))

    def op_files(self, project):
        return self.engine.names(project)

    def op_read(self, project, path):
        target = tools.locate(self.store.files(project), path)
        if tools.suffix(path) not in tools.WRITABLE:
            raise ValueError("Open this file on your Mac")
        if target.stat().st_size > 2 * 1024 * 1024:
            raise ValueError("This file is too large to show here")
        return target.read_text("utf-8")

    def op_skills(self):
        return self.store.rows("SELECT * FROM skills ORDER BY name")

    def op_save_skill(self, name, instructions):
        self.engine.save_skill(name, instructions)
        return "Saved"

    def op_start(self, project, goal, skill=None):
        return self.engine.start(project, goal, skill)

    def op_branch(self, run, goal):
        return self.engine.branch(run, goal)

    def op_runs(self):
        return self.store.rows("SELECT id,project,goal,status,updated FROM runs ORDER BY created DESC LIMIT 50")

    def op_run(self, run):
        return self.engine.view(run)

    def op_decide(self, step, approve):
        if approve is not True and approve is not False:
            raise ValueError("Answer true or false")
        self.engine.decide(step, approve)
        return "Approved" if approve else "Declined"

    def op_cancel(self, run):
        self.engine.cancel(run)
        return "Cancelled"

    def op_research(self, project, question):
        return self.engine.research(project, question)

    def op_minutes(self, transcript):
        return self.engine.minutes(transcript)

    def op_automations(self):
        return self.store.rows("SELECT id,project,goal,kind,spec,enabled,next FROM automations")

    def op_automate(self, project, goal, kind, spec=""):
        return self.engine.automate(project, goal, kind, spec)

    def op_stop_automation(self, automation):
        self.store.one("SELECT id FROM automations WHERE id=?", automation)
        with self.store.change("automation.stopped", {"automation": automation}) as db:
            db.execute("UPDATE automations SET enabled=0 WHERE id=?", (automation,))
        return "Stopped"

    def op_audit(self):
        return self.store.rows("SELECT at,event,detail FROM audit ORDER BY seq DESC LIMIT 100")
