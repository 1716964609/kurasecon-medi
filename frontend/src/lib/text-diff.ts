export type DiffPart = { kind: "同じ" | "足した" | "消した"; text: string };

const segmenter = new Intl.Segmenter("ja", { granularity: "word" });
const wordsOf = (text: string) => Array.from(segmenter.segment(text), ({ segment }) => segment);

/** これより大きい比べ方はせず、変わった範囲をまとめて入れ替えとして示す */
const MAX_CELLS = 4_000_000;

/** 二つの文章を、単語ごとに比べる */
export function diffText(before: string, after: string): DiffPart[] {
  const a = wordsOf(before);
  const b = wordsOf(after);
  let start = 0;
  while (start < a.length && start < b.length && a[start] === b[start]) start++;
  let end = 0;
  while (end < a.length - start && end < b.length - start && a.at(-1 - end) === b.at(-1 - end)) end++;

  const parts: DiffPart[] = [];
  const add = (kind: DiffPart["kind"], words: string[]) => {
    const text = words.join("");
    const last = parts.at(-1);
    if (last?.kind === kind) last.text += text;
    else if (text) parts.push({ kind, text });
  };
  add("同じ", a.slice(0, start));
  compare(a.slice(start, a.length - end), b.slice(start, b.length - end), add);
  add("同じ", a.slice(a.length - end));
  return parts;
}

/** 同じ単語が最も多く残る並べ方を選ぶ（最長共通部分列） */
function compare(a: string[], b: string[], add: (kind: DiffPart["kind"], words: string[]) => void) {
  if (a.length * b.length > MAX_CELLS) {
    add("消した", a);
    add("足した", b);
    return;
  }
  const width = b.length + 1;
  const length = new Uint16Array((a.length + 1) * width);
  for (let i = a.length - 1; i >= 0; i--) {
    for (let j = b.length - 1; j >= 0; j--) {
      length[i * width + j] =
        a[i] === b[j]
          ? length[(i + 1) * width + j + 1] + 1
          : Math.max(length[(i + 1) * width + j], length[i * width + j + 1]);
    }
  }
  let i = 0;
  let j = 0;
  while (i < a.length || j < b.length) {
    if (i < a.length && j < b.length && a[i] === b[j]) {
      add("同じ", [a[i]]);
      i++;
      j++;
    } else if (j >= b.length || (i < a.length && length[(i + 1) * width + j] >= length[i * width + j + 1])) {
      add("消した", [a[i]]);
      i++;
    } else {
      add("足した", [b[j]]);
      j++;
    }
  }
}
