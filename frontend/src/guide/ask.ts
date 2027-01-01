import { articleOf, guideOf } from "./index";
import type { Role } from "./types";

export const MAX_QUESTION_LENGTH = 200;

export type GuideAnswer =
  /** 手引きに書いてあった。sources は、もとにした説明 */
  | { kind: "見つかった"; text: string; sources: string[]; by: "AI" | "検索" | "上限で検索" }
  /** near は、近いかもしれない説明 */
  | { kind: "書いていない"; near: string[] }
  /** 診断、治療、薬の量など、人が決めること（C-005） */
  | { kind: "医療の判断" }
  /** 患者を見分けられる内容が入っている */
  | { kind: "患者の情報" };

const PEOPLE =
  /(患者|看護師|薬剤師|技師|療法士|栄養士|医師|先生|職員|事務|新人|家族|皆|みな|お子|子ども|担当|相手|本人|お?客|業者|他院|病院|赤ちゃん|妊婦|高齢者|外国人|どなた|たく|じゅうぶ|十分)$/;

/** 患者の氏名、番号、生年月日と思われるものが入っているか */
export function hasPatientData(question: string) {
  const text = question.normalize("NFKC");
  if (/\d{5,}/.test(text) || /\d{2,4}-\d{2,4}-\d{3,4}/.test(text)) return true;
  if (/(明治|大正|昭和|平成|令和)\s*(\d+|元)年\s*\d+月\s*\d+日/.test(text)) return true;
  if (/(19|20)\d{2}\s*[年/.-]\s*\d{1,2}\s*[月/.-]\s*\d{1,2}/.test(text)) return true;
  return [...text.matchAll(/([一-龠々ァ-ヶー]{1,8})(さん|様|氏|くん|ちゃん)/g)].some(([, name]) => !PEOPLE.test(name));
}

const MEDICAL = [
  /(何|どのくらい|どれくらい|いくつ|どれだけ).{0,4}(mg|ミリ|ml|錠|単位|グラム)/i,
  /(mg|ミリグラム|用量|投与量|薬の量).{0,12}(正しい|適切|多い|少ない|増や|減ら|いくら|どのくらい|どれくらい|何)/i,
  /(投与|処方|使用|併用|中止|注射|点滴|輸血|手術|退院|帰宅|飲ませ|飲んで|食べ(させ)?)(し|さ)?(せ)?(て|ても|で|でも)(も)?(いい|よい|良い|大丈夫|かまわない|問題)/,
  /飲み合わせ|相互作用|副作用|禁忌|鑑別|トリアージ|緊急度|重症度は/,
  /(何の|どの)(病気|薬|検査|治療)(が|を|で|か)/,
  /(どんな|何という|なんという)(病気|病名|診断)/,
  /(診断|治療法|治療方針)(は|を)(教え|どう|何|決め)/,
  /(熱|発熱|血圧|脈|脈拍|SpO2|サチュレーション|呼吸|意識|けいれん|痛み|出血|嘔吐|発疹|胸痛|急変).{0,14}(どうすれ|どうしたら|どうしよう|どう対応|大丈夫|危険|危ない|下がらない|止まらない|下がって|おかしい|苦し|なくな)/i,
];

export const asksForMedicalJudgement = (question: string) =>
  MEDICAL.some((pattern) => pattern.test(question.normalize("NFKC")));

/** 送る前にも、受け取った後にも確かめる。引っかかったものは、AI に送らない */
export function refuseQuestion(question: string): GuideAnswer | null {
  if (hasPatientData(question)) return { kind: "患者の情報" };
  if (asksForMedicalJudgement(question)) return { kind: "医療の判断" };
  return null;
}

/** 手引きで分からなかったときに、聞く相手 */
export const whoToAsk = (role: Role | undefined) =>
  role ? guideOf(role).ask : [{ trouble: "仕事の進めかた", to: "その日の責任者" }];

export const sourcesOf = (slugs: string[]) => slugs.flatMap((slug) => articleOf(slug) ?? []);
