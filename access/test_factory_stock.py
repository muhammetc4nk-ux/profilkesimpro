import unittest
import sqlite3
import json
import copy
import base64
import company_stock as stock

class FactoryStockTest(unittest.TestCase):
    def setUp(self):
        self.db=sqlite3.connect(":memory:")
        self.db.row_factory=sqlite3.Row
        self.db.execute("CREATE TABLE accounts(email TEXT PRIMARY KEY)")
        for sql in stock.SCHEMA:self.db.execute(sql)
        for email in ("owner@gmail.com","worker@gmail.com","outsider@gmail.com"):
            self.db.execute("INSERT INTO accounts VALUES (?)",(email,))
        stock.assign(self.db,"owner@gmail.com","Factory A")
        stock.assign(self.db,"worker@gmail.com","Factory A")
        stock.assign(self.db,"outsider@gmail.com","Factory B")
        self.company=stock.membership(self.db,"owner@gmail.com")["id"]
    def current(self):
        row=stock.membership(self.db,"owner@gmail.com")
        return row["revision"],json.loads(row["payload"])
    def group(self):
        return dict(id="g1",brand="Albert",system="Twin",code="B15083",name="Yan dikme",color="Ham",rack="A01",qty=0,photo=base64.b64encode(b"\xff\xd8\xff\xd9").decode(),note="")
    def job(self):
        return dict(id="j1",brand="Albert",system="Twin",code="B15083",name="Yan dikme",color="Ham",rack="A01",customer="Müşteri",worker="worker@gmail.com",length=23200,qty=2,done=0,angle="0 / 0",stage="Bekliyor",updated_by="")
    def create(self):
        rev,d=self.current()
        d["factory"]={"groups":[self.group()],"jobs":[self.job()]}
        return stock.update(self.db,"owner@gmail.com",self.company,rev,d,"factory")
    def test_owner_and_actor(self):
        code,res=self.create()
        self.assertEqual(code,200)
        self.assertEqual(res["stock"]["factory"]["jobs"][0]["updated_by"],"owner@gmail.com")
        rev,d=self.current()
        d["factory"]["jobs"][0].update(done=1,stage="Kesim")
        code,res=stock.update(self.db,"worker@gmail.com",self.company,rev,d,"factory")
        self.assertEqual(code,200)
        self.assertEqual(res["stock"]["factory"]["jobs"][0]["updated_by"],"worker@gmail.com")
    def test_old_client_and_conflict(self):
        self.create()
        rev,d=self.current()
        original=copy.deepcopy(d["factory"])
        del d["factory"]
        code,res=stock.update(self.db,"worker@gmail.com",self.company,rev,d)
        self.assertEqual(code,200)
        self.assertEqual(res["stock"]["factory"],original)
        self.assertEqual(stock.update(self.db,"worker@gmail.com",self.company,rev,d)[0],409)
        self.assertEqual(stock.update(self.db,"outsider@gmail.com",self.company,rev,d)[0],403)
    def test_worker_cannot_create_or_reassign(self):
        self.create()
        rev,d=self.current()
        d["factory"]["jobs"][0]["worker"]="owner@gmail.com"
        with self.assertRaises(ValueError):stock.update(self.db,"worker@gmail.com",self.company,rev,d,"factory")
        rev,d=self.current()
        d["factory"]["jobs"].append(dict(self.job(),id="j2"))
        with self.assertRaises(ValueError):stock.update(self.db,"worker@gmail.com",self.company,rev,d,"factory")
    def test_group_photo_and_job_validation(self):
        g=self.group()
        g["photo"]="invalid!"
        with self.assertRaises(ValueError):stock.validate_factory({"groups":[g],"jobs":[]})
        j=self.job()
        j["stage"]="Tamamlandı"
        with self.assertRaises(ValueError):stock.validate_factory({"groups":[],"jobs":[j]})
    def test_unknown_group_is_not_stock(self):
        _,res=self.create()
        self.assertEqual(res["stock"]["pieces"],[])
        self.assertEqual(res["stock"]["factory"]["groups"][0]["qty"],0)
    def test_regular_write_cannot_change_factory(self):
        self.create()
        rev,d=self.current()
        d["factory"]["jobs"][0]["done"]=1
        with self.assertRaises(ValueError):stock.update(self.db,"owner@gmail.com",self.company,rev,d)

if __name__=="__main__":unittest.main()
