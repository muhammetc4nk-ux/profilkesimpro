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
