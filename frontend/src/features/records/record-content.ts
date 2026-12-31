// 本文に入れた図と写真は、患者のファイルとして保存し、本文の行に「patient-file:番号」と書く（UC-027）
const IMAGE_LINE = /^patient-file:(\d+)$/;

/** 本文を、文章と画像の番号に分ける */
export function parseRecord(content: string) {
  const lines = content.split("\n");
  return {
    text: lines.filter((line) => !IMAGE_LINE.test(line)).join("\n"),
    fileIds: lines.flatMap((line) => Number(IMAGE_LINE.exec(line)?.[1] ?? 0) || []),
  };
}

/** 画像は、文章の後ろにまとめて書く */
export const composeRecord = (text: string, fileIds: number[]) =>
  [...(text ? [text] : []), ...fileIds.map((id) => `patient-file:${id}`)].join("\n");
