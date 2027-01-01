"""「留意事項について」（通知の別添 1）の文字から、区分ごとの段落を取り出す"""
import re, unicodedata
HEAD = re.compile(r'^([A-Z]\d{3}(?:[-―－]\d+)*)(?:から[A-Z]\d{3}.*まで|、[A-Z]\d{3}.*?)?\s+(\S.*)$')
PARA = re.compile(r'^\((\d+)\)\s')

def read(path):
    """[(区分番号か「B通則」など, 段落の文)]"""
    out, section, text, chapter = [], None, '', ''
    def flush():
        nonlocal text
        if section and text: out.append((section, re.sub(r'\s+', '', text)))
        text = ''
    for raw in open(path, encoding='utf8'):
        line = unicodedata.normalize('NFKC', raw).strip()
        if not line or line.startswith('===') or re.match(r'^-?\s*\d+\s*-?$', line): continue
        h = HEAD.match(line)
        if h and not re.search(r'[。、]$|に掲げる|を算定', line):
            flush(); section = re.sub('[―－]', '-', h.group(1)); continue
        if re.match(r'^<?通則>?$', line.replace('<', '').replace('>', '')): flush(); section = '通則'; continue
        m = re.match(r'^第(\d+)[部節款]\s+(\S+)$', line)
        if m: flush(); section = '見出し ' + line; continue
        if PARA.match(line) or re.match(r'^\d+\s+\S', line) and section and section.startswith(('通則', '見出し')): flush()
        text += line
    flush(); return out
