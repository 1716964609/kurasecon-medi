/** 手引きの職種。画面に出る 29 の職種を、仕事の似たものでまとめている */
export const ROLES = [
  "医師",
  "看護師",
  "薬剤師",
  "臨床検査技師",
  "診療放射線技師",
  "療法士",
  "管理栄養士",
  "医療事務",
  "システム管理者",
] as const;
export type Role = (typeof ROLES)[number];

export const AREAS = [
  { id: "start", name: "はじめに", lead: "ログインと、画面の見かた" },
  { id: "reception", name: "受付と患者", lead: "患者、保険、受付の登録" },
  { id: "consultation", name: "診察と記録", lead: "診療録、傷病名、入院の記録" },
  { id: "order", name: "オーダー", lead: "処方、注射、検査などの指示" },
  { id: "department", name: "部門の仕事", lead: "受諾、受付、実施、結果" },
  { id: "ward", name: "病棟と看護", lead: "入退院、バイタル、注射の実施" },
  { id: "billing", name: "会計", lead: "外来と入院の費用、領収" },
  { id: "claim", name: "レセプト", lead: "点検、請求、返戻" },
  { id: "accident", name: "交通事故", lead: "自賠責の診療費と書類" },
  { id: "language", name: "外国人の患者", lead: "言葉、説明、海外の薬、費用" },
  { id: "standard", name: "施設基準", lead: "実績の確認と届出" },
  { id: "setting", name: "設定", lead: "施設、職員、マスター" },
] as const;
export type AreaId = (typeof AREAS)[number]["id"];

/** 使い方の説明 1 件。ヘルプセンターと、画面の中の手引きの両方で、同じものを使う */
export type Article = {
  /** ヘルプセンターの URL */
  slug: string;
  title: string;
  /** いつ、何のために行うか */
  lead: string;
  /** 主に行う職種 */
  who: Role[];
  /** 行う画面。docs/screens.md の番号 */
  screens: string[];
  steps: string[];
  /** 終わったあと、だれが、どこで受け取るか */
  next?: { to: string; what: string }[];
  notes?: string[];
  troubles?: { when: string; then: string }[];
  /** 説明しているユースケース。書き漏れを調べるために持ち、画面には出さない */
  covers: string[];
};

/** 職種ごとの手引き */
export type RoleGuide = {
  role: Role;
  /** この職種が、システムの中で受け持つこと */
  lead: string;
  /** ふだんの一日。説明の題名と、終わったあとの渡し先は、article から取る */
  flow: { when: string; article: string; tip: string }[];
  /** 困ったときに、だれに聞くか */
  ask: { trouble: string; to: string }[];
  /** はじめての日に、順番に読むもの */
  first: { article: string; reason: string }[];
};
