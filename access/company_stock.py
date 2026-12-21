"""Private firm stock. An authenticated member or accepted owner invitation determines scope."""
import json
import re
import unicodedata
import uuid
import time
import base64
import binascii

SCHEMA = (
    """CREATE TABLE IF NOT EXISTS stock_companies (
       id TEXT PRIMARY KEY, name TEXT NOT NULL, name_key TEXT NOT NULL UNIQUE,
       revision BIGINT NOT NULL DEFAULT 0, payload TEXT NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS company_archive (
       company TEXT NOT NULL REFERENCES stock_companies(id), id TEXT NOT NULL,
       kind TEXT NOT NULL, created BIGINT NOT NULL, payload TEXT NOT NULL,
       deleted INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(company,id))""",
    "CREATE INDEX IF NOT EXISTS company_archive_recent ON company_archive(company,kind,deleted,created DESC,id DESC)",
    """CREATE TABLE IF NOT EXISTS stock_company_members (
       email TEXT PRIMARY KEY REFERENCES accounts(email) ON DELETE CASCADE,
       company TEXT NOT NULL REFERENCES stock_companies(id))""",
    """CREATE TABLE IF NOT EXISTS stock_company_owners (
       company TEXT PRIMARY KEY REFERENCES stock_companies(id),
       email TEXT NOT NULL)""",
    """CREATE TABLE IF NOT EXISTS stock_company_invites (
       company TEXT NOT NULL REFERENCES stock_companies(id), email TEXT NOT NULL,
       created BIGINT NOT NULL, PRIMARY KEY(company,email))""",
    "CREATE INDEX IF NOT EXISTS stock_company_invite_email ON stock_company_invites(email)",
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
    fresh_id=uuid.uuid4().hex
    db.execute("""INSERT INTO stock_companies(id,name,name_key,revision,payload) VALUES(?,?,?,0,?)
                  ON CONFLICT(name_key) DO NOTHING""", (fresh_id, clean, key, json.dumps(EMPTY)))
    company = db.execute("SELECT id FROM stock_companies WHERE name_key=?", (key,)).fetchone()["id"]
    db.execute("""INSERT INTO stock_company_members(email,company) VALUES(?,?)
                  ON CONFLICT(email) DO UPDATE SET company=excluded.company""", (email, company))
    if company==fresh_id:db.execute("INSERT INTO stock_company_owners(company,email) VALUES(?,?)",(company,email))

def revoke(db, email):
    db.execute("DELETE FROM stock_company_members WHERE email=?", (email,))

def membership(db, email):
    return db.execute("""SELECT c.id,c.name,c.revision,c.payload FROM stock_company_members m
                         JOIN stock_companies c ON c.id=m.company WHERE m.email=?""", (email,)).fetchone()

def text(value, max_len, required=False):
    return isinstance(value, str) and len(value) <= max_len and (not required or bool(value.strip()))

def integer(value, low, high):
    return type(value) is int and low <= value <= high

FACTORY_EMPTY = {"groups": [], "jobs": []}
FACTORY_STAGES = ("Bekliyor","Malzeme hazırlanıyor","Kesim","İmalat","Cam bekleniyor","Kalite kontrol","Montaja hazır","Tamamlandı")

def validate_factory(value):
    if not isinstance(value,dict) or set(value)!={"groups","jobs"}:raise ValueError("factory format")
    for kind,limit in (("groups",250),("jobs",1000)):
        rows=value[kind]
        if not isinstance(rows,list) or len(rows)>limit:raise ValueError("factory bounds")
        ids=set()
        for row in rows:
            if not isinstance(row,dict):raise ValueError("factory row")
            common={"id","brand","system","code","name","color","rack"}
            fields=common|({"qty","photo","note"} if kind=="groups" else {"customer","worker","length","qty","done","angle","stage","updated_by"})
            if set(row)!=fields or not text(row["id"],100,True) or row["id"] in ids:raise ValueError("factory identity")
            ids.add(row["id"])
            for key,maxlen in (("brand",100),("system",100),("code",100),("name",150),("color",100),("rack",60)):
                if not text(row[key],maxlen,key in ("name","rack") if kind=="groups" else key in ("brand","system","code","name","color")):raise ValueError("factory profile")
            if kind=="groups":
                if not integer(row["qty"],0,20000) or not text(row["note"],300):raise ValueError("group quantity")
                photo=row["photo"]
                if not text(photo,120000):raise ValueError("rack photo")
                if photo:
                    try:
                        payload=base64.b64decode(photo,validate=True)
                        if not payload.startswith(b"\xff\xd8") or not payload.endswith(b"\xff\xd9"):raise ValueError("photo format")
                    except (ValueError,binascii.Error):raise ValueError("photo format")
            else:
                if not text(row["customer"],150,True) or not text(row["worker"],254,True) or not text(row["updated_by"],254) or not text(row["angle"],80):raise ValueError("job details")
                if not integer(row["length"],1,1000000) or not integer(row["qty"],1,20000) or not integer(row["done"],0,row["qty"]) or row["stage"] not in FACTORY_STAGES:raise ValueError("job progress")
                if FACTORY_STAGES.index(row["stage"])>=3 and row["done"]!=row["qty"]:raise ValueError("cut incomplete")

def check_factory_change(db,email,company,old,new,reason):
    before=old.get("factory",FACTORY_EMPTY)
    after=new.get("factory",before)
    if "factory" in old or "factory" in new:new["factory"]=after
    validate_factory(after)
    if reason!="factory":
        if before!=after:raise ValueError("factory action")
        return
    owner=company_owner(db,company)==email
    members={r["email"] for r in db.execute("SELECT email FROM stock_company_members WHERE company=?",(company,)).fetchall()}
    previous={j["id"]:j for j in before["jobs"]}
    updated={j["id"]:j for j in after["jobs"]}
    if not owner and set(previous)!=set(updated):raise ValueError("job creation requires owner")
    for id,j in updated.items():
        oldj=previous.get(id)
        if oldj==j:continue
        if not owner:
            if oldj["worker"]!=email or any(j[k]!=oldj[k] for k in j if k not in ("done","stage","updated_by")):raise ValueError("assigned worker only")
        if j["worker"] not in members:raise ValueError("worker not in company")
        j["updated_by"]=email
    # Unmeasured groups are shared observations, never optimizer stock until measured.
    # Only group conversion writes may add measured pieces; stock numbering invariants still apply.

def validate(doc):
    if not isinstance(doc, dict) or not set(EMPTY) <= set(doc) <= set(EMPTY) | {"minimums","factory"}:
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
    if "factory" in doc:validate_factory(doc["factory"])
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

def update(db, email, company, revision, document, reason="stock"):
    if reason not in ("stock","cut","restore","allocation","factory"):raise ValueError("stock reason")
    row=membership(db,email)
    if row is None or row["id"]!=company:
        return 403,None
    if row["revision"]!=revision:
        return 409,snapshot(row)
    old=json.loads(row["payload"])
    if isinstance(document,dict) and "minimums" not in document and "minimums" in old:document["minimums"]=old["minimums"]
    if not isinstance(document,dict):raise ValueError("stock format")
    check_factory_change(db,email,company,old,document,reason)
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
    archive_stock_changes(db,company,old,document,reason)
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
                status,result=update(db,email,data["company"],data["revision"],data["stock"],data.get("reason","stock"))
            if result is not None and status in (200,409):
                result["factory_owner"]=company_owner(db,result["company"])==email
                result["factory_members"]=[r["email"] for r in db.execute("SELECT email FROM stock_company_members WHERE company=? ORDER BY email",(result["company"],)).fetchall()] if result["factory_owner"] else []
        body=json.dumps(result,ensure_ascii=False).encode() if result is not None else b""
        request.reply(status,body,"application/json; charset=utf-8",cookies=cookies,account=email)
    except (ValueError,TypeError,KeyError,RecursionError,OSError):
        request.reply(400)

# Permanent, independently deletable firm archive. Tombstones prevent an offline retry
# recreating a record the firm intentionally removed.
def now_ms():
    return int(time.time()*1000)

def archive_insert(db, company, event_id, kind, created, data):
    db.execute("""INSERT INTO company_archive(company,id,kind,created,payload)
                  VALUES(?,?,?,?,?) ON CONFLICT(company,id) DO NOTHING""",
               (company,event_id,kind,created,json.dumps(data,ensure_ascii=False,separators=(",",":"))))

def archive_stock_changes(db,company,old,new,reason):
    if reason=="allocation":return
    previous={p["id"]:p for p in old["pieces"]}
    for p in new["pieces"]:
        prior=previous.get(p["id"])
        is_cut=p["cut"] and (prior is not None and not prior["cut"] or reason in ("cut","factory") and prior is None)
        restored=reason=="restore" and prior is not None and prior["cut"] and not p["cut"]
        if not is_cut and not restored:continue
        data={"name":p["name"] or p["profile"],"code":p["profile"],"brand":p["brand"],
              "system":p["system"],"color":p["color"],"length":p["length"],"quantity":p["quantity"],
              "number":p["number"],"rack":p["rack"],"source":"Firma stok / raf", "status":"Geri alındı" if restored else "Kesildi"}
        archive_insert(db,company,"stock:"+uuid.uuid4().hex,"cut",now_ms(),data)

def validate_archive_event(event):
    if not isinstance(event,dict) or set(event)!={"id","kind","created","data"}:raise ValueError("archive event")
    event_id,kind,created,data=(event[k] for k in ("id","kind","created","data"))
    if not text(event_id,160,True) or kind not in ("cut","production") or not integer(created,946684800000,now_ms()+300000) or not isinstance(data,dict):
        raise ValueError("archive identity")
    allowed={"name","code","brand","system","color","length","quantity","number","rack","source","status","plan","total","documents","details","position"}
    if not set(data)<=allowed:raise ValueError("archive fields")
    for key,value in data.items():
        if key=="documents":
            if kind!="production" or not isinstance(value,list) or len(value)>40:raise ValueError("archive documents")
            if sum(len(x) if isinstance(x,str) else 2000001 for x in value)>1800000:raise ValueError("archive image limit")
            for image in value:
                try:
                    if not isinstance(image,str) or not 1<=len(image)<=300000:raise ValueError("archive image")
                    decoded=base64.b64decode(image,validate=True)
                    if not decoded.startswith(b"\xff\xd8") or not decoded.endswith(b"\xff\xd9"):raise ValueError("archive jpeg")
                except (ValueError,binascii.Error):raise ValueError("archive image")
        elif key in ("length","quantity","total"):
            if not integer(value,1,1000000):raise ValueError("archive dimensions")
        elif not text(value,12000 if key=="details" else 3000):raise ValueError("archive text")
    if not text(data.get("name"),3000,True):raise ValueError("archive name")
    if kind=="cut" and ("length" not in data or "quantity" not in data):raise ValueError("archive cut")
    if kind=="production" and ("total" not in data or not event_id.startswith("production:")):raise ValueError("archive production")
    return event_id,kind,created,data

def archive_action(db,email,request):
    row=membership(db,email)
    if row is None:return 403,None
    company=row["id"]
    action=request.get("action")
    if action=="write":
        if request.get("company")!=company:return 403,None
        events=request.get("events")
        if not isinstance(events,list) or not 1<=len(events)<=800:raise ValueError("archive batch")
        for event in events:
            eid,kind,created,data=validate_archive_event(event)
            archive_insert(db,company,eid,kind,created,data)
        return 200,{"ok":True}
    if action=="list":
        kind=request.get("kind")
        offset=request.get("offset",0)
        if kind not in ("cut","production") or not integer(offset,0,100000000):raise ValueError("archive list")
        records=db.execute("""SELECT id,kind,created,payload FROM company_archive WHERE company=? AND kind=? AND deleted=0
                      ORDER BY created DESC,id DESC LIMIT 26 OFFSET ?""",(company,kind,offset)).fetchall()
        result=[]
        for rec in records[:25]:
            data=json.loads(rec["payload"]);docs=data.pop("documents",[]);data["document_count"]=len(docs)
            result.append({"id":rec["id"],"kind":rec["kind"],"created":rec["created"],"data":data})
        return 200,{"company":company,"name":row["name"],"records":result,"more":len(records)>25}
    if action in ("detail","delete"):
        if request.get("company")!=company:return 403,None
        eid=request.get("id")
        if not text(eid,160,True):raise ValueError("archive id")
        rec=db.execute("SELECT id,kind,created,payload FROM company_archive WHERE company=? AND id=? AND deleted=0",(company,eid)).fetchone()
        if rec is None:return 404,None
        if action=="delete":
            db.execute("UPDATE company_archive SET deleted=1,payload='{}' WHERE company=? AND id=?",(company,eid))
            return 200,{"ok":True}
        return 200,{"id":rec["id"],"kind":rec["kind"],"created":rec["created"],"data":json.loads(rec["payload"])}
    raise ValueError("archive action")

def archive_api(request):
    request.close_connection=True
    email,cookies=request.authenticated()
    if not email:request.reply(401);return
    if request.headers.get("Origin")!=request.app.origin or request.headers.get("X-ProfilX-Account")!=email:
        request.reply(403);return
    if not request.app.history_available:request.reply(503);return
    size=request.headers.get("Content-Length","")
    if not size.isdecimal() or len(size)>8 or request.headers.get("Transfer-Encoding") or request.headers.get_content_type()!="application/json":
        request.reply(400);return
    size=int(size)
    if not 2<=size<=4*1024*1024:request.reply(413);return
    request.connection.settimeout(20)
    try:
        raw=request.rfile.read(size)
        if len(raw)!=size:raise ValueError("body")
        data=json.loads(raw)
        if not isinstance(data,dict):raise ValueError("archive request")
        with request.app.db(serialize=data.get("action") in ("write","delete")) as db:
            status,result=archive_action(db,email,data)
        body=json.dumps(result,ensure_ascii=False).encode() if result is not None else b""
        request.reply(status,body,"application/json; charset=utf-8",cookies=cookies,account=email)
    except (ValueError,TypeError,KeyError,RecursionError,OSError):
        request.reply(400)


# Company membership management is deliberately separate from stock reads/writes.
# A matching name is not proof of employment; only an explicit invitation grants access.
def company_owner(db, company):
    row=db.execute("SELECT o.email FROM stock_company_owners o JOIN stock_company_members m ON m.email=o.email AND m.company=o.company WHERE o.company=?",(company,)).fetchone()
    return row["email"] if row else None

def appoint_owner(db,email):
    row=membership(db,email)
    if row is None:raise ValueError("Önce firma üyeliği tanımlayın.")
    db.execute("INSERT INTO stock_company_owners(company,email) VALUES(?,?) ON CONFLICT(company) DO UPDATE SET email=excluded.email",(row["id"],email))
    # Invitations created by a previous owner must be re-issued by the new owner.
    db.execute("DELETE FROM stock_company_invites WHERE company=?",(row["id"],))

def management_status(db,email):
    row=membership(db,email)
    firm=None
    if row is not None:
        company=row["id"]
        owner=company_owner(db,company)
        # Legacy stock: only its sole existing member may obtain ownership automatically.
        if owner is None and not db.execute("SELECT email FROM stock_company_owners WHERE company=?",(company,)).fetchone():
            members=db.execute("SELECT email FROM stock_company_members WHERE company=?",(company,)).fetchall()
            if len(members)==1 and members[0]["email"]==email:
                appoint_owner(db,email);owner=email
        firm={"id":company,"name":row["name"],"owner":owner==email,"managed":owner is not None}
        if owner==email:
            firm["members"]=[r["email"] for r in db.execute("SELECT email FROM stock_company_members WHERE company=? ORDER BY email",(company,)).fetchall()]
            firm["pending"]=[r["email"] for r in db.execute("SELECT email FROM stock_company_invites WHERE company=? ORDER BY email",(company,)).fetchall()]
    invitations=[{"id":r["id"],"name":r["name"]} for r in db.execute("""SELECT c.id,c.name FROM stock_company_invites i
                   JOIN stock_companies c ON c.id=i.company JOIN stock_company_owners o ON o.company=c.id
                   JOIN stock_company_members m ON m.company=c.id AND m.email=o.email
                   WHERE i.email=? ORDER BY c.name""",(email,)).fetchall()]
    return {"firm":firm,"invitations":invitations}

def invitation_email(value):
    if not isinstance(value,str):raise ValueError("Giriş Gmail adresini yazın.")
    target=value.strip().lower()
    # Match server.canonical_gmail so dots, aliases and googlemail resolve to login identity.
    if len(target)>254 or not re.fullmatch(r"[a-z0-9.]+(?:\+[a-z0-9._-]+)?@(?:gmail|googlemail)\.com",target):
        raise ValueError("Geçerli bir Gmail adresi yazın.")
    local=target.split("@",1)[0].split("+",1)[0].replace(".","")
    if not local:raise ValueError("Geçerli bir Gmail adresi yazın.")
    return local+"@gmail.com"

def membership_action(db,email,data):
    action=data.get("action")
    if action=="status":return 200,management_status(db,email)
    row=membership(db,email)
    if action=="create":
        if row is not None:return 409,{"error":"Zaten bir firma stoğuna üyesiniz."}
        raw=data.get("name")
        if not isinstance(raw,str):raise ValueError("Firma adını yazın.")
        clean=" ".join(raw.split())
        if not 1<=len(clean)<=100:raise ValueError("Firma adı 1–100 karakter olmalı.")
        key=name_key(clean)
        if db.execute("SELECT id FROM stock_companies WHERE name_key=?",(key,)).fetchone():
            return 409,{"error":"Bu firma adı zaten kayıtlı. Firma sahibinden e-posta daveti isteyin veya farklı bir ad seçin."}
        company=uuid.uuid4().hex
        db.execute("INSERT INTO stock_companies(id,name,name_key,revision,payload) VALUES(?,?,?,0,?)",(company,clean,key,json.dumps(EMPTY)))
        db.execute("INSERT INTO stock_company_members(email,company) VALUES(?,?)",(email,company))
        db.execute("INSERT INTO stock_company_owners(company,email) VALUES(?,?)",(company,email))
        return 200,management_status(db,email)
    company=data.get("company")
    if not text(company,32,True):raise ValueError("Firma seçilmedi.")
    if action in ("accept","decline"):
        invite=db.execute("""SELECT i.email FROM stock_company_invites i
                    JOIN stock_company_owners o ON o.company=i.company
                    JOIN stock_company_members m ON m.company=i.company AND m.email=o.email
                    WHERE i.company=? AND i.email=?""",(company,email)).fetchone()
        if invite is None:return 403,{"error":"Bu davet yok veya geri çekilmiş."}
        if action=="accept":
            if row is not None and row["id"]!=company:return 409,{"error":"Önce mevcut firma üyeliğinizden ayrılın. Stoklar birleştirilmez."}
            if row is None:db.execute("INSERT INTO stock_company_members(email,company) VALUES(?,?)",(email,company))
        db.execute("DELETE FROM stock_company_invites WHERE company=? AND email=?",(company,email))
        return 200,management_status(db,email)
    if row is None or row["id"]!=company:return 403,{"error":"Bu firma için yetkiniz yok."}
    owner=company_owner(db,company)
    if action=="leave":
        if owner==email:return 409,{"error":"Firma sahibi ayrılmadan önce yöneticiye sahiplik devri yaptırmalıdır."}
        db.execute("DELETE FROM stock_company_members WHERE email=? AND company=?",(email,company))
        return 200,management_status(db,email)
    if owner!=email:return 403,{"error":"Yalnızca firma sahibi paylaşım yapabilir."}
    target=invitation_email(data.get("email"))
    if target==email:return 409,{"error":"Kendi firma yetkinizi değiştiremezsiniz."}
    if action=="invite":
        if db.execute("SELECT email FROM stock_company_members WHERE email=? AND company=?",(target,company)).fetchone():
            return 409,{"error":"Bu kişi zaten firma üyesi."}
        count=db.execute("SELECT COUNT(*) AS n FROM stock_company_invites WHERE company=?",(company,)).fetchone()["n"]
        if count>=200 and not db.execute("SELECT email FROM stock_company_invites WHERE company=? AND email=?",(company,target)).fetchone():
            return 409,{"error":"Bekleyen davet sınırına ulaşıldı."}
        db.execute("INSERT INTO stock_company_invites(company,email,created) VALUES(?,?,?) ON CONFLICT(company,email) DO NOTHING",(company,target,now_ms()))
    elif action=="remove":
        db.execute("DELETE FROM stock_company_members WHERE company=? AND email=?",(company,target))
        db.execute("DELETE FROM stock_company_invites WHERE company=? AND email=?",(company,target))
    elif action=="cancel_invite":
        db.execute("DELETE FROM stock_company_invites WHERE company=? AND email=?",(company,target))
    else:raise ValueError("Geçersiz firma işlemi.")
    return 200,management_status(db,email)

def membership_api(request):
    request.close_connection=True
    email,cookies=request.authenticated()
    if not email:request.reply(401);return
    if request.headers.get("Origin")!=request.app.origin or request.headers.get("X-ProfilX-Account")!=email:
        request.reply(403);return
    if not request.app.history_available:request.reply(503);return
    size=request.headers.get("Content-Length","")
    if not size.isdecimal() or len(size)>5 or request.headers.get("Transfer-Encoding") or request.headers.get_content_type()!="application/json":
        request.reply(400);return
    size=int(size)
    if not 2<=size<=8192:request.reply(413);return
    request.connection.settimeout(20)
    try:
        raw=request.rfile.read(size)
        if len(raw)!=size:raise ValueError("Eksik istek.")
        data=json.loads(raw)
        if not isinstance(data,dict):raise ValueError("Geçersiz istek.")
        # All membership actions are serialized, including ownerless legacy migration.
        with request.app.db(serialize=True) as db:
            status,result=membership_action(db,email,data)
    except (ValueError,TypeError,KeyError,RecursionError,OSError) as error:
        status,result=400,{"error":str(error)[:200] or "Geçersiz firma işlemi."}
    request.reply(status,json.dumps(result,ensure_ascii=False).encode(),"application/json; charset=utf-8",cookies=cookies,account=email)
