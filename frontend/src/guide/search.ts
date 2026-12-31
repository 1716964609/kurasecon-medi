import { ARTICLES } from "./index";
import type { Article, Role } from "./types";

/** ふだんの言い方と、画面の言葉の違い。左の言葉で聞かれたら、右の言葉でも探す */
const SYNONYMS: [RegExp, string][] = [
  [/カルテ/, "診療録"],
  [/受付|受け付け|窓口/, "受け付ける 窓口"],
  [/カードリーダー|顔認証/, "保険の資格 機器の故障 カードで受付"],
  [/レントゲン|エックス線|CT|MRI/i, "撮影 照射"],
  [/採血|血液検査|尿検査|検査値/, "検体検査 検査の結果"],
  [/点滴/, "注射"],
  [/キャンセル|取消|取り消/, "取り消す"],
  [/やり直|間違え|ミス/, "間違えて 直す"],
  [/お金|代金|支払|払え|払わ/, "領収 支払"],
  [/おつり|つり銭|返金/, "領収 受け取った額"],
  [/未払/, "未収"],
  [/高額療養|限度額/, "限度額 自己負担の上限"],
  [/生活保護|生保|難病|助成/, "公費 助成"],
  [/ひき逃げ|当て逃げ|はねられ/, "交通事故 相手の有無"],
  [/(二|2|複数).{0,3}診療科/, "二つの診療科"],
  [/締め切り|締切|間に合わ/, "締切 期限"],
  [/ほかの病院でも|掛け持ち|兼務/, "医療機関を選び直す"],
  [/保険証|マイナ/, "保険の資格 保険証 マイナンバーカード"],
  [/病名/, "傷病名"],
  [/ベッド|空床/, "病床 病室 空き"],
  [/部屋/, "病室 転室"],
  [/バイタル|体温|血圧|検温/, "バイタルサイン"],
  [/入れない|入れなく|ロック|サインイン/, "ログイン ロック"],
  [/新人|入職|アカウント/, "職員を招待"],
  [/退職/, "退職 アカウント"],
  [/部屋.*(移|変)|引っ越/, "転室 移る"],
  [/届出|届け出/, "届け出る 届出"],
  [/バーコード/, "リストバンド 注射ラベル"],
  [/自賠責|事故/, "交通事故 保険会社"],
  [/休み|祝日/, "祝日"],
  [/お薬手帳/, "お薬手帳 領収"],
  [/リハ/, "リハビリ"],
  [/献立|ごはん|食事/, "食事"],
  [/差し戻/, "返戻"],
  [/査定/, "減点"],
  [/ショートカット|キーボード/, "キーボード"],
];

const normalize = (text: string) => text.normalize("NFKC").toLowerCase();

/** 聞き方の決まり文句。何について聞いているかを表さないので、比べる前に外す */
const PHRASES =
  /の(仕方|しかた)|(仕方|しかた|やり方|やりかた|方法|手順)|を?教えて|(どう|何を|なに)(すれば|したら|する)?|したい(です)?|(て|で)ください|について|ですか|ますか/g;

/** 日本語は単語で区切られないので、続いた 2 文字ずつに分けて比べる。ひらがなだけの組は、意味が薄いので使わない */
function pairs(text: string) {
  const found = new Set<string>();
  for (const part of normalize(text).split(/[^\p{L}\p{N}ー]+/u)) {
    for (let i = 0; i + 2 <= part.length; i++) {
      const pair = part.slice(i, i + 2);
      if (!/^[ぁ-ん]+$/.test(pair)) found.add(pair);
    }
  }
  return found;
}

const FIELDS: [weight: number, read: (article: Article) => string][] = [
  [4, (article) => article.title],
  [2, (article) => (article.troubles ?? []).map((trouble) => trouble.when).join("\n")],
  [1.5, (article) => article.lead],
  [
    1,
    (article) =>
      [
        ...article.steps,
        ...(article.notes ?? []),
        ...(article.next ?? []).map((next) => next.what),
        ...(article.troubles ?? []).map((trouble) => trouble.then),
      ].join("\n"),
  ],
];

const INDEX = ARTICLES.map((article) => ({
  article,
  fields: FIELDS.map(([weight, read]) => ({ weight, pairs: pairs(read(article)) })),
}));

/** 多くの説明に出る組ほど、軽く数える */
const RARITY = new Map<string, number>();
for (const { fields } of INDEX) {
  for (const pair of new Set(fields.flatMap((field) => [...field.pairs]))) {
    RARITY.set(pair, (RARITY.get(pair) ?? 0) + 1);
  }
}
const ALL_TEXT = normalize(ARTICLES.flatMap((article) => FIELDS.map(([, read]) => read(article))).join("\n"));
/** 珍しい組ほど重い。「変え」のように送りがなが入る組は、何の話かを表しにくいので軽くする */
const rarity = (pair: string) =>
  Math.log(1 + ARTICLES.length / (RARITY.get(pair) ?? 0.5)) * (/[ぁ-ん]/.test(pair) ? 0.6 : 1);

export type Found = { article: (typeof ARTICLES)[number]; score: number; coverage: number };

/** 近い順に返す。coverage は、聞かれた言葉のうち、その説明に出てくる割合 */
export function searchArticles(question: string, { role, screenId }: { role?: Role; screenId?: string } = {}): Found[] {
  const asked = pairs(question.replace(PHRASES, " "));
  const related = pairs(SYNONYMS.flatMap(([word, others]) => (word.test(question) ? [others] : [])).join(" "));
  const words = [...new Set([...asked, ...related])];
  if (words.length === 0) return [];
  const total = [...asked].reduce((sum, pair) => sum + rarity(pair), 0) || 1;

  return INDEX.map(({ article, fields }) => {
    let score = 0;
    let covered = 0;
    for (const pair of words) {
      const best = Math.max(0, ...fields.map((field) => (field.pairs.has(pair) ? field.weight : 0)));
      if (best === 0) continue;
      score += best * rarity(pair);
      if (asked.has(pair) || related.has(pair)) covered += rarity(pair);
    }
    if (role && article.who.includes(role)) score *= 1.15;
    if (screenId && article.screens.includes(screenId)) score *= 1.1;
    return { article, score: score / Math.sqrt(words.length), coverage: Math.min(1, covered / total) };
  })
    .filter((found) => found.score > 0)
    .sort((a, b) => b.score - a.score);
}

/** 答えとして出せる近さと、「近いかもしれない」として題名だけを出す近さ。代表的な質問で確かめて決めた */
const isAnswer = ({ score, coverage }: Found) =>
  (score >= 5.8 && coverage >= 0.2) || (score >= 4.5 && coverage >= 0.75);
const isNear = ({ score, coverage }: Found) => score >= 3 && coverage >= 0.35;

/** 手引きに一度も出てこない、カタカナと英字の言葉があるか。例：「Wi-Fi のパスワード」 */
const hasUnknownWord = (question: string) =>
  (normalize(question).match(/[ァ-ヶー]{4,}|[a-z][a-z-]{2,}/g) ?? []).some(
    (word) => !ALL_TEXT.includes(word) && !SYNONYMS.some(([known]) => known.test(word)),
  );

/** 質問への答えに使える説明と、近いかもしれない説明。手引きに書いていないことを聞かれたら、answers は空になる */
export function findAnswers(question: string, context: { role?: Role; screenId?: string } = {}) {
  if (hasUnknownWord(question)) return { answers: [], near: [] };
  const found = searchArticles(question, context);
  return { answers: found.filter(isAnswer), near: found.filter((one) => !isAnswer(one) && isNear(one)) };
}
