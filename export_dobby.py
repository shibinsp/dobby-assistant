"""Run inside a signed-in, authorized Frappe bench console for a single INR company."""
import json
from decimal import Decimal

import frappe
from frappe.utils import now_datetime


def export_dobby(company, path, tamil_names=None):
    if frappe.get_doc("Company", company).default_currency != "INR":
        raise ValueError("Dobby expects an INR company")
    stamp = now_datetime()
    sales = Decimal(0)
    balances = {}
    start = 0
    while True:
        invoices = frappe.get_list(
            "Sales Invoice",
            filters={"company": company, "docstatus": 1},
            fields=["customer", "customer_name", "posting_date", "base_grand_total",
                    "outstanding_amount", "currency"],
            order_by="name asc", start=start, page_length=500,
        )
        if not invoices:
            break
        for row in invoices:
            if row.currency != "INR":
                raise ValueError("Mixed currencies require a converted receivables report")
            if row.posting_date == stamp.date():
                sales += Decimal(str(row.base_grand_total))
            customer = row.customer_name or row.customer
            entry = balances.setdefault(row.customer, {
                "name": customer, "tamil": (tamil_names or {}).get(row.customer, ""),
                "amount": Decimal(0),
            })
            entry["amount"] += Decimal(str(row.outstanding_amount))
        start += len(invoices)
    snapshot = {"company": company, "as_of": stamp.isoformat(timespec="minutes"),
                "currency": "INR", "sales": str(sales), "customers": balances}
    with open(path, "x", encoding="utf8") as output:
        json.dump(snapshot, output, default=str, ensure_ascii=False)

