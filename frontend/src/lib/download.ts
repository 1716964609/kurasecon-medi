/** 表を CSV で保存する */
export function downloadCsv(fileName: string, rows: (string | number)[][]) {
  const quote = (value: string | number) => `"${String(value).replaceAll('"', '""')}"`;
  downloadCsvText(fileName, rows.map((row) => row.map(quote).join(",")).join("\r\n"));
}

/** Excel で文字が化けないように BOM を付ける */
export function downloadCsvText(fileName: string, csv: string) {
  downloadText(fileName, `\uFEFF${csv}`, "text/csv");
}

export function downloadText(fileName: string, text: string, type = "text/plain") {
  const url = URL.createObjectURL(new Blob([text], { type }));
  downloadFrom(url, fileName);
  URL.revokeObjectURL(url);
}

/** この場所にあるファイルを、名前を付けて保存する */
export function downloadFrom(url: string, fileName: string) {
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  link.click();
}
