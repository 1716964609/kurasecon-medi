/** ページごと読み直して移る。前の人や、ほかの医療機関で見ていた内容をメモリに残さない（NFR-021） */
export function openFresh(path: string) {
  location.assign(path);
}
