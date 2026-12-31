import { createAccounting } from "./calculate";
import { chartData } from "./chart";
import { facilityData } from "./facility";
import { orderMasterData } from "./order-masters";
import { orders } from "./orders";
import type { Invoice, NonInsuredService, SessionAccounting, Settlement, UninsuredConsent } from "./types";

/** 初めの会計を作るときの、照射と輸血のマスター */
export const costMasters = {
  ...orderMasterData,
  facilityStandards: facilityData.facilityStandards,
  patientFiles: chartData.patientFiles,
};

const accounting = (sessionId: string, values: Partial<SessionAccounting> = {}): SessionAccounting => ({
  ...createAccounting(sessionId, orders, costMasters),
  ...values,
});

const invoice = (values: Pick<Invoice, "id" | "patientId" | "label" | "billedOn"> & Partial<Invoice>): Invoice => ({
  scope: "外来",
  totalPoints: 0,
  insuredAmount: 0,
  mealAmount: 0,
  uninsuredAmount: 0,
  specialCharges: [],
  discount: 0,
  status: "確定済",
  isClosed: false,
  payments: [],
  ...values,
});

const cash = (id: string, amount: number, paidAt: string) => ({ id, method: "現金", amount, paidAt });

const service = (
  id: string,
  name: string,
  category: string,
  amount: number,
  needsConsent: boolean,
  taxRate: NonInsuredService["taxRate"] = 10,
): NonInsuredService => ({ id, name, category, amount, taxRate, needsConsent });

/** 見本の金額 */
const nonInsuredServices = [
  service("1", "差額ベッド（個室）", "室料", 5500, true),
  service("2", "おむつ", "日用品", 100, true),
  service("3", "病衣", "日用品", 100, true),
  service("4", "診断書", "文書", 1000, false),
  service("5", "予防接種", "予防", 3000, false, 0),
  service("6", "自賠責の診断書", "文書", 5000, false),
  service("7", "自賠責の診療報酬明細書", "文書", 3000, false),
  service("8", "後遺障害診断書", "文書", 8000, false),
];

const consents: UninsuredConsent[] = [
  {
    id: "1",
    patientId: "11",
    serviceName: "差額ベッド（個室）",
    amount: 5500,
    explainedAt: "2027-02-22T14:00",
    explainedBy: "見本 あかね",
    agreedOn: "2027-02-22",
    fileId: "2",
  },
];

/** 請求と領収。金額はすべて見本 */
export const billingData = {
  accountings: [
    ...["51", "52", "53", "54", "101", "102"].map((id) => accounting(id, { status: "確定" })),
    accounting("103"),
    accounting("104", {
      problems: [
        {
          id: "1",
          severity: "黄",
          message: "アムロジピン錠5mg に対応する病名が登録されていません。",
          isResolved: false,
        },
        { id: "2", severity: "青", message: "保険の照会の結果が、登録した内容と違います。", isResolved: false },
      ],
      conflicts: [
        {
          id: "1",
          reason: "取り込み後のオーダー変更",
          content: "検体検査に「CRP」が追加されました。",
          unit: { code: "60", name: "CRP", points: 20, count: 1, isAuto: true },
        },
      ],
    }),
  ],
  consents,
  settlements: [] as Settlement[],
  nonInsuredServices,
  paymentMethods: ["現金", "クレジットカード", "口座振替"],
  invoices: [
    invoice({
      id: "1",
      patientId: "1",
      sessionId: "101",
      label: "27/03/09 内科",
      billedOn: "2027-03-09",
      totalPoints: 140,
      insuredAmount: 420,
      payments: [cash("1", 420, "2027-03-09T09:05")],
    }),
    invoice({
      id: "2",
      patientId: "2",
      sessionId: "102",
      label: "27/03/09 整形外科",
      billedOn: "2027-03-09",
      totalPoints: 367,
      insuredAmount: 370,
      uninsuredAmount: 1000,
      payments: [cash("2", 1000, "2027-03-09T09:32")],
    }),
    invoice({
      id: "8",
      patientId: "5",
      sessionId: "51",
      label: "26/11/10 内科",
      billedOn: "2026-11-10",
      totalPoints: 80,
      insuredAmount: 80,
      payments: [cash("5", 80, "2026-11-10T09:58")],
    }),
    invoice({
      id: "9",
      patientId: "5",
      sessionId: "52",
      label: "26/12/01 整形外科",
      billedOn: "2026-12-01",
      totalPoints: 140,
      insuredAmount: 140,
      payments: [cash("6", 140, "2026-12-01T14:40")],
    }),
    invoice({
      id: "3",
      patientId: "5",
      sessionId: "53",
      label: "27/01/12 内科",
      billedOn: "2027-01-12",
      totalPoints: 160,
      insuredAmount: 160,
    }),
    invoice({
      id: "4",
      patientId: "5",
      sessionId: "54",
      label: "27/02/09 内科",
      billedOn: "2027-02-09",
      totalPoints: 140,
      insuredAmount: 140,
    }),
    invoice({
      id: "5",
      patientId: "4",
      label: "27/02/16 内科",
      billedOn: "2027-02-16",
      totalPoints: 140,
      insuredAmount: 420,
      status: "請求後変更",
      payments: [cash("3", 500, "2027-02-16T11:10")],
    }),
    invoice({
      id: "6",
      patientId: "11",
      scope: "入院",
      label: "2027年2月 入院",
      billedOn: "2027-03-05",
      costCalendarId: "1-2027-02",
      totalPoints: 20300,
      insuredAmount: 40600,
      mealAmount: 10000,
      uninsuredAmount: 38500,
    }),
    invoice({
      id: "7",
      patientId: "9",
      scope: "入院",
      label: "2027年1月 入院",
      billedOn: "2027-02-05",
      costCalendarId: "8-2027-01",
      totalPoints: 40500,
      insuredAmount: 40500,
      payments: [{ id: "4", method: "口座振替", amount: 40500, paidAt: "2027-02-26T09:00" }],
    }),
  ],
};
