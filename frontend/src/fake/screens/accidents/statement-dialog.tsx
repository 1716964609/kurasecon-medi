"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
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
import { CertificateSheet } from "@/features/accidents/certificate-sheets";
import { STATEMENT_VARIANT } from "@/features/accidents/labels";
import { StatementSheet, type StatementSheetData } from "@/features/accidents/statement-sheet";
import type { Statement } from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { insurerNameOf } from "./combination";
import {
  buildStatement,
  delayTone,
  hasConsent,
  overdueDays,
  paidOf,
  revisedDraft,
  type StatementDraft,
} from "./statements";
import { useAccidents } from "./use-accidents";

function sheetOf(data: FakeData, statement: Omit<Statement, "id" | "version" | "status">): StatementSheetData {
  const accident = data.accidents.find((a) => a.id === statement.accidentId)!;
  const certificate = data.accidentCertificates.find((c) => c.id === statement.certificateId);
  const { name, address, phone } = data.institution;
  const { totals } = statement;
  const yen = (value: number) => Math.round(value / 1000);
  return {
    ...statement,
    ...totals,
    amounts: {
      technical: yen(totals.technical),
      medicine: yen(totals.medicine),
      examination: yen(totals.examination),
      other: yen(totals.other),
      total: totals.total,
    },
    patient: data.patients.find((p) => p.id === accident.patientId)!,
    accidentDate: accident.accidentDate,
    claimNumber: data.accidentInsurers.find((i) => i.id === statement.accidentInsurerId)?.claimNumber,
    insurer: insurerNameOf(data, statement.accidentInsurerId),
    diseases:
      certificate?.diseases.map((d) => d.name) ??
      data.diseases.filter((d) => d.accidentId === accident.id).map((d) => d.displayName),
    institution: { name, address, phone },
    isHealthInsurance: data.paymentRoutes.find((r) => r.id === statement.routeId)?.method === "健康保険",
  };
}

/** D32 診療報酬明細書。作る前の確認、送付、作り直し（UC-084、UC-086、UC-087） */
export function StatementDialog({
  draft,
  statementId,
  onConfirm,
  onClose,
}: {
  /** まだ作っていないとき */
  draft?: StatementDraft;
  statementId?: string;
  /** 確定して、新しい明細書ができたとき */
  onConfirm?: (id: string) => void;
  onClose: () => void;
}) {
  const { data } = useFakeStore();
  const { today, confirmStatement, sendStatement, setDueDate } = useAccidents();
  const [currentId, setCurrentId] = useState(statementId);
  const [isPrinting, setIsPrinting] = useState(false);
  const [dialog, setDialog] = useState<"送付" | "予定日" | "委任" | null>(null);
  /** 患者が受け取りを病院に任せたときの送り先（UC-086 の A3） */
  const [mandatedTo, setMandatedTo] = useState<string>();

  const statement = data.statements.find((s) => s.id === currentId);
  const newer = statement && revisedDraft(data, statement);
  const [isRevising, setIsRevising] = useState(false);
  const target = isRevising ? newer : statement ? undefined : draft;
  const mandate =
    isRevising && statement?.purpose === "委任による請求" ? statement.accidentInsurerId : target && mandatedTo;
  const content = target ? buildStatement(data, target, mandate) : statement;
  if (!content) return null;

  const sheet = sheetOf(data, content);
  const { patientId } = data.accidents.find((a) => a.id === content.accidentId)!;
  const patient = data.patients.find((p) => p.id === patientId)!;
  const certificate = data.accidentCertificates.find((c) => c.id === content.certificateId);
  const isForPatient = content.purpose === "患者に交付";
  const items = sheet.isHealthInsurance ? ["診療報酬明細書"] : ["診断書", "診療報酬明細書"];
  const canHandOver = isForPatient || hasConsent(data, content.accidentInsurerId, items, today);
  const overdue = statement ? overdueDays(data, statement) : 0;
  const missing = [...(target?.missing ?? []), ...(mandate !== undefined && !canHandOver ? ["同意書がない"] : [])];
  const liabilityInsurers = data.accidentInsurers.filter(
    (i) => i.accidentId === content.accidentId && i.role === "相手の自賠責",
  );

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-3rem)] flex-col sm:max-w-5xl">
        <DialogHeader>
          <DialogTitle>{target ? (isRevising ? "明細書を作り直す" : "明細書を作る") : "診療報酬明細書"}</DialogTitle>
          <DialogDescription>
            {sheet.patient.name}　{formatMonth(content.periodStart)}分　{content.scope}　{content.purpose}
          </DialogDescription>
        </DialogHeader>
        <div className="grid min-h-0 grid-cols-[1fr_16rem] gap-5 overflow-y-auto">
          <div className="bg-white p-6 ring-1 ring-border">
            <StatementSheet sheet={sheet} />
          </div>
          <div className="flex flex-col gap-3">
            {statement && !isRevising && (
              <dl className="grid grid-cols-[auto_1fr] items-center gap-x-3 gap-y-1.5 rounded-lg bg-muted px-4 py-3">
                <dt className="text-muted-foreground">状態</dt>
                <dd className="text-right">
                  <Badge variant={STATEMENT_VARIANT[statement.status]}>{statement.status}</Badge>
                </dd>
                <dt className="text-muted-foreground">版</dt>
                <dd className="text-right">第 {statement.version} 版</dd>
                {statement.sentOn && (
                  <>
                    <dt className="text-muted-foreground">{isForPatient ? "渡した日" : "送付日"}</dt>
                    <dd className="text-right">{formatShortDate(statement.sentOn)}</dd>
                  </>
                )}
                {statement.dueOn && (
                  <>
                    <dt className="text-muted-foreground">入金予定日</dt>
                    <dd className="text-right">{formatShortDate(statement.dueOn)}</dd>
                    <dt className="text-muted-foreground">入金額</dt>
                    <dd className="text-right">{formatYen(paidOf(data, statement.id))}</dd>
                  </>
                )}
              </dl>
            )}
            {missing.map((item) => (
              <Notice key={item} tone="problem" title={item}>
                そろってから、明細書を確定できます。
              </Notice>
            ))}
            {target?.route.method === "窓口で全額" &&
              !isRevising &&
              (mandate !== undefined ? (
                <Notice
                  tone="info"
                  title="受け取りを病院に任されています"
                  action="患者に渡す形に戻す"
                  onAction={() => setMandatedTo(undefined)}
                >
                  {insurerNameOf(data, mandate)} に送ります。支払方法は「窓口で全額」のまま変わりません。
                </Notice>
              ) : (
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={liabilityInsurers.length === 0}
                  title={liabilityInsurers.length === 0 ? "先に、相手の自賠責の会社を登録してください" : undefined}
                  onClick={() => setDialog("委任")}
                >
                  受け取りを病院に任せるとき
                </Button>
              ))}
            {!target && !canHandOver && (
              <Notice tone="problem" title="渡せる同意がありません">
                同意がないか、取り消されています。印刷と送付はできません。
              </Notice>
            )}
            {newer && !isRevising && statement?.status !== "取消済" && (
              <Notice tone="problem" title="請求後変更" action="新しい版を作る" onAction={() => setIsRevising(true)}>
                確定した後に会計が変わりました。今の会計では {formatYen(buildStatement(data, newer).totals.total)}{" "}
                です。
              </Notice>
            )}
            {isRevising && statement && (
              <Notice tone="info">
                確定すると、第 {statement.version} 版は「取消済」になります。文書料は、もう一度は加えません。
              </Notice>
            )}
            {overdue > 0 && <Notice tone={delayTone(overdue)}>入金予定日を {overdue} 日過ぎています。</Notice>}
            {!sheet.isHealthInsurance && (
              <p className="text-xs text-muted-foreground">
                技術と診察には {content.rates.ratePercent}% を加えています。薬剤等、その他、文書料には加えません。
              </p>
            )}
          </div>
        </div>
        <DialogFooter>
          {statement && !target && (
            <>
              {statement.status === "確定" && (
                <Button
                  className="mr-auto"
                  variant="secondary"
                  disabled={!canHandOver}
                  onClick={() => setDialog("送付")}
                >
                  {isForPatient ? "渡した日を登録" : "送付日を登録"}
                </Button>
              )}
              {statement.dueOn && statement.status === "送付済" && (
                <Button className="mr-auto" variant="ghost" onClick={() => setDialog("予定日")}>
                  入金予定日を直す
                </Button>
              )}
              <Button
                variant="secondary"
                disabled={!canHandOver || statement.status === "取消済"}
                onClick={() => setIsPrinting(true)}
              >
                {certificate ? "明細書と診断書を印刷" : "明細書を印刷"}
              </Button>
            </>
          )}
          <Button
            variant={target ? "secondary" : "default"}
            onClick={isRevising ? () => setIsRevising(false) : onClose}
          >
            {target ? "やめる" : "閉じる"}
          </Button>
          {target && (
            <Button
              disabled={missing.length > 0}
              onClick={() => {
                const id = confirmStatement(target, isRevising ? statement : undefined, mandate);
                setCurrentId(id);
                onConfirm?.(id);
                setIsRevising(false);
              }}
            >
              確定する
            </Button>
          )}
        </DialogFooter>

        <PrintDialog
          open={isPrinting}
          onOpenChange={setIsPrinting}
          title={isForPatient ? "患者に渡す書類" : "保険会社に送る書類"}
          fileName={["自賠責の明細書", sheet.patient.patientNumber]}
          pages={[
            <StatementSheet key="statement" sheet={sheet} />,
            ...(certificate
              ? [
                  <CertificateSheet
                    key="certificate"
                    certificate={certificate}
                    patient={patient}
                    institution={sheet.institution}
                  />,
                ]
              : []),
          ]}
        />
        {dialog === "委任" && (
          <FormDialog
            open
            onOpenChange={(open) => !open && setDialog(null)}
            title="受け取りを病院に任せる"
            description="患者の代わりに、病院が相手の自賠責の会社に請求します。限度額を超えた分は、患者の未収として残ります。"
            fields={[
              {
                name: "insurer",
                label: "送り先",
                type: "select",
                options: liabilityInsurers.map((i) => ({
                  value: i.id,
                  label: insurerNameOf(data, i.id) ?? "",
                })),
                required: true,
              },
              {
                name: "hasLetter",
                label: "委任状を受け取り、患者のファイルに保存した",
                type: "check",
              },
            ]}
            initial={{ insurer: liabilityInsurers[0]?.id ?? "" }}
            validate={({ hasLetter }) => ({
              hasLetter: hasLetter ? undefined : "委任状がないと、請求できません。",
            })}
            action="決める"
            onSave={({ insurer }) => {
              setMandatedTo(insurer);
              setDialog(null);
            }}
          />
        )}
        {statement && dialog && dialog !== "委任" && (
          <FormDialog
            open
            onOpenChange={(open) => !open && setDialog(null)}
            title={dialog === "予定日" ? "入金予定日を直す" : isForPatient ? "患者に渡した日" : "保険会社に送った日"}
            description={dialog === "送付" && !isForPatient ? "入金予定日は、送付日の翌月末日になります。" : undefined}
            fields={[{ name: "date", label: "日付", type: "date", required: true }]}
            initial={{ date: dialog === "予定日" ? statement.dueOn! : today }}
            validate={({ date }) => ({
              date: dialog === "送付" && date > today ? "未来の日付は選べません。" : undefined,
            })}
            onSave={({ date }) => {
              if (dialog === "送付") sendStatement(statement, date);
              else setDueDate(statement.id, date);
              setDialog(null);
            }}
          />
        )}
      </DialogContent>
    </Dialog>
  );
}
