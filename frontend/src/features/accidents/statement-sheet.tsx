import { formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { cn } from "@/lib/utils";
import type { Statement } from "./types";

export type StatementSheetData = Pick<
  Statement,
  "scope" | "periodStart" | "periodEnd" | "actualDays" | "lines" | "rates" | "billedAmount" | "purpose"
> & {
  /** 計算のもとになった点数と金額 */
  technicalPoints: number;
  medicinePoints: number;
  examinationAmount: number;
  /** A～D と合計（円）。A～D は、示すためだけに四捨五入した額（BR-323） */
  amounts: { technical: number; medicine: number; examination: number; other: number; total: number };
  patient: { name: string; birthDate?: string; patientNumber: string };
  accidentDate: string;
  claimNumber?: string;
  policyNumber?: string;
  /** 送り先。患者に渡すものでは空 */
  insurer?: string;
  /** 送り先の部署と担当者 */
  attention?: string;
  diseases: string[];
  institution: { name: string; address: string; phone: string };
  isHealthInsurance: boolean;
};

const CELL = "border border-neutral-400 px-2 py-1";

/** 自賠責の診療報酬明細書。画面でも紙でも同じものを使う。様式の欄は、補足文書の BR-322 と Q-306 に合わせる */
export function StatementSheet({ sheet }: { sheet: StatementSheetData }) {
  const { amounts, rates, isHealthInsurance } = sheet;
  const rate = (100 + rates.ratePercent) / 100;
  return (
    <div className="flex flex-col gap-3 text-[0.8125rem] text-black">
      <div>
        <p className="text-center text-lg font-bold">
          {isHealthInsurance ? "診療報酬明細書（第三者行為の分）" : "自動車損害賠償責任保険　診療報酬明細書"}
        </p>
        <p className="text-center">
          （{sheet.scope === "入院" ? "入院" : "入院外"}）　{formatMonth(sheet.periodStart)}分
        </p>
      </div>
      <table className="w-full border-collapse">
        <tbody>
          <tr>
            <Head>氏名</Head>
            <td className={cn(CELL, "font-bold")}>{sheet.patient.name}</td>
            <Head>生年月日</Head>
            <td className={CELL}>{sheet.patient.birthDate && formatShortDate(sheet.patient.birthDate)}</td>
          </tr>
          <tr>
            <Head>受傷日</Head>
            <td className={CELL}>{formatShortDate(sheet.accidentDate)}</td>
            <Head>患者番号</Head>
            <td className={CELL}>{sheet.patient.patientNumber}</td>
          </tr>
          <tr>
            <Head>診療期間</Head>
            <td className={CELL}>
              {formatShortDate(sheet.periodStart)}～{formatShortDate(sheet.periodEnd)}
            </td>
            <Head>診療実日数</Head>
            <td className={CELL}>{sheet.actualDays}日</td>
          </tr>
          <tr>
            <Head>傷病名</Head>
            <td className={CELL} colSpan={3}>
              {sheet.diseases.map((name, index) => `（${index + 1}）${name}`).join("　") || "―"}
            </td>
          </tr>
        </tbody>
      </table>
      <table className="w-full border-collapse">
        <thead>
          <tr>
            {["区分", "項目と摘要", "技術（点）", "薬剤等（点）", "金額（円）", "回数"].map((head) => (
              <th key={head} scope="col" className={cn(CELL, "font-normal")}>
                {head}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {sheet.lines.map((line, index) => (
            <tr key={index}>
              <td className={cn(CELL, "text-center whitespace-nowrap")}>{line.code || "文書"}</td>
              <td className={CELL}>
                {line.name}
                {line.remark && <span className="block text-xs text-neutral-600">{line.remark}</span>}
              </td>
              <td className={cn(CELL, "text-right")}>{line.column === "技術" && formatNumber(line.points ?? 0)}</td>
              <td className={cn(CELL, "text-right")}>{line.column === "薬剤等" && formatNumber(line.points ?? 0)}</td>
              <td className={cn(CELL, "text-right")}>{line.amount !== undefined && formatNumber(line.amount)}</td>
              <td className={cn(CELL, "text-right")}>{line.count}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <table className="w-full border-collapse">
        <tbody>
          <Total
            mark="A"
            label="技術"
            formula={`${formatNumber(sheet.technicalPoints)}点 × ${rates.technicalPrice}円${rate === 1 ? "" : ` × ${rate}`}`}
            value={formatYen(amounts.technical)}
          />
          <Total
            mark="B"
            label="薬剤等"
            formula={`${formatNumber(sheet.medicinePoints)}点 × ${rates.medicinePrice}円`}
            value={formatYen(amounts.medicine)}
          />
          {!isHealthInsurance && (
            <Total
              mark="C"
              label="診察"
              formula={`${formatNumber(sheet.examinationAmount)}円${rate === 1 ? "" : ` × ${rate}`}`}
              value={formatYen(amounts.examination)}
            />
          )}
          <Total mark="D" label="その他、食事、文書料" formula="" value={formatYen(amounts.other)} />
          <tr className="text-base font-bold">
            <td className={CELL} colSpan={3}>
              合計（1 円未満は、合計で四捨五入）
            </td>
            <td className={cn(CELL, "text-right")}>{formatYen(amounts.total)}</td>
          </tr>
          {sheet.billedAmount !== amounts.total && (
            <tr className="text-base font-bold">
              <td className={CELL} colSpan={3}>
                {sheet.purpose === "一部負担金の請求" ? "請求額（一部負担金と文書料）" : "請求額（文書料）"}
              </td>
              <td className={cn(CELL, "text-right")}>{formatYen(sheet.billedAmount)}</td>
            </tr>
          )}
        </tbody>
      </table>
      <div className="flex justify-between">
        <div>
          <p>{sheet.insurer ? `${sheet.insurer} 御中` : `${sheet.patient.name} 様`}</p>
          {sheet.attention && <p>{sheet.attention}</p>}
          {sheet.claimNumber && <p>事故の受付番号　{sheet.claimNumber}</p>}
          {sheet.policyNumber && <p>証券番号　{sheet.policyNumber}</p>}
        </div>
        <div className="text-right">
          <p>{sheet.institution.name}</p>
          <p>{sheet.institution.address}</p>
          <p>{sheet.institution.phone}</p>
        </div>
      </div>
      <p className="text-xs">
        見本の帳票です。点数の多くは本物ではありません。様式は、保険会社の原本と照らし合わせる前のものです。
      </p>
    </div>
  );
}

function Head({ children }: { children: React.ReactNode }) {
  return (
    <th scope="row" className={cn(CELL, "w-24 text-left font-normal")}>
      {children}
    </th>
  );
}

function Total({ mark, label, formula, value }: { mark: string; label: string; formula: string; value: string }) {
  return (
    <tr>
      <td className={cn(CELL, "w-10 text-center")}>{mark}</td>
      <td className={cn(CELL, "w-44")}>{label}</td>
      <td className={cn(CELL, "text-right")}>{formula}</td>
      <td className={cn(CELL, "w-32 text-right")}>{value}</td>
    </tr>
  );
}
