"""The complete set of actions the agent may take. There is deliberately no shell tool."""
import html
import json
import math
import os
import statistics
import tempfile
from decimal import Decimal
from pathlib import Path

from . import documents, web


def spec(name, description, required, **properties):
    kinds = {k: v if isinstance(v, dict) else {"type": "string", "description": v} for k, v in properties.items()}
    return {"type": "function", "function": {"name": name, "description": description, "parameters": {
        "type": "object", "properties": kinds, "required": required}}}


ROWS = {"type": "array", "items": {"type": "object"}}
SPECS = [
    spec("list_files", "List the files in this project.", []),
    spec("read_file", "Read a project file as text.", ["path"], path="File path from list_files"),
    spec("search_files", "Find lines containing a phrase in all project files.", ["phrase"], phrase="Text to find"),
    spec("analyze_table", "Exact totals and statistics for a CSV or XLSX file, optionally grouped.", ["path"],
         path="File path", group_by="Optional column to group by", value="Optional numeric column to total per group"),
    spec("erp_lookup", "Read today's sales or a customer balance from the imported BrightERP snapshot.", ["query"],
         query="'sales' or a customer name"),
    spec("write_file", "Save a new text file (txt, md, csv, json, html). Needs user approval.", ["path", "content"],
         path="New file path", content="Full content"),
    spec("create_chart", "Save a bar chart as SVG. Needs user approval.", ["path", "title", "bars"],
         path="Path ending in .svg", title="Chart title",
         bars={**ROWS, "description": "List of {label, value}"}),
    spec("create_slides", "Save a slide deck as one HTML file. Needs user approval.", ["path", "title", "slides"],
         path="Path ending in .html", title="Deck title",
         slides={**ROWS, "description": "List of {heading, points}"}),
    spec("create_website", "Save a one-page website as HTML. Needs user approval.", ["path", "title", "sections"],
         path="Path ending in .html", title="Site title",
         sections={**ROWS, "description": "List of {heading, text}"}),
    spec("web_fetch", "Read one public web page. Sends the address to that site. Needs user approval.", ["url"], url="Full address"),
]
APPROVAL = {"write_file", "create_chart", "create_slides", "create_website", "web_fetch"}
WRITABLE = {"txt", "md", "csv", "json", "html", "svg"}
STYLE = ("body{font:18px/1.6 system-ui;margin:0;color:#1f2321;background:#faf9f6}"
         "section{max-width:860px;margin:auto;padding:56px 32px}h1,h2{line-height:1.2}li{margin:.5em 0}")
CSP = "<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; style-src 'unsafe-inline'\">"


def suffix(path):
    return Path(path).suffix[1:].lower()


def locate(folder, path):
    folder = Path(folder).resolve()
    target = (folder / str(path)).resolve()
    if target == folder or not target.is_relative_to(folder):
        raise ValueError("Path is outside the project")
    return target


def listing(folder):
    folder = Path(folder).resolve()
    return [p for p in sorted(folder.rglob("*")) if p.is_file() and p.resolve().is_relative_to(folder)][:500]


def save(folder, path, content, kinds=WRITABLE):
    target = locate(folder, path)
    if suffix(path) not in kinds:
        raise ValueError("Use one of these file types: " + ", ".join(sorted(kinds)))
    if len(content.encode()) > 2 * 1024 * 1024:
        raise ValueError("Content is over 2 MB")
    target.parent.mkdir(parents=True, exist_ok=True)
    handle, temporary = tempfile.mkstemp(dir=target.parent)
    try:
        with os.fdopen(handle, "w", encoding="utf-8") as out:
            out.write(content)
        os.link(temporary, target)  # Fails if the file exists, so nothing is overwritten.
    except FileExistsError:
        raise ValueError("That file already exists. Choose a new name.") from None
    finally:
        os.unlink(temporary)
    return "Saved " + target.relative_to(Path(folder).resolve()).as_posix()


def number(value):
    if isinstance(value, bool) or value is None:
        return None
    try:
        parsed = Decimal(str(value).replace(",", "").strip())
        return parsed if parsed.is_finite() else None
    except ArithmeticError:
        return None


def analyze(folder, path, group_by=None, value=None):
    rows, cut = documents.table(suffix(path), locate(folder, path).read_bytes())
    if len(rows) < 2:
        raise ValueError("The table has no data rows")
    head = [str(c or "").strip() for c in rows[0]]
    rows = [r + [None] * (len(head) - len(r)) for r in rows[1:]]
    result = {"rows": len(rows), "partial": cut, "columns": {}}
    for i, name in enumerate(head):
        filled = [r[i] for r in rows if r[i] not in (None, "")]
        numbers = [n for n in map(number, filled) if n is not None]
        if filled and len(numbers) == len(filled):
            result["columns"][name] = {"total": str(sum(numbers)), "min": str(min(numbers)), "max": str(max(numbers)),
                                       "mean": round(statistics.fmean(numbers), 4), "missing": len(rows) - len(filled)}
        else:
            result["columns"][name] = {"distinct": len(set(map(str, filled))), "missing": len(rows) - len(filled),
                                       "non_numeric": len(filled) - len(numbers)}
    if group_by or value:
        lower = [h.lower() for h in head]
        if str(group_by).lower() not in lower or str(value).lower() not in lower:
            raise ValueError("Columns are: " + ", ".join(head))
        g, v = lower.index(group_by.lower()), lower.index(value.lower())
        groups, skipped = {}, 0
        for r in rows:
            n = number(r[v])
            if n is None:
                skipped += 1
            else:
                groups[str(r[g])] = groups.get(str(r[g]), Decimal(0)) + n
        ranked = sorted(groups.items(), key=lambda p: -p[1])
        result["groups"] = {k: str(n) for k, n in ranked[:50]}
        result["groups_omitted"], result["rows_skipped"] = max(0, len(ranked) - 50), skipped
    return json.dumps(result, ensure_ascii=False)


def erp(folder, query):
    data = json.loads(locate(folder, "brighterp.json").read_text("utf-8"))
    stamp = f"As of {data['as_of']}, {data['company']}: "
    if query.strip().lower() in ("sales", "today's sales"):
        return stamp + f"sales {data['sales']} {data['currency']}"
    wanted = query.strip().lower()
    names = [r for r in data["customers"].values() if wanted and wanted in r["name"].lower()]
    exact = [r for r in names if r["name"].lower() == wanted]
    if len(exact or names) != 1:
        return "Several customers match: " + ", ".join(r["name"] for r in names[:10]) if names else "No customer matches"
    row = (exact or names)[0]
    return stamp + f"{row['name']} owes {row['amount']} {data['currency']}"


def chart(title, bars):
    values = [(str(b["label"]), float(b["value"])) for b in bars]
    if not 1 <= len(values) <= 30 or any(not math.isfinite(v) or v < 0 for _, v in values):
        raise ValueError("A chart needs 1 to 30 values of zero or more")
    top, rows = max(v for _, v in values) or 1, []
    for i, (label, v) in enumerate(values):
        y = 70 + i * 34
        rows.append(f"<text x='190' y='{y + 16}' text-anchor='end'>{html.escape(label[:24])}</text>"
                    f"<rect x='200' y='{y}' width='{v / top * 440:.1f}' height='22' rx='4' fill='#1f7a66'/>"
                    f"<text x='{208 + v / top * 440:.1f}' y='{y + 16}'>{v:,.2f}</text>")
    height = 90 + len(values) * 34
    return (f"<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 780 {height}' font-family='system-ui' font-size='14'>"
            f"<rect width='780' height='{height}' fill='#fff'/><text x='24' y='36' font-size='20'>{html.escape(title)}</text>"
            + "".join(rows) + "</svg>")


def page(title, blocks):
    return (f"<!doctype html><html lang='en'><meta charset='utf-8'>{CSP}<meta name='viewport' content='width=device-width'>"
            f"<title>{html.escape(title)}</title><style>{STYLE}</style><section><h1>{html.escape(title)}</h1></section>"
            + "".join(blocks) + "</html>")


def slides(title, items):
    if not 1 <= len(items) <= 40:
        raise ValueError("A deck needs 1 to 40 slides")
    return page(title, [f"<section><h2>{html.escape(str(s['heading']))}</h2><ul>"
                        + "".join(f"<li>{html.escape(str(p))}</li>" for p in
                                  (s["points"] if isinstance(s.get("points"), list) else [s.get("points", "")]))
                        + "</ul></section>" for s in items])


def website(title, items):
    if not 1 <= len(items) <= 40:
        raise ValueError("A site needs 1 to 40 sections")
    return page(title, [f"<section><h2>{html.escape(str(s['heading']))}</h2><p>{html.escape(str(s.get('text', '')))}</p></section>"
                        for s in items])


def execute(folder, name, args, network=False):
    if name == "list_files":
        root = Path(folder).resolve()
        return "\n".join(p.relative_to(root).as_posix() for p in listing(folder)) or "No files yet"
    if name == "read_file":
        body, cut = documents.text(suffix(args["path"]), locate(folder, args["path"]).read_bytes(), 12000)
        return ("[First 12,000 characters only]\n" if cut else "") + body
    if name == "search_files":
        found, wanted = [], args["phrase"].lower()
        if not wanted.strip():
            raise ValueError("Enter a phrase")
        for p in listing(folder):
            if suffix(p) not in documents.KINDS:
                continue
            try:
                body, _ = documents.text(suffix(p), p.read_bytes(), 1000000)
            except Exception as error:
                found.append(f"{p.name}: could not be read ({type(error).__name__})")
                continue
            found += [f"{p.name}:{n}: {line[:200]}" for n, line in enumerate(body.splitlines(), 1) if wanted in line.lower()]
        return "\n".join(found[:60]) or "No matches"
    if name == "analyze_table":
        return analyze(folder, args["path"], args.get("group_by"), args.get("value"))
    if name == "erp_lookup":
        return erp(folder, args["query"])
    if name == "write_file":
        return save(folder, args["path"], args["content"])
    if name == "create_chart":
        return save(folder, args["path"], chart(args["title"], args["bars"]), {"svg"})
    if name == "create_slides":
        return save(folder, args["path"], slides(args["title"], args["slides"]), {"html"})
    if name == "create_website":
        return save(folder, args["path"], website(args["title"], args["sections"]), {"html"})
    if name == "web_fetch":
        if not network:
            raise ValueError("Web access is turned off on this Mac")
        return web.fetch(args["url"])[:12000]
    raise ValueError("Unknown tool")
