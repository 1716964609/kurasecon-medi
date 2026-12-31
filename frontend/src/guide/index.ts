import { ARTICLES_BY_AREA } from "./articles";
import { ROLE_GUIDES } from "./roles";
import { AREAS, type AreaId, type Article, type Role, type RoleGuide } from "./types";

export type { Article, Role, RoleGuide } from "./types";
export { AREAS, ROLES } from "./types";
export { openableScreen, screenAt, SCREENS } from "./screens";

/** 使い方の説明の全部。ヘルプセンター、画面の中の手引き、AI の答えは、どれもここから作る */
export const ARTICLES: (Article & { area: AreaId })[] = AREAS.flatMap(({ id }) =>
  ARTICLES_BY_AREA[id].map((article) => ({ ...article, area: id })),
);

const BY_SLUG = new Map(ARTICLES.map((article) => [article.slug, article]));
export const articleOf = (slug: string) => BY_SLUG.get(slug);

/** 手引きの中から指す説明。ないものを指していたら、作るときに気づけるように止める */
export function requireArticle(slug: string) {
  const article = articleOf(slug);
  if (!article) throw new Error(`手引きの説明がありません：${slug}`);
  return article;
}

export const guideOf = (role: Role): RoleGuide => ROLE_GUIDES.find((guide) => guide.role === role)!;

export const helpUrl = (slug: string) => `/help/articles/${slug}`;

export const ROLE_SLUGS: Record<Role, string> = {
  医師: "doctor",
  看護師: "nurse",
  薬剤師: "pharmacist",
  臨床検査技師: "laboratory",
  診療放射線技師: "radiology",
  療法士: "therapist",
  管理栄養士: "dietitian",
  医療事務: "clerk",
  システム管理者: "administrator",
};
export const roleUrl = (role: Role) => `/help/roles/${ROLE_SLUGS[role]}`;
export const roleOfSlug = (slug: string) =>
  (Object.keys(ROLE_SLUGS) as Role[]).find((role) => ROLE_SLUGS[role] === slug);

/** 職員の職種（29 種類）から、近い手引きを選ぶ。決められない職種は undefined */
const ROLE_OF_OCCUPATION: Record<string, Role> = {
  医師: "医師",
  歯科医師: "医師",
  看護師: "看護師",
  准看護師: "看護師",
  助産師: "看護師",
  保健師: "看護師",
  看護助手: "看護師",
  救急救命士: "看護師",
  介護福祉士: "看護師",
  薬剤師: "薬剤師",
  理学療法士: "療法士",
  作業療法士: "療法士",
  言語聴覚士: "療法士",
  視能訓練士: "療法士",
  診療放射線技師: "診療放射線技師",
  臨床検査技師: "臨床検査技師",
  臨床工学技士: "臨床検査技師",
  管理栄養士: "管理栄養士",
  栄養士: "管理栄養士",
  医療事務: "医療事務",
  医師事務作業補助者: "医療事務",
  診療情報管理士: "医療事務",
  一般事務: "医療事務",
  システム管理者: "システム管理者",
};
export const roleOf = (occupation: string | null | undefined) => ROLE_OF_OCCUPATION[occupation ?? ""];

/** その画面で行うことの説明。自分の職種のものを mine に分ける */
export function articlesOn(screenId: string, role: Role | undefined) {
  // どの画面にも当てはまる「はじめに」の説明は、最後に出す
  const all = ARTICLES.filter((article) => article.screens.includes(screenId)).sort(
    (a, b) => Number(a.area === "start") - Number(b.area === "start"),
  );
  const isMine = (article: Article) => !role || article.who.length === 0 || article.who.includes(role);
  return { mine: all.filter(isMine), others: all.filter((article) => !isMine(article)) };
}
