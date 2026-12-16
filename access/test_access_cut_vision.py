import unittest
from server import validate_cut_output

class LogikalScanTest(unittest.TestCase):
    def document(self, rows):
        return validate_cut_output({'summary':'', 'document':{'format':'logikal','page':2,'pages':4,'reference':'000348'},'rows':rows})
    def test_piece_labels_not_quantity_or_code(self):
        rows = [
            dict(code='T116F16', name='Kasa Profili', length_tenths_mm=24950, quantity=1, position='003', left_angle=45, right_angle=45),
            dict(code='T116F16', name='Kasa Profili', length_tenths_mm=24600, quantity=1, position='004', left_angle=45, right_angle=45),
            dict(code='003', name='003', length_tenths_mm=12000, quantity=1, position=''),
        ]
        result=self.document(rows)
        self.assertEqual([r['position'] for r in result['rows']], ['003','004','003'])
        self.assertEqual([r['code'] for r in result['rows']], ['T116F16','T116F16',''])
        self.assertEqual([r['quantity'] for r in result['rows']], [1,1,1])
        self.assertEqual(result['document']['reference'],'000348')
    def test_headerless_segment_is_retained_without_guessing(self):
        row = dict(code='', name='', position='002', length_tenths_mm=23950, quantity=1, continuation=True)
        result=self.document([row])['rows'][0]
        self.assertTrue(result['continuation'])
        self.assertEqual(result['code'],'')
        self.assertEqual(result['position'],'002')
    def test_missing_position_stays_empty(self):
        result=self.document([dict(code='T64F07', name='Kasa Profili', length_tenths_mm=14850, quantity=4, position='')])['rows'][0]
        self.assertEqual(result['position'],'')
    def test_other_document_uses_regular_codes(self):
        result=validate_cut_output({'summary':'','rows':[dict(code='001',name='Kasa',position='P1',length_tenths_mm=10000,quantity=1)]})
        self.assertEqual(result['rows'][0]['code'],'001')
        self.assertEqual(result['rows'][0]['position'],'P1')
