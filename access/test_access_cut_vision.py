import unittest
from server import validate_cut_output, cut_detail_images, scan_cut_photo, angle_review_targets, apply_angle_review
from unittest.mock import patch
from io import BytesIO
from PIL import Image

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
    def test_each_end_is_preserved_even_if_opposite_is_missing_or_zero(self):
        base = dict(code='T116F16', name='Kasa Profili', position='003', length_tenths_mm=24950, quantity=1)
        rows = self.document([dict(base, left_angle=0, right_angle=None),
                              dict(base, left_angle=None, right_angle=-19),
                              dict(base, left_angle=45, right_angle=20),
                              dict(base, left_angle=999, right_angle=0)])['rows']
        self.assertEqual([(r['left_angle'],r['right_angle']) for r in rows],
                         [(0,None),(None,-19),(45,20),(None,0)])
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

class LogikalGroupedHeaderTest(unittest.TestCase):
    def group(self, code, name, top, bottom, continuation=False):
        return dict(code=code, name=name, manufacturer='ASAŞ', system='',
                    top=top, bottom=bottom, continuation=continuation)
    def row(self, group, y, position='003', code='T116V02', name='Kanat Profili'):
        return dict(group_index=group, position_box=[y, 180, y+6, 220],
                    code=code, name=name, position=position, length_tenths_mm=24950,
                    quantity=1, section_box=[y, 75, y+20, 120])
    def scan(self, groups, rows):
        return validate_cut_output(dict(summary='', document=dict(format='logikal'),
                                        profile_groups=groups, rows=rows))['rows']
    def test_headings_are_authoritative_not_per_piece_guesses(self):
        groups = [self.group('T116F03','Kasa Profili',200,300),
                  self.group('T116F16','Kasa Profili',300,480),
                  self.group('T116V02','Kanat Profili',480,650),
                  self.group('T64F07','Kasa Profili',650,800)]
        rows = self.scan(groups, [self.row(0,240), self.row(1,370,'004','004','004'),
                                  self.row(2,550,'003','T64F07','Kasa Profili'),
                                  self.row(3,720,'002')])
        self.assertEqual([(r['code'],r['name'],r['position']) for r in rows],
                          [('T116F03','Kasa Profili','003'),('T116F16','Kasa Profili','004'),
                           ('T116V02','Kanat Profili','003'),('T64F07','Kasa Profili','002')])
        self.assertTrue(all(r['section_box'] is None for r in rows))
        self.assertTrue(all(r['quantity']==1 for r in rows))
    def test_index_geometry_conflict_requires_manual_review(self):
        groups = [self.group('T116F16','Kasa Profili',200,400),
                  self.group('T116V02','Kanat Profili',400,650)]
        row = self.scan(groups,[self.row(0,500)])[0]
        self.assertEqual((row['code'],row['name'],row['position']), ('','','003'))
        self.assertIn('doğrulanamadı',row['note'])
        self.assertIsNone(row['section_box'])
        self.assertFalse(row['continuation'])
    def test_ambiguous_or_overlapping_headers_are_not_inherited(self):
        groups = [self.group('T116F16','Kasa Profili',200,500),
                  self.group('T116V02','Kanat Profili',400,650)]
        self.assertEqual(self.scan(groups,[self.row(1,450)])[0]['code'],'')
        self.assertEqual(self.scan([self.group('003','Kasa Profili',200,500)],
                                   [self.row(0,450)])[0]['code'],'')
    def test_continuation_is_previous_page_only(self):
        groups = [self.group('','','200',300,True)]
        self.assertFalse(self.scan(groups,[self.row(0,240)])[0]['continuation'])
        groups = [self.group('','',200,300,True), self.group('','',300,500,True)]
        rows = self.scan(groups,[self.row(0,240),self.row(1,400)])
        self.assertTrue(rows[0]['continuation'])
        self.assertFalse(rows[1]['continuation'])
    def test_missing_position_never_generated_from_a_confused_code(self):
        row = self.scan([self.group('T64F07','Kasa Profili',200,500)],
                        [self.row(0,450,'','003','003')])[0]
        self.assertEqual(row['code'],'T64F07')
        self.assertEqual(row['position'],'')
    def test_one_invalid_group_does_not_erase_valid_groups(self):
        groups = [self.group('T116F16','Kasa Profili',200,400),
                  self.group('T116V02','Kanat Profili',450,430),
                  self.group('T64F07','Kasa Profili',500,650)]
        rows = self.scan(groups,[self.row(0,240),self.row(2,550),self.row(1,450)])
        self.assertEqual([r['code'] for r in rows],['T116F16','T64F07',''])
    def test_missing_index_recovers_unique_band(self):
        row = self.scan([self.group('T64F07','Kasa Profili',200,500)],
                        [self.row(None,450)])[0]
        self.assertEqual(row['code'],'T64F07')
    def test_continuation_only_page_retains_identity_link(self):
        row = self.row(None,350,position='001',code='',name='')
        row['continuation'] = True
        result = validate_cut_output(dict(summary='', document=dict(format='logikal',page=3,pages=4,reference='0000000348'),
                                          profile_groups=[], rows=[row]))['rows'][0]
        self.assertTrue(result['continuation'])
        self.assertEqual(result['code'],'')
        self.assertEqual(result['position'],'001')

class CutAngleZoomTest(unittest.TestCase):
    def test_bands_cover_same_page_with_overlap_and_enlarge(self):
        original = Image.new('RGB', (693,1536), 'white')
        buf=BytesIO()
        original.save(buf,'JPEG')
        bands=cut_detail_images(buf.getvalue())
        self.assertEqual([(a,b) for a,b,_ in bands],[(0,310),(230,560),(480,810),(730,1000)])
        for a,b,data in bands:
            with Image.open(BytesIO(data)) as zoom:
                self.assertGreater(zoom.width,693)
                self.assertLessEqual(max(zoom.size),2400)
    def test_multi_image_request_preserves_original_and_single_call(self):
        buf=BytesIO()
        Image.new('RGB',(693,1536),'white').save(buf,'JPEG')
        photo=buf.getvalue()
        with patch('server.gemini_inline', return_value={'summary':'','rows':[]}) as call:
            scan_cut_photo(photo,'fake-test-key')
        call.assert_called_once()
        self.assertEqual(call.call_args.args[0],photo)
        self.assertEqual(len(call.call_args.kwargs['detail_images']),4)
        self.assertIn('not additional pages',call.call_args.args[3])
    def test_invalid_image_has_no_extra_tiles(self):
        self.assertEqual(cut_detail_images(b'not a photo'),[])

class CutAngleEvidenceTest(unittest.TestCase):
    def row(self, **kw):
        base=dict(code='25G37',name='Cam Çıtası', position='004',length_tenths_mm=23940,quantity=1,
                 position_box=[500,110,506,130],left_angle=None,right_angle=None,
                 left_end_evidence='square_outline',right_end_evidence='unknown')
        base.update(kw)
        return base
    def result(self,*rows):
        return validate_cut_output(dict(summary='',document=dict(format='logikal'),rows=list(rows)))
    def test_square_outline_only_on_exact_located_cut_and_printed_zero_preserved(self):
        rows=self.result(self.row(right_angle=0,right_end_evidence='printed'),
                         self.row(position_box=None),self.row(left_end_evidence='unknown'))['rows']
        self.assertEqual([(r['left_angle'],r['right_angle']) for r in rows],[(90,0),(None,None),(None,None)])
        self.assertIn('düz uç',rows[0]['note'])
    def test_review_keeps_printed_and_corrects_outline_if_label_visible(self):
        result=self.result(self.row(right_angle=45,right_end_evidence='printed'))
        target=angle_review_targets(result)
        answer=self.row(index=0,left_angle=19,left_end_evidence='printed',right_angle=20,right_end_evidence='printed')
        apply_angle_review(result,dict(rows=[answer]),target)
        self.assertEqual((result['rows'][0]['left_angle'],result['rows'][0]['right_angle']),(19,45))
        self.assertNotIn('90°:',result['rows'][0]['note'])
    def test_review_rejects_neighbor_and_duplicate_index(self):
        result=self.result(self.row(left_end_evidence='unknown'))
        target=angle_review_targets(result)
        valid=self.row(index=0,left_angle=19,left_end_evidence='printed')
        wrong=dict(valid,position_box=[550,110,556,130])
        apply_angle_review(result,dict(rows=[wrong]),target)
        self.assertIsNone(result['rows'][0]['left_angle'])
        apply_angle_review(result,dict(rows=[valid,valid]),target)
        self.assertIsNone(result['rows'][0]['left_angle'])
    def test_review_does_not_match_repeated_unlocated_identical_lengths(self):
        result=self.result(self.row(position_box=None),self.row(position_box=None))
        target=angle_review_targets(result)
        apply_angle_review(result,dict(rows=[self.row(index=0,left_angle=19,left_end_evidence='printed')]),target)
        self.assertIsNone(result['rows'][0]['left_angle'])
    def test_review_recovers_missing_position_and_both_angles(self):
        result=self.result(self.row(position='',left_end_evidence='unknown'))
        target=angle_review_targets(result)
        self.assertEqual(len(target),1)
        answer=self.row(index=0,position='002',left_angle=0,right_angle=45,
                        left_end_evidence='printed',right_end_evidence='printed')
        apply_angle_review(result,dict(rows=[answer]),target)
        self.assertEqual((result['rows'][0]['position'],result['rows'][0]['left_angle'],result['rows'][0]['right_angle']),('002',0,45))
    def test_missing_position_rejects_unlocated_repeated_lengths(self):
        result=self.result(self.row(position='',position_box=None),self.row(position='003',position_box=None))
        target=angle_review_targets(result)
        apply_angle_review(result,dict(rows=[self.row(index=0,position='002',left_angle=0,left_end_evidence='printed')]),target)
        self.assertEqual(result['rows'][0]['position'],'')
    def test_angle_review_only_once_and_failure_keeps_first_scan(self):
        buf=BytesIO()
        Image.new('RGB',(693,1536),'white').save(buf,'JPEG')
        first=dict(summary='',document=dict(format='logikal'),rows=[self.row(right_angle=45,right_end_evidence='printed')])
        with patch('server.gemini_inline',side_effect=[first,OSError('timeout')]) as call:
            result=scan_cut_photo(buf.getvalue(),'fake-test-key')
        self.assertEqual(call.call_count,2)
        self.assertEqual((result['rows'][0]['left_angle'],result['rows'][0]['right_angle']),(90,45))


class CutScanCacheTest(unittest.TestCase):
    def test_cache_is_account_mode_and_photo_scoped(self):
        from server import cut_cache_get, cut_cache_put, cut_cache_key, CUT_SCAN_CACHE
        CUT_SCAN_CACHE.clear()
        key=cut_cache_key("one@example.test","cut",b"image")
        full={"rows":[dict(code="25G12",name="Cam Çıtası",length_tenths_mm=22770,quantity=1,
                           position="002",left_angle=0,right_angle=0)]}
        cut_cache_put(key,full,b"complete")
        self.assertEqual(cut_cache_get(key),b"complete")
        self.assertIsNone(cut_cache_get(cut_cache_key("two@example.test","cut",b"image")))
        self.assertIsNone(cut_cache_get(cut_cache_key("one@example.test","auto",b"image")))
        self.assertIsNone(cut_cache_get(cut_cache_key("one@example.test","cut",b"other")))
    def test_partial_result_not_cached(self):
        from server import cut_cache_get, cut_cache_put, cut_cache_key
        key=cut_cache_key("one@example.test","cut",b"partial")
        cut_cache_put(key,{"rows":[dict(code="25G12",name="Cam",length_tenths_mm=22770,
                         quantity=1,position="002",left_angle=None,right_angle=0)]},b"partial")
        self.assertIsNone(cut_cache_get(key))
