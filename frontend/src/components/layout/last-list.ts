/** 患者を開く前に見ていた一覧。カルテから、同じ絞り込みのまま戻るために覚えておく。読み込み直すと消える */
let lastList: { title: string; href: string } | undefined;

export const rememberList = (title: string) => {
  lastList = { title, href: location.pathname + location.search };
};

export const listToReturn = (isVisit: boolean) =>
  lastList ?? (isVisit ? { title: "外来", href: "/reception" } : { title: "患者", href: "/patients" });
