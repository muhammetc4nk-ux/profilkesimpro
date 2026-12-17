"""Company stock membership is explicitly assigned by the system administrator.
   The authenticated account, never the submitted firm name, determines the stock scope."""
import json
import re
import unicodedata
import uuid

SCHEMA = (
    """CREATE TABLE IF NOT EXISTS stock_companies (
       id TEXT PRIMARY KEY, name TEXT NOT NULL, name_key TEXT NOT NULL UNIQUE,
       revision BIGINT NOT NULL DEFAULT 0, payload TEXT NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS stock_company_members (
       email TEXT PRIMARY KEY REFERENCES accounts(email) ON DELETE CASCADE,
       company TEXT NOT NULL REFERENCES stock_companies(id))""",
)
MAX_BYTES = 12 * 1024 * 1024
EMPTY = {"pieces": [], "number_sequence": 0, "racks": [], "remnants": {}, "raw": []}

def name_key(name):
    return " ".join(unicodedata.normalize("NFKC", name).casefold().replace("i\u0307", "i").replace("ı", "i").split())

def assign(db, email, name):
    clean = " ".join(name.split())
    if not clean or len(clean) > 100:
        raise ValueError("Firma adı 1–100 karakter olmalı.")
    if not db.execute("SELECT email FROM accounts WHERE email=?", (email,)).fetchone():
        raise ValueError("Önce hesap kayıt olmalı.")
    key = name_key(clean)
    db.execute("""INSERT INTO stock_companies(id,name,name_key,revision,payload) VALUES(?,?,?,0,?)
                  ON CONFLICT(name_key) DO NOTHING""", (uuid.uuid4().hex, clean, key, json.dumps(EMPTY)))
    company = db.execute("SELECT id FROM stock_companies WHERE name_key=?", (key,)).fetchone()["id"]
    db.execute("""INSERT INTO stock_company_members(email,company) VALUES(?,?)
                  ON CONFLICT(email) DO UPDATE SET company=excluded.company""", (email, company))

def revoke(db, email):
    db.execute("DELETE FROM stock_company_members WHERE email=?", (email,))

def membership(db, email):
    return db.execute("""SELECT c.id,c.name,c.revision,c.payload FROM stock_company_members m
                         JOIN stock_companies c ON c.id=m.company WHERE m.email=?""", (email,)).fetchone()

def text(value, max_len, required=False):
    return isinstance(value, str) and len(value) <= max_len and (not required or bool(value.strip()))

def integer(value, low, high):
    return type(value) is int and low <= value <= high

def validate(doc):
    if not isinstance(doc, dict) or not set(EMPTY) <= set(doc) <= set(EMPTY) | {"minimums"}:
        raise ValueError("stock format")
    if not integer(doc["number_sequence"], 0, 999999999):
        raise ValueError("sequence")
    pieces, racks, remnants, raw = (doc[k] for k in ("pieces", "racks", "remnants", "raw"))
    if not isinstance(pieces, list) or len(pieces)>40000 or not isinstance(raw,list) or len(raw)>5000:
        raise ValueError("stock bounds")
    if not isinstance(racks,list) or len(racks)>10000 or not all(text(r,60,True) for r in racks) or len(set(racks))!=len(racks):
        raise ValueError("racks")
    ids, numbers = set(), set()
    for item in pieces:
        if not isinstance(item,dict) or set(item)!={"id","profile","color","length","quantity","cut","brand","system","name","rack","number"}:
            raise ValueError("piece format")
        if not text(item["id"],100,True) or item["id"] in ids or not text(item["profile"],100,True) or not text(item["color"],100,True):
            raise ValueError("piece identity")
        if not integer(item["length"],1,1000000) or not integer(item["quantity"],1,20000) or type(item["cut"]) is not bool:
            raise ValueError("piece dimensions")
        for key,limit in (("brand",100),("system",100),("name",500),("rack",60)):
            if not text(item[key],limit): raise ValueError("piece metadata")
        if item["profile"].strip().upper()=="@UNKNOWN" and not text(item["name"],100,True): raise ValueError("unknown profile requires name")
        ids.add(item["id"])
        n=item["number"]
        if not isinstance(n,str): raise ValueError("number")
        if n:
            if not re.fullmatch(r"P[0-9]{4,9}",n) or n != f"P{int(n[1:]):04d}" or n in numbers or not 1<=int(n[1:])<=doc["number_sequence"] or item["quantity"]!=1:
                raise ValueError("number identity")
            numbers.add(n)
    if not isinstance(remnants,dict) or len(remnants)>40000:
        raise ValueError("remnants")
    for key,n in remnants.items():
        if not text(key,200,True) or not isinstance(n,str) or not re.fullmatch(r"P[0-9]{4,9}",n) or n != f"P{int(n[1:]):04d}" or not 1<=int(n[1:])<=doc["number_sequence"]:
            raise ValueError("remnant identity")
    for item in raw:
        if not isinstance(item,dict) or set(item)!={"brand","system","name","code","length","qty","note","available"}:
            raise ValueError("raw format")
        if not all(text(item[k],100,k in ("brand","code")) for k in ("brand","system","name","code","note")) or not integer(item["length"],1,1000000) or not integer(item["qty"],1,1000) or type(item["available"]) is not bool:
            raise ValueError("raw stock")
    minimums=doc.get("minimums",{})
    if not isinstance(minimums,dict) or len(minimums)>4000: raise ValueError("remnant minimums")
    for key,value in minimums.items():
        if not isinstance(key,str) or not integer(value,1,1000000): raise ValueError("remnant minimum")
        if key=="DEFAULT":continue
        parts=key.split(chr(31))
        if len(parts)!=4 or parts[2] not in ("CODE","NAME") or not all(text(parts[i],100,True) for i in (0,1,3)): raise ValueError("remnant profile key")
    return doc

def rule_part(value):
    return " ".join(value.split()).upper()

def remnant_minimum(doc,item):
    rules=doc.get("minimums",{})
    unknown=not item["profile"].strip() or item["profile"].strip().upper()=="@UNKNOWN"
    key=chr(31).join((rule_part(item["brand"]),rule_part(item["system"]),"NAME" if unknown else "CODE",rule_part(item["name"] if unknown else item["profile"])))
    name_key=chr(31).join((rule_part(item["brand"]),rule_part(item["system"]),"NAME",rule_part(item["name"])))
    return rules.get(key,rules.get(name_key,rules.get("DEFAULT",3000)))

def snapshot(row):
    return {"company":row["id"], "name":row["name"], "revision":row["revision"], "stock":json.loads(row["payload"])}

def update(db, email, company, revision, document):
    row=membership(db,email)
    if row is None or row["id"]!=company:
        return 403,None
    if row["revision"]!=revision:
        return 409,snapshot(row)
    old=json.loads(row["payload"])
    if isinstance(document,dict) and "minimums" not in document and "minimums" in old:document["minimums"]=old["minimums"]
    validate(document)
    if document["number_sequence"]<old["number_sequence"]:
        raise ValueError("sequence cannot decrease")
    old_numbers={i["id"]:i["number"] for i in old["pieces"] if i["number"]}
    old_by_number={n:k for k,n in old_numbers.items()}
    for item in document["pieces"]:
        n=item["number"]
        if item["id"] in old_numbers and old_numbers[item["id"]]!=n:
            raise ValueError("number cannot change")
        if n and n in old_by_number and item["id"]!=old_by_number[n]:
            raise ValueError("number cannot be reassigned")
        if n and item["id"] not in old_numbers and int(n[1:])<=old["number_sequence"]:
            raise ValueError("number already allocated")
    for key,value in old["remnants"].items():
        if document["remnants"].get(key)!=value:
            raise ValueError("remnant cannot change")
    active_numbers={i["number"]:i for i in document["pieces"] if i["number"]}
    for key,value in document["remnants"].items():
        if key not in old["remnants"] and (value not in active_numbers or int(value[1:])<=old["number_sequence"]):
            raise ValueError("new remnant must reference newly numbered stock")
        if key not in old["remnants"] and (active_numbers[value]["cut"] or active_numbers[value]["length"]<remnant_minimum(document,active_numbers[value])):
            raise ValueError("remnant below company profile minimum")
    # Compare revision inside the serialized database transaction.
    payload=json.dumps(document,ensure_ascii=False,separators=(",",":"))
    if len(payload.encode())>MAX_BYTES: raise ValueError("stock too large")
    changed=db.execute("UPDATE stock_companies SET payload=?,revision=revision+1 WHERE id=? AND revision=?",(payload,company,revision))
    if not changed.rowcount: return 409,snapshot(membership(db,email))
    return 200,snapshot(membership(db,email))

def api(request):
    request.close_connection=True
    email,cookies=request.authenticated()
    if not email: request.reply(401);return
    if request.headers.get("Origin")!=request.app.origin or request.headers.get("X-ProfilX-Account")!=email:
        request.reply(403);return
    if not request.app.history_available: request.reply(503);return
    size=request.headers.get("Content-Length","")
    if not size.isdecimal() or len(size)>8 or request.headers.get("Transfer-Encoding") or request.headers.get_content_type()!="application/json":
        request.reply(400);return
    size=int(size)
    if not 2<=size<=MAX_BYTES+1024:
        request.reply(413);return
    request.connection.settimeout(20)
    try:
        raw=request.rfile.read(size)
        if len(raw)!=size: raise ValueError("body")
        data=json.loads(raw)
        if not isinstance(data,dict) or data.get("action") not in ("read","write"):raise ValueError("action")
        with request.app.db(serialize=data["action"]=="write") as db:
            row=membership(db,email)
            if row is None: status,result=403,None
            elif data["action"]=="read":status,result=200,snapshot(row)
            else:
                if not text(data.get("company"),32,True) or not integer(data.get("revision"),0,2**53-1):raise ValueError("revision")
                status,result=update(db,email,data["company"],data["revision"],data["stock"])
        body=json.dumps(result,ensure_ascii=False).encode() if result is not None else b""
        request.reply(status,body,"application/json; charset=utf-8",cookies=cookies,account=email)
    except (ValueError,TypeError,KeyError,RecursionError,OSError):
        request.reply(400)
