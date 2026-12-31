/** 探すときに、空白、全角と半角、ひらがなとカタカナの違いを無視する */
export function normalizeForSearch(text: string) {
  return text
    .normalize("NFKC")
    .toLowerCase()
    .replaceAll(/\s/g, "")
    .replaceAll(/[ぁ-ゖ]/g, (char) => String.fromCharCode(char.charCodeAt(0) + 0x60));
}

export function matchesSearch(keyword: string, ...fields: string[]) {
  return fields.some((field) => normalizeForSearch(field).includes(normalizeForSearch(keyword)));
}
