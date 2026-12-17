import copy
import sqlite3
import unittest
import company_stock as stock

class CompanyStockTests(unittest.TestCase):
    def setUp(self):
        self.db=sqlite3.connect(":memory:")
        self.db.row_factory=sqlite3.Row
        self.db.execute("PRAGMA foreign_keys=ON")
        self.db.execute("CREATE TABLE accounts(email TEXT PRIMARY KEY)")
        self.db.executemany("INSERT INTO accounts VALUES (?)",[(i,) for i in ("a","b","c","d")])
        for sql in stock.SCHEMA:self.db.execute(sql)
        stock.assign(self.db,"a","Temiz İş Mimarlık")
        stock.assign(self.db,"b","TEMİZ İŞ MİMARLIK")
        stock.assign(self.db,"c","Diğer Firma")
    def tearDown(self): self.db.close()
    def test_membership_isolation_and_concurrency(self):
        a=stock.snapshot(stock.membership(self.db,"a"))
        b=stock.snapshot(stock.membership(self.db,"b"))
        c=stock.snapshot(stock.membership(self.db,"c"))
        self.assertEqual(a["company"],b["company"])
        self.assertNotEqual(a["company"],c["company"])
        self.assertIsNone(stock.membership(self.db,"d"))
        doc=copy.deepcopy(a["stock"])
        doc["pieces"].append(dict(id="piece-1",profile="B15082",color="7016",length=20000,quantity=1,cut=False,brand="Albert",system="Twin",name="Kasa",rack="A",number="P0001"))
        doc["number_sequence"]=1
        doc["remnants"]["plan:bar"]="P0001"
        self.assertEqual(stock.update(self.db,"c",a["company"],0,doc),(403,None))
        self.assertEqual(stock.update(self.db,"d",a["company"],0,doc),(403,None))
        status,result=stock.update(self.db,"a",a["company"],0,doc)
        self.assertEqual(status,200)
        self.assertEqual(stock.snapshot(stock.membership(self.db,"b"))["stock"],doc)
        self.assertEqual(stock.snapshot(stock.membership(self.db,"c"))["stock"],stock.EMPTY)
        self.assertEqual(stock.update(self.db,"b",a["company"],0,doc)[0],409)
        cut=copy.deepcopy(doc);cut["pieces"][0]["cut"]=True
        self.assertEqual(stock.update(self.db,"b",a["company"],1,cut)[0],200)
        self.assertTrue(stock.snapshot(stock.membership(self.db,"a"))["stock"]["pieces"][0]["cut"])
        stock.revoke(self.db,"b")
        self.assertIsNone(stock.membership(self.db,"b"))
        self.assertEqual(stock.update(self.db,"b",a["company"],2,doc),(403,None))
        stock.assign(self.db,"b","Diğer Firma")
        self.assertEqual(stock.update(self.db,"b",a["company"],2,doc),(403,None))
    def test_number_not_reused(self):
        a=stock.snapshot(stock.membership(self.db,"a"));doc=copy.deepcopy(a["stock"])
        doc["number_sequence"]=1
        self.assertEqual(stock.update(self.db,"a",a["company"],0,doc)[0],200)
        doc["pieces"].append(dict(id="other",profile="X",color="RAL",length=1000,quantity=1,cut=False,brand="",system="",name="",rack="",number="P0001"))
        with self.assertRaises(ValueError):stock.update(self.db,"a",a["company"],1,doc)

    def test_unknown_profile_requires_name(self):
        a=stock.snapshot(stock.membership(self.db,"a"));doc=copy.deepcopy(a["stock"])
        doc["number_sequence"]=1
        doc["pieces"].append(dict(id="unknown",profile="@UNKNOWN",color="RAL",length=1000,quantity=1,cut=False,brand="Albert",system="Twin",name="",rack="",number="P0001"))
        with self.assertRaises(ValueError):stock.update(self.db,"a",a["company"],0,doc)
        doc["pieces"][0]["name"]="Kasa alt"
        self.assertEqual(stock.update(self.db,"a",a["company"],0,doc)[0],200)
        doc["pieces"][0]["profile"]="B15082"
        self.assertEqual(stock.update(self.db,"b",a["company"],1,doc)[0],200)
        self.assertEqual(stock.snapshot(stock.membership(self.db,"a"))["stock"]["pieces"][0]["number"],"P0001")

    def test_profile_remnant_minimums(self):
        a=stock.snapshot(stock.membership(self.db,"a"));doc=copy.deepcopy(a["stock"])
        doc["minimums"]={"DEFAULT":3000,"ALBERT\x1fTWIN\x1fCODE\x1fB15082":5000,"ALBERT\x1fTWIN\x1fCODE\x1fB15083":15000,"ALBERT\x1fFLAT\x1fNAME\x1fKASA ALT":12000}
        self.assertEqual(stock.update(self.db,"a",a["company"],0,doc)[0],200)
        self.assertEqual(stock.snapshot(stock.membership(self.db,"b"))["stock"]["minimums"],doc["minimums"])
        self.assertNotIn("minimums",stock.snapshot(stock.membership(self.db,"c"))["stock"])
        row=dict(id="r1",profile="B15082",color="RAL",length=4999,quantity=1,cut=False,brand="Albert",system="Twin",name="Kasa alt",rack="",number="P0001")
        doc["pieces"].append(row);doc["number_sequence"]=1;doc["remnants"]["plan1"]="P0001"
        with self.assertRaises(ValueError):stock.update(self.db,"a",a["company"],1,doc)
        row["length"]=5000
        self.assertEqual(stock.update(self.db,"a",a["company"],1,doc)[0],200)
        second=dict(row,id="r2",profile="B15083",length=14999,number="P0002")
        doc["pieces"].append(second);doc["number_sequence"]=2;doc["remnants"]["plan2"]="P0002"
        with self.assertRaises(ValueError):stock.update(self.db,"a",a["company"],2,doc)
        second["length"]=15000
        self.assertEqual(stock.update(self.db,"b",a["company"],2,doc)[0],200)
        self.assertEqual(stock.remnant_minimum(doc,dict(row,system="Flat")),12000)
        self.assertEqual(stock.remnant_minimum(doc,dict(row,system="Other")),3000)
        without_rules=copy.deepcopy(doc);del without_rules["minimums"]
        status,snapshot=stock.update(self.db,"a",a["company"],3,without_rules)
        self.assertEqual(status,200);self.assertEqual(snapshot["stock"]["minimums"],doc["minimums"])

    def test_company_archive_lifetime_and_scope(self):
        company=stock.membership(self.db,"a")["id"]
        event={"id":"production:one","kind":"production","created":stock.now_ms(),"data":{"name":"Twin","color":"7016","total":2,"documents":["/9j/2Q=="]}}
        write={"action":"write","company":company,"events":[event]}
        self.assertEqual(stock.archive_action(self.db,"c",write),(403,None))
        self.assertEqual(stock.archive_action(self.db,"a",write)[0],200)
        query={"action":"list","kind":"production"}
        status, result=stock.archive_action(self.db,"b",query)
        self.assertEqual(status,200)
        record=result["records"][0]
        self.assertEqual(record["data"]["document_count"],1)
        self.assertNotIn("documents",record["data"])
        self.assertEqual(stock.archive_action(self.db,"c",query)[1]["records"],[])
        detail={"action":"detail","company":company,"id":event["id"]}
        self.assertEqual(stock.archive_action(self.db,"b",detail)[1]["data"]["documents"],event["data"]["documents"])
        self.assertEqual(stock.archive_action(self.db,"c",detail),(403,None))
        self.assertEqual(stock.archive_action(self.db,"b",dict(detail,action="delete"))[0],200)
        self.assertEqual(stock.archive_action(self.db,"a",write)[0],200) # offline retry cannot recreate deleted record
        self.assertEqual(stock.archive_action(self.db,"a",query)[1]["records"],[])
    def test_physical_stock_cut_archive(self):
        a=stock.snapshot(stock.membership(self.db,"a"));company=a["company"];doc=copy.deepcopy(a["stock"])
        doc["number_sequence"]=1
        doc["pieces"].append(dict(id="piece",profile="B15082",color="7016",length=20000,quantity=1,cut=False,brand="Albert",system="Twin",name="Kasa",rack="A",number="P0001"))
        self.assertEqual(stock.update(self.db,"a",company,0,doc)[0],200)
        doc["pieces"][0]["cut"]=True
        self.assertEqual(stock.update(self.db,"a",company,1,doc,"allocation")[0],200)
        query={"action":"list","kind":"cut"}
        self.assertEqual(stock.archive_action(self.db,"b",query)[1]["records"],[])
        doc["pieces"][0]["cut"]=False
        self.assertEqual(stock.update(self.db,"a",company,2,doc,"restore")[0],200)
        doc["pieces"][0]["cut"]=True
        self.assertEqual(stock.update(self.db,"a",company,3,doc,"cut")[0],200)
        self.assertEqual(len(stock.archive_action(self.db,"b",query)[1]["records"]),2)
        doc["pieces"]=[]
        self.assertEqual(stock.update(self.db,"a",company,4,doc)[0],200)
        records=stock.archive_action(self.db,"b",query)[1]["records"]
        self.assertEqual(len(records),2)
        self.assertTrue(any(r["data"]["status"]=="Kesildi" and r["data"]["length"]==20000 for r in records))


    def test_self_service_company_creation_invitation_and_revocation(self):
        accounts=("owner@gmail.com","worker@gmail.com","outside@gmail.com","new@gmail.com")
        self.db.executemany("INSERT INTO accounts VALUES (?)",[(v,) for v in accounts])
        owner,worker,outside,new=accounts
        action=stock.membership_action
        status,response=action(self.db,owner,{"action":"create","name":"Atölye Özel"})
        self.assertEqual(status,200)
        company=response["firm"]["id"]
        self.assertTrue(response["firm"]["owner"])
        self.assertEqual(action(self.db,outside,{"action":"create","name":"ATÖLYE ÖZEL"})[0],409)
        self.assertIsNone(stock.membership(self.db,outside))
        self.assertEqual(action(self.db,outside,{"action":"invite","company":company,"email":new})[0],403)
        invite={"action":"invite","company":company,"email":"Wor.Ker+Atolye@googlemail.com"}
        self.assertEqual(action(self.db,owner,invite)[0],200)
        self.assertIsNone(stock.membership(self.db,worker))
        self.assertEqual(action(self.db,outside,{"action":"accept","company":company})[0],403)
        self.assertEqual(action(self.db,worker,{"action":"status"})[1]["invitations"][0]["id"],company)
        self.assertEqual(action(self.db,worker,{"action":"accept","company":company})[0],200)
        self.assertEqual(stock.membership(self.db,worker)["id"],company)
        self.assertFalse(action(self.db,worker,{"action":"status"})[1]["firm"]["owner"])
        self.assertNotIn("members",action(self.db,worker,{"action":"status"})[1]["firm"])
        self.assertEqual(action(self.db,worker,{"action":"invite","company":company,"email":new})[0],403)
        self.assertEqual(stock.archive_action(self.db,worker,{"action":"list","kind":"cut"})[0],200)
        self.assertEqual(action(self.db,owner,{"action":"remove","company":company,"email":worker})[0],200)
        self.assertIsNone(stock.membership(self.db,worker))
        self.assertEqual(stock.archive_action(self.db,worker,{"action":"list","kind":"cut"})[0],403)
        self.assertEqual(stock.update(self.db,worker,company,0,stock.EMPTY)[0],403)
        self.assertEqual(action(self.db,worker,{"action":"accept","company":company})[0],403)
        self.assertEqual(action(self.db,owner,{"action":"leave","company":company})[0],409)
        self.assertEqual(action(self.db,owner,{"action":"invite","company":company,"email":new})[0],200)
        self.assertEqual(action(self.db,owner,{"action":"cancel_invite","company":company,"email":new})[0],200)
        self.assertEqual(action(self.db,new,{"action":"accept","company":company})[0],403)

    def test_existing_firm_requires_leaving_before_accept(self):
        self.db.executemany("INSERT INTO accounts VALUES (?)",[(v,) for v in ("one@gmail.com","two@gmail.com","worker@gmail.com")])
        action=stock.membership_action
        one,two,worker="one@gmail.com","two@gmail.com","worker@gmail.com"
        first=action(self.db,one,{"action":"create","name":"One"})[1]["firm"]["id"]
        second=action(self.db,two,{"action":"create","name":"Two"})[1]["firm"]["id"]
        action(self.db,one,{"action":"invite","company":first,"email":worker})
        action(self.db,worker,{"action":"accept","company":first})
        action(self.db,two,{"action":"invite","company":second,"email":worker})
        self.assertEqual(action(self.db,worker,{"action":"accept","company":second})[0],409)
        self.assertEqual(stock.membership(self.db,worker)["id"],first)
        self.assertEqual(action(self.db,worker,{"action":"leave","company":first})[0],200)
        self.assertEqual(action(self.db,worker,{"action":"accept","company":second})[0],200)
        self.assertEqual(stock.membership(self.db,worker)["id"],second)

    def test_legacy_ownership_and_admin_reassignment(self):
        company=stock.membership(self.db,"a")["id"]
        self.db.execute("DELETE FROM stock_company_owners WHERE company=?",(company,))
        self.assertFalse(stock.management_status(self.db,"a")["firm"]["owner"])
        self.assertFalse(stock.management_status(self.db,"b")["firm"]["owner"])
        stock.appoint_owner(self.db,"a")
        self.assertTrue(stock.management_status(self.db,"a")["firm"]["owner"])
        stock.revoke(self.db,"a")
        self.assertFalse(stock.management_status(self.db,"b")["firm"]["owner"])
        stock.appoint_owner(self.db,"b")
        self.assertTrue(stock.management_status(self.db,"b")["firm"]["owner"])
