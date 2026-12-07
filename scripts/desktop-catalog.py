"""Build desktop catalog records from the Android reference tables."""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'app/src/main/java/com/profilkesim/pro'
STRING = r'"(?:[^"\\]|\\.)*"'
TEMASECTIONS = {
    'aldox': ['ALDOKS', 'ASAS_ALDOKS', 'SARAY_ALDOKS', 'ASISTAL_AL45'],
    'c60': ['C60', 'ASAS_RW60', 'SARAY_C60', 'ASISTAL_C60'],
}


def strings(text):
    return [json.loads(item) for item in re.findall(STRING, text)]


def catalog():
    tema = (JAVA / 'TemaCatalog.java').read_text()
    series = dict(re.findall(r'^  ([A-Z][A-Z_0-9]+)\((.*?)(?=^  [A-Z][A-Z_0-9]+\(|^  [a-z])', tema, re.M | re.S))
    joinery = {}
    for kind, selected in TEMASECTIONS.items():
        joinery[kind] = []
        for name in selected:
            entry = series[name]
            label = strings(entry)[0]
            codes = [json.loads(code) for code in re.findall(r'new Profile\(('+STRING+r')', entry)]
            codes += re.findall(r'\bprofile\((\d+),', entry)
            references = set(re.findall(r'\b'+name+r'_[A-Z_]+\b', entry))
            for reference in sorted(references):
                found = re.search(r'\b'+reference+r' = (?:new Profile|profile)\(('+STRING+r'|\d+)', tema)
                if found:
                    code = found.group(1)
                    codes.append(json.loads(code) if code.startswith('"') else code)
            if not codes:
                raise ValueError('Empty drawing catalog: ' + name)
            urls = {'ASAŞ': 'https://www.rescara.com.tr/media/information-center/catalogues/',
                    'Saray': 'https://saray.com/', 'Asistal': 'https://asistal.com/tr/tum-kataloglar'}
            url = urls.get(label.split()[0])
            if url is None:
                url = json.loads(re.search(r'DETAILS = ('+STRING+r')', tema).group(1))
            title = 'Tema · ' + label if name in ('C60', 'ALDOKS') else label.replace(' ', ' · ', 1)
            joinery[kind].append(dict(id=name, title=title, url=url, manual=True, profiles=list(dict.fromkeys(codes))))
    source = (JAVA / 'TamBalkon.java').read_text()

    def array(name):
        return re.search(r'\b'+name+r'\s*=\s*\{(.*?)\};', source, re.S).group(1)

    profiles = []
    for code, name, section, base, offset, quantity, stock in re.findall(
        r'new Profile\(('+STRING+r'),\s*('+STRING+r'),\s*('+STRING+r'),\s*Base\.(\w+),\s*(-?\d+),\s*(\d+),\s*(-?\d+)\)',
        source,
    ):
        profiles.append([json.loads(code), json.loads(name), json.loads(section), base, int(offset), int(quantity), int(stock)])
    if len(profiles) != 23:
        raise ValueError('Tambalkon profile table changed.')
    guide_source = (JAVA / 'UsageGuide.java').read_text()
    guide = [[folder, *strings(values)] for folder, values in re.findall(
        r'Folder\.(\w+),\s*('+STRING+r'\s*,\s*'+STRING+r'\s*,\s*'+STRING+r')', guide_source)]
    main = (JAVA / 'MainActivity.java').read_text()
    manuals = {}
    for label, begin, end, use_alerts in [
        ('Somfy RTS', 'button("Somfy RTS"', 'button("Mosel motor', True),
        ('Mosel', 'button("Mosel motor', 'private static final String ALBERT_MOTOR', False),
        ('Albert Genau · Eski motor', 'button("albertgenau eski motor', 'button("Albert Genau – Güncel', False),
        ('Albert Genau · Güncel motor', 'button("Albert Genau – Güncel', 'private void motorGuideTopic', False),
    ]:
        block = main.split(begin, 1)[1].split(end, 1)[0]
        if use_alerts:
            entries = [(json.loads(t), json.loads(s).splitlines()) for t, s in re.findall(
                r'\.setTitle\(('+STRING+r')\)\.setMessage\(('+STRING+r')\)', block)]
        else:
            entries = [(items[0], items[1:]) for body in re.findall(
                r'motorGuideTopic\(('+STRING+r'(?:\s*,\s*'+STRING+r')+)\);', block) if (items := strings(body))]
        if not entries:
            raise ValueError('Empty motor guide: ' + label)
        manuals[label] = entries
    return dict(joinery=joinery, guide=guide, motors=manuals, tam=dict(
        profiles=profiles, colors=strings(array('COLORS')), swatches=['#'+value for value in re.findall(r'0xff([a-f0-9]{6})', array('SWATCHES'))],
        motors=strings(array('MOTORS')), glasses=strings(array('GLASS_NAMES')), glassTypes=strings(array('GLASS_TYPES')),
        glassOffsets=[int(v) for v in re.findall(r'\d+', array('GLASS_HEIGHT_OFFSETS'))], accessories=strings(array('ACCESSORIES'))))


if __name__ == '__main__':
    if len(sys.argv) == 3 and sys.argv[1] == '--dealer-verifier':
        value = re.search(r'FOLDER_GATE_SHA256[^\n]*?([a-f0-9]{64})', (ROOT / 'app/build.gradle').read_text()).group(1)
        Path(sys.argv[2]).write_text(value+'\n', encoding='ascii')
    else:
        data = catalog()
        private = {'tam': data.pop('tam'), 'motors': {}}
        for label in list(data['motors']):
            if label.startswith('Albert'):
                private['motors'][label] = data['motors'].pop(label)
        if len(sys.argv) == 3 and sys.argv[1] == '--dealer-catalog':
            Path(sys.argv[2]).write_text(json.dumps(private, ensure_ascii=False)+'\n', encoding='utf-8')
        else:
            Path(sys.argv[1]).write_text('const ProfilXDesktopCatalog = '+json.dumps(data, ensure_ascii=False)+';\n', encoding='utf-8')
