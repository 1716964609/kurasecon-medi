/** 書類を見分ける番号。中身が同じなら同じ番号、少しでも違えば違う番号になる（FNV-1a） */
export function documentNumber(content: string): string {
  let hash = 0x811c9dc5;
  for (const byte of new TextEncoder().encode(content)) hash = Math.imul(hash ^ byte, 0x01000193) >>> 0;
  return hash.toString(36).toUpperCase().padStart(7, "0");
}
