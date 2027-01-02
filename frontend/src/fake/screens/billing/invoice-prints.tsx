import { PrintDialog, PrintRows } from "@/components/print-dialog";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { amountOf, doseLabel } from "@/fake/screens/orders/prescription";
import type { Invoice } from "@/fake/types";
import { formatDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { insuredLabel, invoiceTotal, paidAmount } from "./amounts";

export type InvoicePrint = "請求書" | "領収書" | "明細書" | "薬剤情報" | "お薬手帳シール";

/** 院内で渡した薬。院外の処方は、薬局が説明を渡す */
export function dispensedOf(data: FakeData, invoice: Invoice) {
  return data.orders.flatMap((order) =>
    order.kind === "処方" && order.dispensing === "院内" && order.sessionId && order.sessionId === invoice.sessionId
      ? order.rps
      : [],
  );
}

/** D18 請求書、領収書、明細書。患者ごとに 1 枚にする */
export function InvoicePrintDialog({
  kind,
  invoices,
  onClose,
}: {
  kind: InvoicePrint | null;
  invoices: Invoice[];
  onClose: () => void;
}) {
  const patientIds = [...new Set(invoices.map((i) => i.patientId))];
  return (
    <PrintDialog
      open={kind !== null && invoices.length > 0}
      onOpenChange={(open) => !open && onClose()}
      title={`${kind ?? ""}のプレビュー`}
      fileName={[kind]}
      pages={patientIds.map((id) => (
        <InvoicePage key={id} kind={kind ?? "請求書"} invoices={invoices.filter((i) => i.patientId === id)} />
      ))}
    />
  );
}

/** 特別の料金は分けて書く（UC-060 の手順 4） */
function InvoicePage({ kind, invoices }: { kind: InvoicePrint; invoices: Invoice[] }) {
  const { data } = useFakeStore();
  const patient = data.patients.find((p) => p.id === invoices[0].patientId)!;

  if (kind === "薬剤情報" || kind === "お薬手帳シール") return <MedicinePage kind={kind} invoices={invoices} />;

  const sum = (value: (invoice: Invoice) => number) => invoices.reduce((total, i) => total + value(i), 0);
  const special = invoices.flatMap((i) => i.specialCharges);
  const discount = sum((i) => i.discount);
  const amounts: [string, React.ReactNode][] = [
    ["合計点数", `${formatNumber(sum((i) => i.totalPoints))}点`],
    [`${insuredLabel(data, invoices)}の負担額`, formatYen(sum((i) => i.insuredAmount))],
    ...(sum((i) => i.mealAmount) > 0
      ? [["食事の標準負担額", formatYen(sum((i) => i.mealAmount))] as [string, string]]
      : []),
    ["保険外", formatYen(sum((i) => i.uninsuredAmount))],
    ...special.map((c): [string, string] => [
      c.kind === "一部保険外療養" ? "特別の料金（類）" : "特別の料金（選）",
      formatYen(c.amount + c.tax),
    ]),
    ...(discount > 0 ? [["割引", `−${formatYen(discount)}`] as [string, string]] : []),
    ["請求額", <strong key="total">{formatYen(sum(invoiceTotal))}</strong>],
  ];
  const units = data.accountings
    .filter((a) => invoices.some((i) => i.sessionId === a.sessionId))
    .flatMap((a) => a.units.map((unit) => ({ ...unit, key: `${a.id}-${unit.id}` })));

  return (
    <>
      <p className="text-center text-2xl font-bold tracking-widest">{kind}</p>
      <div className="flex justify-between text-sm">
        <div>
          <p className="text-lg font-bold">{patient.name} 様</p>
          <p>患者番号　{patient.patientNumber}</p>
          <p>{invoices.map((i) => i.label).join("、")}</p>
        </div>
        <div className="text-right">
          <p>{formatDate(data.now)}</p>
          <p>{data.institution.name}</p>
          <p>{data.institution.address}</p>
        </div>
      </div>
      {kind === "明細書" ? (
        units.length > 0 ? (
          <table className="w-full border-collapse text-sm">
            <thead>
              <tr>
                {["区分", "項目", "点数", "回数"].map((head) => (
                  <th key={head} scope="col" className="border border-neutral-400 px-3 py-1.5 font-normal">
                    {head}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {units.map((unit) => (
                <tr key={unit.key}>
                  <td className="border border-neutral-400 px-3 py-1.5 text-center">{unit.code}</td>
                  <td className="border border-neutral-400 px-3 py-1.5">{unit.name}</td>
                  <td className="border border-neutral-400 px-3 py-1.5 text-right">{formatNumber(unit.points)}</td>
                  <td className="border border-neutral-400 px-3 py-1.5 text-right">{unit.count}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : (
          <p className="text-sm">入院の明細は、コストカレンダーから出します。</p>
        )
      ) : (
        <PrintRows rows={amounts} />
      )}
      {kind === "領収書" && (
        <p className="border-2 border-black px-5 py-3 text-center text-xl font-bold">
          領収金額　{formatYen(sum(paidAmount))}
        </p>
      )}
      <p className="mt-auto text-xs">見本の帳票です。点数と金額は本物ではありません。</p>
    </>
  );
}

/** 薬剤情報とお薬手帳のシール（UC-061 の手順 5） */
function MedicinePage({ kind, invoices }: { kind: "薬剤情報" | "お薬手帳シール"; invoices: Invoice[] }) {
  const { data } = useFakeStore();
  const patient = data.patients.find((p) => p.id === invoices[0].patientId)!;
  const rps = invoices.flatMap((invoice) => dispensedOf(data, invoice));
  const isLabel = kind === "お薬手帳シール";
  return (
    <div className={isLabel ? "flex w-90 flex-col gap-3 border-2 border-black p-4 text-sm" : "flex flex-col gap-5"}>
      <p className={isLabel ? "text-base font-bold" : "text-center text-2xl font-bold"}>
        {isLabel ? "お薬手帳" : "お薬の説明"}
      </p>
      <div className="flex justify-between text-sm">
        <p className="font-bold">{patient.name} 様</p>
        <p>{formatDate(invoices[0].billedOn)}</p>
      </div>
      <ul className="flex flex-col divide-y divide-neutral-400 border-y border-neutral-400">
        {rps.map((rp, index) => (
          <li key={index} className="flex flex-col gap-0.5 py-2">
            {rp.items.map((item) => (
              <span key={item.medicine.id} className="flex justify-between font-bold">
                {item.medicine.name}
                <span className="font-normal">
                  {doseLabel(rp)} {item.dose}
                  {item.medicine.unit}
                </span>
              </span>
            ))}
            <span className="text-sm">{[rp.usage?.name, rp.usageNote, amountOf(rp)].filter(Boolean).join("　")}</span>
          </li>
        ))}
      </ul>
      <p className="text-xs">
        {data.institution.name}　{data.institution.phone}
        {!isLabel && "　気になることがあれば、医師か薬剤師に相談してください。"}
      </p>
    </div>
  );
}
