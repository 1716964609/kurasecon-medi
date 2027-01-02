import type { Role } from "@/guide";

/** 「オーダー」で、二つの種類をまとめて見るときの絞り込み */
export const KIND_GROUPS = {
  処方と注射: ["処方", "注射"],
  検体検査と生体検査: ["検体検査", "生体検査"],
} as const;

/** 「オーダー」を開いたときに、職種ごとに初めに見せるもの（BR-116） */
const ORDERS: Record<Role, { view: string; kind?: string }> = {
  医師: { view: "承認待ち" },
  看護師: { view: "受諾待ち", kind: "輸血" },
  薬剤師: { view: "受諾待ち", kind: "処方と注射" },
  臨床検査技師: { view: "検査と照射", kind: "検体検査と生体検査" },
  診療放射線技師: { view: "検査と照射", kind: "照射" },
  療法士: { view: "受諾待ち", kind: "リハビリ" },
  管理栄養士: { view: "受諾待ち", kind: "食事" },
  医療事務: { view: "算定の確認" },
  システム管理者: { view: "受諾待ち" },
};

const PATIENT_TABS: Record<Role, string> = {
  医師: "records",
  看護師: "data",
  薬剤師: "orders",
  臨床検査技師: "data",
  診療放射線技師: "orders",
  療法士: "data",
  管理栄養士: "profile",
  医療事務: "billing",
  システム管理者: "profile",
};

export type Worker = { role: Role | undefined; staffId: number | undefined };

/**
 * 主メニューから開く画面。職種に合う絞り込みを URL に付けるので、開いたあとで変えたものや、リンクで開いたものは変えない。
 * 「病棟」は、前に開いた病棟を画面が覚えている
 */
export function menuLinks({ role, staffId }: Worker) {
  const orders = role && ORDERS[role];
  return {
    reception:
      role === "医師" && staffId ? `/reception?${new URLSearchParams({ doctor: String(staffId) })}` : "/reception",
    wards: "/wards",
    orders: orders
      ? `/requests?${new URLSearchParams({
          view: orders.view,
          ...(orders.kind && { kind: orders.kind }),
          // 医師が承認するのは、自分の名前で出たもの
          ...(role === "医師" && staffId && { doctor: String(staffId) }),
        })}`
      : "/requests",
  };
}

/** ログインしたあとに、初めに開く画面（UC-003 の手順 4） */
export function homeOf(worker: Worker) {
  const links = menuLinks(worker);
  switch (worker.role) {
    case "看護師":
      return links.wards;
    case "薬剤師":
    case "臨床検査技師":
    case "診療放射線技師":
    case "療法士":
    case "管理栄養士":
      return links.orders;
    case "システム管理者":
      return "/settings/facility";
    default:
      return links.reception;
  }
}

/** 患者を探して開いたときに、初めに見せるカルテの見出し */
export const patientUrl = (patientId: number, role: Role | undefined) =>
  `/patients/${patientId}/${role ? PATIENT_TABS[role] : "records"}`;

export type PhoneTab = "今日" | "検温" | "注射" | "患者" | "承認" | "オーダー" | "外来" | "その他";

const PHONE_URLS: Record<PhoneTab, string> = {
  今日: "/m/ward",
  検温: "/m/vitals",
  注射: "/m/injections",
  患者: "/m/patients",
  承認: "/m/orders",
  オーダー: "/m/orders",
  外来: "/m/outpatients",
  その他: "/m/more",
};

/** スマートフォンの画面の下に並べるもの。立ったまま、歩きながらする仕事だけを置く。初めのものが、開いたときの画面になる */
export function phoneTabs(role: Role | undefined): { label: PhoneTab; href: string }[] {
  const labels = (): PhoneTab[] => {
    switch (role) {
      case "医師":
        return ["患者", "承認", "外来"];
      case "看護師":
        return ["今日", "検温", "注射"];
      case "薬剤師":
      case "臨床検査技師":
      case "診療放射線技師":
      case "療法士":
      case "管理栄養士":
        return ["オーダー", "患者"];
      default:
        return ["患者"];
    }
  };
  return [...labels(), "その他" as const].map((label) => ({ label, href: PHONE_URLS[label] }));
}

export const phonePatientUrl = (patientId: number) => `/m/patients/${patientId}`;
