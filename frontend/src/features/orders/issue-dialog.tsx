"use client";

import { useId, useState } from "react";
import { Chips } from "@/components/chips";
import { Field } from "@/components/form";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { IssuePrescriptionMutation, PrescriptionIssuesQuery, PrescriptionSheetFragment } from "@/gql/graphql";
import { execute } from "@/lib/api";
import { formatDate, formatDateTime, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import type { OrderView } from "./order-view";

graphql(`
  fragment PrescriptionSheet on PrescriptionSheet {
    title
    exchangeNumber
    institutionName
    institutionAddress
    institutionPhoneNumber
    patientName
    patientBirthDate
    patientAddress
    doctorName
    narcoticLicenseNumber
    issuedOn
    validUntil
    refillCount
    insurerNumber
    insuranceSymbol
    insuranceNumber
    relationship
    subsidies {
      payerNumber
      recipientNumber
    }
    lines
    remarks
  }
`);

const ISSUES = graphql(`
  query PrescriptionIssues($orderId: Long!) {
    prescriptionIssues(orderId: $orderId) {
      id
      issueType
      registeredAt
      status
      exchangeNumber
    }
  }
`);

const SHEET = graphql(`
  query PrescriptionSheet($orderId: Long!) {
    prescriptionSheet(orderId: $orderId) {
      ...PrescriptionSheet
    }
  }
`);

const ISSUE = graphql(`
  mutation IssuePrescription($orderId: Long!, $issueType: ElectronicPrescriptionIssueType!) {
    issuePrescription(orderId: $orderId, issueType: $issueType) {
      notice
      sheet {
        ...PrescriptionSheet
      }
    }
  }
`);

const AUTHENTICATE = graphql(`
  mutation AuthenticateWithHpki($pin: String!) {
    authenticateWithHpki(pin: $pin)
  }
`);

const CANCEL_ISSUE = graphql(`
  mutation CancelPrescriptionIssue($id: Long!) {
    cancelPrescriptionIssue(id: $id) {
      id
    }
  }
`);

const PAPER = "紙（引換番号なし）";
const TYPES = ["電子", "紙（引換番号あり）", PAPER] as const;
const STATUS_VARIANT = {
  登録済: "done",
  失敗: "problem",
  取消済: "outline",
  再登録により無効: "outline",
} as const;

type Issue = PrescriptionIssuesQuery["prescriptionIssues"][number];

/** 院外処方のボタンの名前。発行すると、オーダーは「有効」になる（BR-113） */
export const issueLabel = ({ status }: OrderView["order"]) => (status === "未受諾" ? "処方箋を発行" : "処方箋を印刷");

/** D10 処方箋の発行（UC-036） */
export function IssueDialog({
  view,
  patientNumber,
  today,
  onClose,
}: {
  view: OrderView;
  patientNumber: string;
  today: string;
  onClose: () => void;
}) {
  const query = useData(ISSUES, { orderId: view.order.id });
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>処方箋の発行</DialogTitle>
          <DialogDescription>発行できるのは、処方した医師です。印刷は、だれでもできます。</DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ prescriptionIssues }) => (
            <IssueBody
              view={view}
              patientNumber={patientNumber}
              issues={prescriptionIssues}
              today={today}
              onClose={onClose}
            />
          )}
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}

function IssueBody({
  view: { order, createdByName },
  patientNumber,
  issues,
  today,
  onClose,
}: {
  view: OrderView;
  patientNumber: string;
  issues: Issue[];
  today: string;
  onClose: () => void;
}) {
  const pinId = useId();
  const act = useAction();
  const me = useMe();
  const { isSending, reasons, submit } = useSubmit();
  // 職員が代わりに入力した処方は、電子処方箋にできない（BR-096）
  const isByProxy = order.createdBy !== order.doctorId;
  const types = isByProxy ? TYPES.slice(1) : TYPES;
  const [type, setType] = useState<Issue["issueType"]>(types[0]);
  const [pin, setPin] = useState("");
  const [notice, setNotice] = useState<IssuePrescriptionMutation["issuePrescription"]["notice"]>(null);
  const [sheet, setSheet] = useState<PrescriptionSheetFragment | null>(null);

  const isIssued = issues.some((issue) => issue.status === "登録済");
  const canIssue = me?.staff.role === "医師" && !isIssued;
  // 認証が要るのは、電子処方箋を選んだときだけで、当日だけ有効（BR-093）
  const needsPin = type === "電子" && me?.staff.hpkiVerifiedAt?.slice(0, 10) !== today;

  async function issue() {
    if (needsPin) await act(AUTHENTICATE, { pin });
    const { issuePrescription: issued } = await act(ISSUE, { orderId: order.id, issueType: type });
    setNotice(issued.notice);
    setSheet(issued.sheet);
    // 登録できなかったら、紙に変えて出せるようにする（UC-036 の A2）
    if (!issued.sheet) setType(PAPER);
  }

  return (
    <>
      <div className="flex min-h-0 flex-col gap-4 overflow-y-auto">
        {canIssue && (
          <>
            <Chips label="発行形態" options={types} value={type} onChange={setType} />
            {isByProxy && (
              <Notice tone="info">{createdByName} さんが代わりに入力した処方なので、電子処方箋にはできません。</Notice>
            )}
            {needsPin && (
              <Field id={pinId} label="HPKI カードの暗証番号（認証は当日だけ有効）">
                <Input
                  id={pinId}
                  // パスワードの欄にすると、ブラウザが、ログインのパスワードを候補に出す
                  className="[-webkit-text-security:disc]"
                  inputMode="numeric"
                  autoComplete="off"
                  aria-describedby={`${pinId}-note`}
                  value={pin}
                  onChange={(event) => setPin(event.target.value)}
                />
                <p id={`${pinId}-note`} className="text-xs text-muted-foreground">
                  カードの代わりに、シミュレーターで確かめます。どの数字でも通ります。
                </p>
              </Field>
            )}
          </>
        )}
        {notice && <Notice tone="pending">{notice}。</Notice>}
        <Refusal reasons={reasons} />
        {issues.length > 0 && (
          <section aria-label="登録の履歴">
            <h3 className="mb-1 font-bold">登録の履歴</h3>
            <ul className="divide-y border-y">
              {issues.map((entry) => (
                <li key={entry.id} className="flex items-center gap-2.5 py-2">
                  {entry.registeredAt && (
                    <span className="text-xs text-muted-foreground">{formatDateTime(toLocal(entry.registeredAt))}</span>
                  )}
                  {entry.issueType}
                  <Badge variant={STATUS_VARIANT[entry.status]}>{entry.status}</Badge>
                  {entry.status === "登録済" && (
                    <span className="ml-auto flex gap-1">
                      <Button
                        variant="ghost"
                        size="xs"
                        disabled={isSending}
                        onClick={() =>
                          submit(async () => setSheet((await execute(SHEET, { orderId: order.id })).prescriptionSheet))
                        }
                      >
                        印刷
                      </Button>
                      {me?.staff.role === "医師" && (
                        <Button
                          variant="ghost"
                          size="xs"
                          className="text-muted-foreground"
                          disabled={isSending}
                          onClick={() => submit(() => act(CANCEL_ISSUE, { id: entry.id }))}
                        >
                          取り消す
                        </Button>
                      )}
                    </span>
                  )}
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>

      <DialogFooter>
        <Button variant="secondary" onClick={onClose}>
          閉じる
        </Button>
        {canIssue && (
          <Button disabled={isSending || (needsPin && !pin)} onClick={() => submit(issue)}>
            {needsPin ? "認証して発行する" : "発行する"}
          </Button>
        )}
      </DialogFooter>

      <PrintDialog
        open={sheet !== null}
        onOpenChange={(open) => !open && setSheet(null)}
        title={sheet?.title ?? ""}
        fileName={[sheet?.title, patientNumber, sheet?.issuedOn]}
      >
        {sheet && <Sheet sheet={sheet} />}
      </PrintDialog>
    </>
  );
}

/** 印刷する処方箋または控え（BR-086） */
export function Sheet({ sheet }: { sheet: PrescriptionSheetFragment }) {
  return (
    <>
      <p className="text-center text-2xl font-bold tracking-widest">{sheet.title}</p>
      {sheet.exchangeNumber && (
        <p className="border border-black px-4 py-2 text-center">引換番号　{sheet.exchangeNumber}</p>
      )}
      <div className="flex justify-between text-sm">
        <div>
          <p className="text-lg font-bold">{sheet.patientName}</p>
          {sheet.patientBirthDate && <p>{formatDate(sheet.patientBirthDate)}生</p>}
          {sheet.patientAddress && <p>{sheet.patientAddress}</p>}
        </div>
        <div className="text-right">
          <p>交付日　{formatDate(sheet.issuedOn)}</p>
          <p>使用期間　{formatDate(sheet.validUntil)} まで</p>
          <p>{sheet.institutionName}</p>
          <p>{sheet.institutionAddress}</p>
          <p>{sheet.institutionPhoneNumber}</p>
          <p>医師　{sheet.doctorName}</p>
          {sheet.narcoticLicenseNumber && <p>麻薬施用者免許　{sheet.narcoticLicenseNumber}</p>}
        </div>
      </div>
      <Insurance sheet={sheet} />
      <ul className="flex flex-col gap-1.5 text-sm">
        {sheet.lines.map((line, index) => (
          <li key={index}>{line}</li>
        ))}
      </ul>
      {sheet.refillCount && <p className="text-sm">リフィル可　{sheet.refillCount}回</p>}
      {sheet.remarks.length > 0 && (
        <div className="border-t border-black pt-3 text-sm">
          <p className="font-bold">備考</p>
          {sheet.remarks.map((remark) => (
            <p key={remark}>{remark}</p>
          ))}
        </div>
      )}
    </>
  );
}

/** 保険と公費の番号。自賠責、労災、自費の処方では届かない（BR-364） */
function Insurance({
  sheet: { insurerNumber, insuranceSymbol, insuranceNumber, relationship, subsidies },
}: {
  sheet: PrescriptionSheetFragment;
}) {
  const rows: [label: string, value: string][] = [
    ...subsidies.flatMap(({ payerNumber, recipientNumber }): [string, string][] => [
      ["公費負担者番号", payerNumber],
      ["公費の受給者番号", recipientNumber ?? "―"],
    ]),
    ...(insurerNumber
      ? ([
          ["保険者番号", insurerNumber],
          ["記号と番号", [insuranceSymbol, insuranceNumber].filter(Boolean).join("・")],
          ["区分", relationship ?? "―"],
        ] satisfies [string, string][])
      : []),
  ];
  return rows.length > 0 && <PrintRows rows={rows} />;
}
