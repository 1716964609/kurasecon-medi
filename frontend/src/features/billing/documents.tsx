"use client";

import { Loaded } from "@/components/loaded";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Dialog, DialogContent, DialogTitle } from "@/components/ui/dialog";
import { Sheet } from "@/features/orders/issue-dialog";
import { graphql } from "@/gql";
import type {
  AccidentReceiptQuery,
  DocumentHeaderFragment,
  InpatientDocumentFragment,
  InpatientReceiptQuery,
  OutpatientDocumentsQuery,
  OutpatientDocumentsQueryVariables,
  PrivateLinesFragment,
  SettlementReceiptQuery,
} from "@/gql/graphql";
import type { ApiError } from "@/lib/api";
import { documentNumber } from "@/lib/document-number";
import { formatDate, formatDateTime, formatMonth, formatShortDate, toLocal } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useData } from "@/lib/query";
import { ownPrice } from "./own-price";

graphql(`
  fragment DocumentHeader on DocumentHeader {
    institutionName
    institutionAddress
    institutionPhoneNumber
    patientNumber
    patientName
    visitedOn
    doctorName
  }
`);

graphql(`
  fragment PrivateLines on PrivateLine {
    name
    amount
    taxAmount
  }
`);

graphql(`
  fragment MedicineLines on MedicineDocument {
    header {
      ...DocumentHeader
    }
    medicines {
      name
      dose
      usage
      amount
      comment
    }
  }
`);

const OUTPATIENT_DOCUMENTS = graphql(`
  query OutpatientDocuments($sessionId: Long!, $kinds: [OutpatientDocumentKind!]) {
    outpatientDocuments(sessionId: $sessionId, kinds: $kinds) {
      receipt {
        header {
          ...DocumentHeader
        }
        issuedOn
        charges {
          insuranceName
          points
          burdenRate
          amount
          yenPerPoint
          accident {
            __typename
          }
        }
        sections {
          section
          points
        }
        totalPoints
        insuranceAmount
        privateLines {
          ...PrivateLines
        }
        discountAmount
        totalAmount
        paidAmount
        balance
        balanceKind
        paidAt
      }
      statement {
        header {
          ...DocumentHeader
        }
        lines {
          section
          names
          points
          times
        }
        totalPoints
        privateLines {
          ...PrivateLines
        }
        insuranceAmount
      }
      prescriptions {
        ...PrescriptionSheet
      }
      medicineInformation {
        ...MedicineLines
      }
      medicineNotebook {
        ...MedicineLines
      }
    }
  }
`);

graphql(`
  fragment InpatientDocument on InpatientInvoiceDocument {
    invoiceId
    institutionName
    institutionAddress
    institutionPhoneNumber
    patientNumber
    patientName
    departmentName
    yearMonth
    from
    to
    issuedOn
    charges {
      insuranceName
      points
      burdenRate
      insuranceAmount
      yenPerPoint
      accident {
        __typename
      }
    }
    sections {
      section
      points
    }
    totalPoints
    insuranceAmount
    mealAmount
    privateLines {
      ...PrivateLines
    }
    discountAmount
    totalAmount
  }
`);

const INPATIENT_RECEIPT = graphql(`
  query InpatientReceipt($paymentId: Long!) {
    inpatientReceipt(paymentId: $paymentId) {
      invoice {
        ...InpatientDocument
      }
      methodName
      paidAt
      receivedAmount
      paidAmount
      balance
      balanceKind
    }
  }
`);

const ACCIDENT_RECEIPT = graphql(`
  query AccidentReceipt($paymentId: Long!) {
    accidentInvoiceReceipt(paymentId: $paymentId) {
      institutionName
      institutionAddress
      institutionPhoneNumber
      patientNumber
      patientName
      issuedOn
      periodStart
      periodEnd
      lines {
        name
        amount
      }
      discountAmount
      totalAmount
      receivedAmount
      methodName
      paidAt
      balance
      balanceKind
    }
  }
`);

const SETTLEMENT_RECEIPT = graphql(`
  query SettlementReceipt($id: Long!) {
    settlementReceipt(id: $id) {
      institutionName
      institutionAddress
      institutionPhoneNumber
      patientNumber
      patientName
      methodName
      settlement {
        totalAmount
        settledAt
        periodFrom
        periodTo
      }
      lines {
        sessionId
        visitedOn
        visitKind
        invoice {
          amount
        }
      }
    }
  }
`);

type DocumentKinds = OutpatientDocumentsQueryVariables["kinds"];

/** 帳票を読んでから、印刷のプレビューを開く */
function LoadedPrint<Data>({
  query,
  title,
  fileNameOf,
  pagesOf,
  onClose,
}: {
  query: { data: Data | undefined; error: ApiError | null; refetch: () => unknown };
  title: string;
  fileNameOf: (data: Data) => string[];
  pagesOf: (data: Data) => React.ReactNode[];
  onClose: () => void;
}) {
  const close = (open: boolean) => !open && onClose();
  if (query.data !== undefined) {
    return (
      <PrintDialog
        open
        onOpenChange={close}
        title={title}
        fileName={fileNameOf(query.data)}
        pages={pagesOf(query.data)}
      />
    );
  }
  return (
    <Dialog open onOpenChange={close}>
      <DialogContent>
        <DialogTitle>{title}</DialogTitle>
        <Loaded query={query}>{() => null}</Loaded>
      </DialogContent>
    </Dialog>
  );
}

/** D18 外来の帳票。kinds を省くと、病院の初期設定の組を出す（UC-061 の手順 5、6） */
export function OutpatientPrint({
  sessionId,
  kinds,
  onClose,
}: {
  sessionId: number;
  kinds?: DocumentKinds;
  onClose: () => void;
}) {
  const query = useData(OUTPATIENT_DOCUMENTS, { sessionId, kinds });
  return (
    <LoadedPrint
      query={query}
      title="印刷のプレビュー"
      fileNameOf={({ outpatientDocuments }) => outpatientFileName(outpatientDocuments)}
      pagesOf={({ outpatientDocuments }) => outpatientPages(outpatientDocuments)}
      onClose={onClose}
    />
  );
}

/** 1 種類だけのときは、その書類の名前にする */
function outpatientFileName(documents: OutpatientDocuments) {
  const { receipt, statement, prescriptions, medicineInformation, medicineNotebook } = documents;
  const kinds = [
    receipt && "領収書",
    statement && "診療明細書",
    ...prescriptions.slice(0, 1).map(({ title }) => title),
    medicineInformation && "お薬の説明",
    medicineNotebook && "お薬手帳",
  ].filter((kind) => !!kind);
  const header = (receipt ?? statement ?? medicineInformation ?? medicineNotebook)?.header;
  return [
    kinds.length === 1 ? kinds[0]! : "会計の書類",
    header?.patientNumber ?? "",
    header?.visitedOn ?? prescriptions.at(0)?.issuedOn ?? "",
  ];
}

function outpatientPages(documents: OutpatientDocumentsQuery["outpatientDocuments"]) {
  const { receipt, statement, prescriptions, medicineInformation, medicineNotebook } = documents;
  const pages = [
    receipt && <Receipt key="receipt" receipt={receipt} />,
    statement && <Statement key="statement" statement={statement} />,
    ...prescriptions.map((sheet, index) => <Sheet key={`prescription-${index}`} sheet={sheet} />),
    medicineInformation && <Medicines key="medicine" title="お薬の説明" document={medicineInformation} />,
    medicineNotebook && <Medicines key="notebook" title="お薬手帳" document={medicineNotebook} isLabel />,
  ].filter(Boolean);
  return pages.length > 0 ? pages : [<p key="none">印刷するものがありません。</p>];
}

type OutpatientDocuments = OutpatientDocumentsQuery["outpatientDocuments"];

type Institution = Pick<
  DocumentHeaderFragment,
  "institutionName" | "institutionAddress" | "institutionPhoneNumber" | "patientName" | "patientNumber"
>;

function Heading({
  title,
  header,
  on,
  of,
  children,
}: {
  title: string;
  header: Institution;
  on: string;
  /** 番号を付ける書類の中身。番号は PDF の名前にも付くので、紙と照らし合わせられる */
  of?: object;
  children?: React.ReactNode;
}) {
  const number = of && documentNumber(JSON.stringify(of));
  return (
    <>
      <p className="text-center text-2xl font-bold tracking-widest">{title}</p>
      <div className="flex justify-between text-sm">
        <div>
          <p className="text-lg font-bold">{header.patientName} 様</p>
          <p>患者番号　{header.patientNumber}</p>
          {children}
        </div>
        <div className="text-right">
          {number && <p data-document-number={number}>No. {number}</p>}
          <p>{formatDate(on)}</p>
          <p>{header.institutionName}</p>
          <p>{header.institutionAddress}</p>
          <p>{header.institutionPhoneNumber}</p>
        </div>
      </div>
    </>
  );
}

type Row = [label: string, value: React.ReactNode];

const yen = (value: string) => formatYen(Number(value));
const points = (value: number) => `${formatNumber(value)}点`;

type ChargeRow = { insuranceName: string; points: number; burdenRate: number } & Parameters<typeof ownPrice>[0];

const chargeRows = (charges: ChargeRow[]): Row[] =>
  charges.map((charge) => [
    `${charge.insuranceName}（${[`${charge.burdenRate}割`, ownPrice(charge)].filter(Boolean).join("、")}）`,
    points(charge.points),
  ]);

/** 特別の料金は、独立した行で届く（UC-060 の手順 4） */
const privateRows = (lines: PrivateLinesFragment[]): Row[] =>
  lines.map(({ name, amount, taxAmount }) => [
    name,
    `${yen(amount)}${Number(taxAmount) > 0 ? `（うち消費税 ${yen(taxAmount!)}）` : ""}`,
  ]);

const discountRow = (amount: string): Row[] => (Number(amount) > 0 ? [["割引", `−${yen(amount)}`]] : []);

const strong = (value: string) => <strong key="total">{yen(value)}</strong>;

function SectionTable({ sections }: { sections: { section: string; points: number }[] }) {
  if (sections.length === 0) return null;
  return <PrintRows rows={sections.map(({ section, points: value }) => [section, points(value)])} />;
}

function Paid({ label = "領収金額", amount }: { label?: string; amount: string }) {
  return (
    <p className="border-2 border-black px-5 py-3 text-center text-xl font-bold">
      {label}　{yen(amount)}
    </p>
  );
}

const balanceNote = ({ balance, balanceKind }: { balance: string; balanceKind: string }) =>
  balanceKind === "なし" ? null : `${balanceKind} ${formatYen(Math.abs(Number(balance)))}`;

function Receipt({ receipt }: { receipt: NonNullable<OutpatientDocuments["receipt"]> }) {
  const { header } = receipt;
  return (
    <>
      <Heading title="領収書" header={header} on={receipt.issuedOn} of={receipt}>
        <p>
          受診日 {formatDate(header.visitedOn)}　担当 {header.doctorName}
        </p>
      </Heading>
      <SectionTable sections={receipt.sections} />
      <PrintRows
        rows={[
          ...chargeRows(receipt.charges),
          ["合計点数", points(receipt.totalPoints)],
          ["保険診療の自己負担", yen(receipt.insuranceAmount)],
          ...privateRows(receipt.privateLines),
          ...discountRow(receipt.discountAmount),
          ["請求額", strong(receipt.totalAmount)],
        ]}
      />
      <Paid amount={receipt.paidAmount} />
      <p className="text-right text-sm">
        {receipt.paidAt && `${formatDateTime(toLocal(receipt.paidAt))} に領収`}
        {balanceNote(receipt) && `　${balanceNote(receipt)}`}
      </p>
    </>
  );
}

function Statement({ statement }: { statement: NonNullable<OutpatientDocuments["statement"]> }) {
  const cell = "border border-neutral-400 px-3 py-1.5";
  return (
    <>
      <Heading title="診療明細書" header={statement.header} on={statement.header.visitedOn} />
      <table className="w-full border-collapse text-sm">
        <thead>
          <tr>
            {["部", "項目", "点数", "回数"].map((head) => (
              <th key={head} scope="col" className={`${cell} font-normal`}>
                {head}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {statement.lines.map((line, index) => (
            <tr key={index}>
              <td className={cell}>{line.section}</td>
              <td className={cell}>
                {line.names.map((name) => (
                  <span key={name} className="block">
                    {name}
                  </span>
                ))}
              </td>
              <td className={`${cell} text-right`}>{formatNumber(line.points)}</td>
              <td className={`${cell} text-right`}>{line.times}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <PrintRows
        rows={[
          ["合計点数", points(statement.totalPoints)],
          ["保険診療の自己負担", yen(statement.insuranceAmount)],
          ...privateRows(statement.privateLines),
        ]}
      />
    </>
  );
}

function Medicines({
  title,
  document: { header, medicines },
  isLabel,
}: {
  title: string;
  document: NonNullable<OutpatientDocuments["medicineInformation"]>;
  isLabel?: boolean;
}) {
  return (
    <div className={isLabel ? "flex w-90 flex-col gap-3 border-2 border-black p-4 text-sm" : "flex flex-col gap-5"}>
      <p className={isLabel ? "text-base font-bold" : "text-center text-2xl font-bold"}>{title}</p>
      <div className="flex justify-between text-sm">
        <p className="font-bold">{header.patientName} 様</p>
        <p>{formatDate(header.visitedOn)}</p>
      </div>
      <ul className="flex flex-col divide-y divide-neutral-400 border-y border-neutral-400">
        {medicines.map((medicine, index) => (
          <li key={index} className="flex flex-col gap-0.5 py-2">
            <span className="flex justify-between font-bold">
              {medicine.name}
              <span className="font-normal">{medicine.dose}</span>
            </span>
            <span className="text-sm">{[medicine.usage, medicine.amount].filter(Boolean).join("　")}</span>
            {medicine.comment && <span className="text-xs">{medicine.comment}</span>}
          </li>
        ))}
      </ul>
      <p className="text-xs">
        {header.institutionName}　{header.institutionPhoneNumber}
      </p>
    </div>
  );
}

function InpatientInvoiceBody({ document }: { document: InpatientDocumentFragment }) {
  return (
    <>
      <SectionTable sections={document.sections} />
      <PrintRows
        rows={[
          ...chargeRows(document.charges),
          ["合計点数", points(document.totalPoints)],
          ["保険診療の自己負担", yen(document.insuranceAmount)],
          ["食事と生活療養の標準負担額", yen(document.mealAmount)],
          ...privateRows(document.privateLines),
          ...discountRow(document.discountAmount),
          ["請求額", strong(document.totalAmount)],
        ]}
      />
    </>
  );
}

const inpatientPeriod = ({ yearMonth, from, to, departmentName }: InpatientDocumentFragment) => (
  <p>
    {formatMonth(yearMonth)}分　{formatShortDate(from)}～{formatShortDate(to)}　{departmentName}
  </p>
);

/** 入院の請求書。発行日を入れて印刷したもの（UC-066 の手順 5） */
export function InpatientInvoicePrint({
  documents,
  onClose,
}: {
  documents: InpatientDocumentFragment[];
  onClose: () => void;
}) {
  return (
    <PrintDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="請求書のプレビュー"
      fileName={["入院の請求書", documents.length === 1 ? documents[0].patientNumber : "", documents[0]?.yearMonth]}
      pages={documents.map((document) => (
        <div key={document.invoiceId} className="contents">
          <Heading title="入院診療費請求書" header={document} on={document.issuedOn} of={document}>
            {inpatientPeriod(document)}
          </Heading>
          <InpatientInvoiceBody document={document} />
        </div>
      ))}
    />
  );
}

/** 入院の領収書（UC-067 の手順 5） */
export function InpatientReceiptPrint({ paymentId, onClose }: { paymentId: number; onClose: () => void }) {
  const query = useData(INPATIENT_RECEIPT, { paymentId });
  return (
    <LoadedPrint
      query={query}
      title="領収書のプレビュー"
      fileNameOf={({ inpatientReceipt: { invoice } }) => ["入院の領収書", invoice.patientNumber, invoice.yearMonth]}
      pagesOf={({ inpatientReceipt }) => [<InpatientReceipt key="receipt" receipt={inpatientReceipt} />]}
      onClose={onClose}
    />
  );
}

function InpatientReceipt({ receipt }: { receipt: InpatientReceiptQuery["inpatientReceipt"] }) {
  const { invoice } = receipt;
  return (
    <>
      <Heading title="入院診療費領収書" header={invoice} on={invoice.issuedOn} of={receipt}>
        {inpatientPeriod(invoice)}
      </Heading>
      <InpatientInvoiceBody document={invoice} />
      <Paid amount={receipt.receivedAmount} />
      <p className="text-right text-sm">
        {[
          `${formatDateTime(toLocal(receipt.paidAt))} に領収`,
          receipt.methodName,
          receipt.paidAmount !== receipt.receivedAmount && `これまでの領収 ${yen(receipt.paidAmount)}`,
          balanceNote(receipt),
        ]
          .filter(Boolean)
          .join("　")}
      </p>
    </>
  );
}

/** 自賠責の明細書から作った請求（文書料、足りない分）の領収書（UC-086 の手順 5） */
export function AccidentReceiptPrint({ paymentId, onClose }: { paymentId: number; onClose: () => void }) {
  const query = useData(ACCIDENT_RECEIPT, { paymentId });
  return (
    <LoadedPrint
      query={query}
      title="領収書のプレビュー"
      fileNameOf={({ accidentInvoiceReceipt: receipt }) => ["領収書", receipt.patientNumber, receipt.issuedOn]}
      pagesOf={({ accidentInvoiceReceipt }) => [<AccidentReceipt key="receipt" receipt={accidentInvoiceReceipt} />]}
      onClose={onClose}
    />
  );
}

function AccidentReceipt({ receipt }: { receipt: AccidentReceiptQuery["accidentInvoiceReceipt"] }) {
  return (
    <>
      <Heading title="領収書" header={receipt} on={receipt.issuedOn} of={receipt}>
        <p>
          {formatShortDate(receipt.periodStart)}～{formatShortDate(receipt.periodEnd)} の自賠責の明細書
        </p>
      </Heading>
      <PrintRows
        rows={[
          ...receipt.lines.map(({ name, amount }): Row => [name, yen(amount)]),
          ...discountRow(receipt.discountAmount),
          ["請求額", strong(receipt.totalAmount)],
        ]}
      />
      <Paid amount={receipt.receivedAmount} />
      <p className="text-right text-sm">
        {[`${formatDateTime(toLocal(receipt.paidAt))} に領収`, receipt.methodName, balanceNote(receipt)]
          .filter(Boolean)
          .join("　")}
      </p>
    </>
  );
}

/** 外来をまとめて精算した領収書（UC-062 の手順 5） */
export function SettlementReceiptPrint({ id, onClose }: { id: number; onClose: () => void }) {
  const query = useData(SETTLEMENT_RECEIPT, { id });
  return (
    <LoadedPrint
      query={query}
      title="領収書のプレビュー"
      fileNameOf={({ settlementReceipt: { patientNumber, settlement } }) => [
        "領収書",
        patientNumber,
        toLocal(settlement.settledAt).slice(0, 10),
      ]}
      pagesOf={({ settlementReceipt }) => [<SettlementReceipt key="receipt" receipt={settlementReceipt} />]}
      onClose={onClose}
    />
  );
}

function SettlementReceipt({ receipt }: { receipt: SettlementReceiptQuery["settlementReceipt"] }) {
  const { settlement, lines, methodName } = receipt;
  return (
    <>
      <Heading title="領収書" header={receipt} on={toLocal(settlement.settledAt).slice(0, 10)} of={receipt}>
        <p>
          {formatShortDate(settlement.periodFrom)}～{formatShortDate(settlement.periodTo)} の受診
        </p>
      </Heading>
      <PrintRows
        rows={[
          ...lines.map(({ visitedOn, visitKind, invoice }): Row => [
            [formatDate(visitedOn), visitKind !== "なし" && visitKind].filter(Boolean).join("　"),
            yen(invoice.amount),
          ]),
          ["合計", strong(settlement.totalAmount)],
        ]}
      />
      <Paid amount={settlement.totalAmount} />
      <p className="text-right text-sm">
        {formatDateTime(toLocal(settlement.settledAt))} に領収　{methodName}
      </p>
    </>
  );
}
