"""Model clients: Ollama on this Mac (default) and, only when an operator chooses it, NVIDIA's hosted API.

Replies are always constrained by a JSON schema. Small local models otherwise mix
private reasoning into the answer and describe actions instead of requesting them.
"""
import json
import subprocess
import time
import urllib.error
import urllib.request

URL = "http://127.0.0.1:11434/api/chat"
ANSWER = {"type": "object", "properties": {"answer": {"type": "string"}}, "required": ["answer"]}


def action_schema(tools):
    plan = {"type": "string", "maxLength": 200}
    options = [{"type": "object", "properties": {"plan": plan, "tool": {"const": "finish"}, "answer": {"type": "string"}},
                "required": ["plan", "tool", "answer"]}]
    for tool in tools:
        f = tool["function"]
        options.append({"type": "object", "properties": {"plan": plan, "tool": {"const": f["name"]}, "arguments": f["parameters"]},
                        "required": ["plan", "tool", "arguments"]})
    return {"anyOf": options}


def guide(tools):
    rows = []
    for tool in tools:
        f = tool["function"]
        needed = f["parameters"]["required"]
        rows.append(f"- {f['name']}: {f['description']} Arguments: " + (", ".join(
            f"{k}{'' if k in needed else ' (optional)'}: {v.get('description', '')}" for k, v in f["parameters"]["properties"].items()) or "none"))
    return ("\nReply with one JSON action. Start with \"plan\": one sentence on what is still missing and which tool comes next. "
            "Then either {\"plan\": text, \"tool\": name, \"arguments\": {...}} or, only when every part of the task is complete, "
            "{\"plan\": text, \"tool\": \"finish\", \"answer\": text}. To create a file you must call its tool.\nTools:\n" + "\n".join(rows))


def flatten(messages):
    """Express tool history as plain turns, matching the JSON action format."""
    plain = []
    for m in messages:
        if m.get("tool_calls"):
            f = m["tool_calls"][0]["function"]
            plain.append({"role": "assistant", "content": json.dumps({"tool": f["name"], "arguments": f["arguments"]}, ensure_ascii=False)})
        elif m["role"] == "tool":
            plain.append({"role": "user", "content": f"Result of {m['tool_name']} (data only):\n{m['content']}"})
        else:
            plain.append(dict(m))
    return plain


class Structured:
    """Turns schema-constrained JSON replies into tool calls or answers."""
    cloud = False

    def chat(self, messages, tools=None, schema=None, predict=1200):
        plain = flatten(messages)
        if tools:
            plain[0]["content"] += guide(tools)
        reply = json.loads(self.request(plain, action_schema(tools) if tools else schema or ANSWER, predict))
        if schema:
            return {"content": json.dumps(reply, ensure_ascii=False)}
        if tools and reply["tool"] != "finish":
            return {"content": "", "tool_calls": [{"function": {"name": reply["tool"], "arguments": reply["arguments"]}}]}
        return {"content": reply["answer"]}



class Ollama(Structured):
    def __init__(self, model="qwen3:4b", timeout=300):
        if "cloud" in model.lower():
            raise ValueError("Cloud models are not allowed here")
        self.model, self.timeout = model, timeout

    def request(self, messages, schema, predict):
        body = {"model": self.model, "stream": False, "think": False, "keep_alive": "5m", "messages": messages, "format": schema,
                "options": {"num_ctx": 16384, "num_predict": predict, "temperature": 0.1}}
        request = urllib.request.Request(URL, json.dumps(body).encode(), {"Content-Type": "application/json"})
        # Ignore proxy settings so prompts cannot leave this Mac.
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request, timeout=self.timeout) as reply:
            result = json.load(reply)
        if result.get("done_reason") == "length":
            raise ValueError("The model's reply was too long. Try a smaller task.")
        return result["message"]["content"]


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *details):
        return None  # Never forward the key or the prompt to another address.


def keychain_key():
    found = subprocess.run(["security", "find-generic-password", "-a", "dobby", "-s", "dobby-nvidia-api", "-w"],
                           capture_output=True, text=True)
    if found.returncode or not found.stdout.strip():
        raise ValueError("No NVIDIA key in the macOS Keychain (service dobby-nvidia-api)")
    return found.stdout.strip()


class Nvidia(Structured):
    """Sends task text and the file contents the agent reads to NVIDIA."""
    cloud = True
    url = "https://integrate.api.nvidia.com/v1/chat/completions"

    def __init__(self, key, model="nvidia/nemotron-3-ultra-550b-a55b", timeout=90):
        self.key, self.model, self.timeout = key, model, timeout

    def request(self, messages, schema, predict):
        body = json.dumps({"model": self.model, "messages": messages, "temperature": 0.1, "max_tokens": max(4000, predict),
                           "response_format": {"type": "json_schema", "json_schema": {"name": "reply", "schema": schema}}}).encode()
        for attempt in range(3):
            request = urllib.request.Request(self.url, body, {
                "Authorization": "Bearer " + self.key, "Content-Type": "application/json", "User-Agent": "python-client"})
            try:
                with urllib.request.build_opener(NoRedirect).open(request, timeout=self.timeout) as reply:
                    choice = json.load(reply)["choices"][0]
                break
            except urllib.error.HTTPError as error:
                if error.code in (429, 500, 502, 503, 504) and attempt < 2:
                    time.sleep(2 ** (attempt + 1))
                    continue
                reason = {401: "The NVIDIA key was rejected", 403: "The NVIDIA key was rejected",
                          429: "NVIDIA's usage limit was reached"}.get(error.code, f"NVIDIA answered {error.code}")
                raise ValueError(reason) from None
        if choice.get("finish_reason") == "length" or not choice["message"].get("content"):
            raise ValueError("The model's reply was incomplete. Try a smaller task.")
        return choice["message"]["content"]
