"""Bounded text and table extraction from untrusted documents."""
import csv
from io import BytesIO, StringIO
from zipfile import ZipFile

KINDS = ("xlsx", "docx", "pdf", "csv", "txt", "md", "json", "html", "svg")
LIMIT = 20 * 1024 * 1024


def check(kind, data):
    if kind not in KINDS:
        raise ValueError("Unsupported file type")
    if len(data) > LIMIT:
        raise ValueError("File is over 20 MB")
    if kind in ("xlsx", "docx"):
        with ZipFile(BytesIO(data)) as z:
            if sum(i.file_size for i in z.infolist()) > 80 * 1024 * 1024:
                raise ValueError("Expanded document too large")


def table(kind, data, limit=50000):
    """Return (rows, truncated) for the first sheet or CSV."""
    check(kind, data)
    if kind == "csv":
        source, book = csv.reader(StringIO(data.decode("utf-8-sig"))), None
    elif kind == "xlsx":
        from openpyxl import load_workbook
        book = load_workbook(BytesIO(data), read_only=True, data_only=True, keep_links=False)
        source = book.worksheets[0].iter_rows(values_only=True)
    else:
        raise ValueError("Choose a CSV or XLSX file")
    rows = []
    try:
        for row in source:
            if len(rows) == limit:
                return rows, True
            rows.append(list(row))
        return rows, False
    finally:
        if book:
            book.close()


def text(kind, data, limit=60000):
    """Return (text, truncated)."""
    check(kind, data)
    parts, size = [], 0
    for line in lines(kind, data):
        parts.append(line)
        size += len(line) + 1
        if size > limit:
            return "\n".join(parts)[:limit], True
    return "\n".join(parts), False


def lines(kind, data):
    if kind == "xlsx":
        from openpyxl import load_workbook
        book = load_workbook(BytesIO(data), read_only=True, data_only=False, keep_links=False)
        try:
            for sheet in book:
                yield "Sheet " + sheet.title
                for n, row in enumerate(sheet.iter_rows(values_only=True), 1):
                    yield f"{n} | " + " | ".join("" if x is None else str(x) for x in row)
        finally:
            book.close()
    elif kind == "docx":
        from docx import Document
        doc = Document(BytesIO(data))
        for p in doc.paragraphs:
            yield p.text
        for t in doc.tables:
            for row in t.rows:
                yield " | ".join(c.text for c in row.cells)
    elif kind == "pdf":
        from pypdf import PdfReader
        for n, page in enumerate(PdfReader(BytesIO(data)).pages, 1):
            yield f"Page {n} " + (page.extract_text() or "")
    else:
        yield data.decode("utf-8-sig")
