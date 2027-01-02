"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { CertificateSheet, DisabilitySheet } from "@/features/accidents/certificate-sheets";
import { ACCIDENT_VARIANT, CERTIFICATE_VARIANT, METHOD_VARIANT, STATEMENT_VARIANT } from "@/features/accidents/labels";
import type {
  Accident,
  AccidentCertificate,
  AccidentInsurer,
  DisabilityCertificate,
  DisclosureConsent,
} from "@/features/accidents/types";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { daysBetween, formatDate, formatDateTime, formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useUrlFilters } from "@/lib/use-url-filters";
import { CertificateDialog, DisabilityDialog } from "./certificate-dialog";
import { insurerNameOf, routeOn, routesOf, waitingLabel } from "./combination";
import { AccidentDialog, ConsentDialog, ContactDialog, EndingDialog, InsurerDialog } from "./dialogs";
import { RouteDialog } from "./route-dialog";
import { StatementDialog } from "./statement-dialog";
import {
  accumulatedCost,
  buildStatement,
  certificateFor,
  claimLimits,
  delayTone,
  draftsOf,
  isLive,
  overdueDays,
  statementOf,
  type StatementDraft,
} from "./statements";
import { useAccidents } from "./use-accidents";

type Dialog =
  | { kind: "事故"; accident?: Accident }
  | { kind: "保険会社"; insurer?: AccidentInsurer }
  | { kind: "支払方法" | "傷病届" | "同意" | "連絡" | "終わり" | "後遺障害" | "後遺障害を渡す" }
  | { kind: "診断書"; month: string; certificate?: AccidentCertificate }
  | { kind: "明細書"; draft?: StatementDraft; statementId?: string }
  | { kind: "診断書を印刷"; certificate: AccidentCertificate }
  | { kind: "後遺障害を印刷"; certificate: DisabilityCertificate }
  | { kind: "同意を取り消す"; consent: DisclosureConsent };

/** S41 患者の交通事故（UC-080、UC-081、UC-083、UC-086～089） */
export const PatientAccidentsScreen = withPatient(function PatientAccidents({ patient }: { patient: Patient }) {
  const { data } = useFakeStore();
  const { params, setParam } = useUrlFilters();
  const [isAdding, setIsAdding] = useState(false);
  const accidents = data.accidents
    .filter((a) => a.patientId === patient.id)
    .sort((a, b) => b.accidentDate.localeCompare(a.accidentDate));
  const accident = accidents.find((a) => a.id === params.get("accident")) ?? accidents[0];

  if (!accident) {
    return (
      <PatientLayout patient={patient} currentTab="交通事故">
        <div className="flex flex-col items-start gap-4">
          <p>交通事故の登録はありません。</p>
          <Button onClick={() => setIsAdding(true)}>交通事故を登録</Button>
        </div>
        {isAdding && <AccidentDialog patientId={patient.id} onClose={() => setIsAdding(false)} />}
      </PatientLayout>
    );
  }
  return (
    <AccidentDetail
      key={accident.id}
      patient={patient}
      accident={accident}
      accidents={accidents}
      onSelect={(id) => setParam("accident", id)}
    />
  );
});

function AccidentDetail({
  patient,
  accident,
  accidents,
  onSelect,
}: {
  patient: Patient;
  accident: Accident;
  accidents: Accident[];
  onSelect: (id: string) => void;
}) {
  const { data } = useFakeStore();
  const { today, isDoctor, fileIllnessReport, revokeConsent, handDisabilityCertificate } = useAccidents();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);

  const routes = routesOf(data, accident.id);
  const current = routeOn(data, accident.id, today);
  const isWork = routes.some((r) => r.method === "労災");
  const insurers = data.accidentInsurers.filter((i) => i.accidentId === accident.id);
  const consents = data.disclosureConsents.filter((c) => c.accidentId === accident.id);
  const contacts = data.insurerContacts
    .filter((c) => c.accidentId === accident.id)
    .sort((a, b) => b.contactedAt.localeCompare(a.contactedAt));
  const disability = data.disabilityCertificates.find((c) => c.accidentId === accident.id && c.status !== "差し替え済");
  const insurerName = (id?: string) => insurerNameOf(data, id) ?? "―";
  const limits = claimLimits(accident);
  const months = monthRows();

  /** 診療月ごとに、会計、診断書、明細書がどこまで進んだか */
  function monthRows() {
    const drafts = draftsOf(data, accident).map((draft) => ({ draft, statement: statementOf(data, draft) }));
    const made = data.statements.filter((s) => s.accidentId === accident.id && isLive(s));
    return [
      ...drafts.map(({ draft, statement }) => ({
        id: draft.key,
        month: draft.month,
        scope: draft.scope,
        periodStart: draft.periodStart,
        periodEnd: draft.periodEnd,
        draft: statement ? undefined : draft,
        statement,
        amount: statement?.totals.total ?? buildStatement(data, draft).totals.total,
        method: draft.route.method,
      })),
      // 会計が見本にない月も、作った明細書があれば出す
      ...made
        .filter((s) => !drafts.some((d) => d.statement?.id === s.id))
        .map((statement) => ({
          id: `s${statement.id}`,
          month: statement.periodStart.slice(0, 7),
          scope: statement.scope,
          periodStart: statement.periodStart,
          periodEnd: statement.periodEnd,
          draft: undefined,
          statement,
          amount: statement.totals.total,
          method: data.paymentRoutes.find((r) => r.id === statement.routeId)!.method,
        })),
    ].sort((a, b) => b.periodStart.localeCompare(a.periodStart));
  }

  return (
    <PatientLayout
      patient={patient}
      currentTab="交通事故"
      panel={
        <>
          <div className="px-1 pb-1">
            <p className="text-xs text-muted-foreground">今の支払方法</p>
            {current ? (
              <>
                <Badge variant={METHOD_VARIANT[current.method]} className="mt-1">
                  {current.method}
                </Badge>
                {current.accidentInsurerId && <p className="mt-1">{insurerName(current.accidentInsurerId)}</p>}
              </>
            ) : (
              <p className="font-bold">治療は終わっています</p>
            )}
          </div>
          {current?.method === "確認中" && (
            <Notice tone="pending" title="支払方法が決まっていません">
              {waitingLabel(current.startDate, today)}決まるまで、会計は確定できません。
            </Notice>
          )}
          {current?.illnessReport === "未提出" && (
            <Notice
              tone="pending"
              title="傷病届が未提出"
              action="提出日を登録"
              onAction={() => setDialog({ kind: "傷病届" })}
            >
              患者に、保険者へ出すよう伝えてください。会計とレセプトは止まりません。
            </Notice>
          )}
          <dl hidden={isWork} className="flex flex-col gap-2 rounded-lg bg-background px-3.5 py-3 [&[hidden]]:hidden">
            <div>
              <dt className="text-xs text-muted-foreground">自院が計算した診療費の合計</dt>
              <dd className="text-lg font-bold">{formatYen(accumulatedCost(data, accident))}</dd>
              <dd className="text-xs text-muted-foreground">
                ほかの医療機関の分、休業損害、慰謝料は入っていません。限度額の残りは、ここでは分かりません。
              </dd>
            </div>
            {limits.map(({ label, lastDay }) => (
              <div key={label}>
                <dt className="text-xs text-muted-foreground">自賠責に請求できる最後の日（{label}）</dt>
                <dd className={daysBetween(today, lastDay) <= 30 ? "font-bold text-pending" : "font-medium"}>
                  {formatDate(lastDay)}
                  {daysBetween(today, lastDay) <= 30 && `　あと ${daysBetween(today, lastDay)} 日`}
                </dd>
              </div>
            ))}
          </dl>
          <ActionGroup hidden={isWork || accident.status !== "治療中"}>
            <ActionItem className="font-bold" onClick={() => setDialog({ kind: "支払方法" })}>
              {current?.method === "確認中" ? "支払方法を決める" : "支払方法を切り替える"}
            </ActionItem>
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => setDialog({ kind: "連絡" })}>連絡を記録</ActionItem>
            <ActionItem onClick={() => setDialog({ kind: "同意" })}>同意書を登録</ActionItem>
          </ActionGroup>
          <ActionGroup>
            <ActionItem
              disabled={!isDoctor}
              title={isDoctor ? undefined : "治癒と症状固定は、医師が決めます"}
              onClick={() => setDialog({ kind: "終わり" })}
            >
              {accident.status === "治療中" ? "治療の終わり" : "治療の終わりを直す"}
            </ActionItem>
            {accident.status === "症状固定" && (
              <ActionItem onClick={() => setDialog({ kind: "後遺障害" })}>
                {disability
                  ? disability.status === "確定"
                    ? "後遺障害診断書を直す"
                    : "後遺障害診断書の続き"
                  : "後遺障害診断書"}
              </ActionItem>
            )}
          </ActionGroup>
          <ActionGroup>
            <ActionItem onClick={() => setDialog({ kind: "事故" })}>別の事故を登録</ActionItem>
          </ActionGroup>
        </>
      }
    >
      {accidents.length > 1 && (
        <div role="group" aria-label="事故" className="flex flex-wrap gap-1.5">
          {accidents.map((a) => (
            <Button
              key={a.id}
              size="sm"
              variant={a.id === accident.id ? "default" : "secondary"}
              aria-pressed={a.id === accident.id}
              onClick={() => onSelect(a.id)}
            >
              {formatShortDate(a.accidentDate)} の事故
            </Button>
          ))}
        </div>
      )}

      <Section
        title={`${formatDate(accident.accidentDate)} の事故`}
        actions={
          <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "事故", accident })}>
            直す
          </Button>
        }
      >
        <dl className="grid grid-cols-[7rem_1fr_7rem_1fr] gap-y-2.5 rounded-lg bg-muted px-5 py-4">
          <Item label="状態">
            <Badge variant={ACCIDENT_VARIANT[accident.status]}>{accident.status}</Badge>
            {accident.endedOn && `　${formatShortDate(accident.endedOn)}　医師 ${accident.endedBy}`}
          </Item>
          <Item label="自院の初診日">{formatShortDate(accident.firstVisitOn)}</Item>
          <Item label="仕事中か通勤中">
            {accident.workRelation === "不明" ? <Badge variant="pending">不明</Badge> : accident.workRelation}
          </Item>
          <Item label="患者の状況">
            {[accident.situation, accident.accidentTime, accident.place].filter(Boolean).join("　")}
          </Item>
          <Item label="相手の状況">{accident.counterpart}</Item>
          <Item label="警察への届出">{accident.policeReport}</Item>
          <Item label="けがをした部位">{accident.injuredSite}</Item>
          <Item label="前の医療機関">{accident.previousInstitution}</Item>
          {accident.endChangedReason && <Item label="直した理由">{accident.endChangedReason}</Item>}
        </dl>
      </Section>

      <Section title="支払方法" note="だれが診療費を払うかを、期間ごとに持ちます">
        <DataTable
          rows={[...routes].reverse()}
          title={(r) => r.method}
          titleHeader="方法"
          detail={(r) => (r.copaymentPayer === "保険会社" ? "一部負担金は保険会社が払う" : undefined)}
          columns={[
            {
              header: "期間",
              width: "w-44",
              cell: (r) => `${formatShortDate(r.startDate)}～${r.endDate ? formatShortDate(r.endDate) : ""}`,
            },
            { header: "支払う会社", width: "w-40", cell: (r) => insurerName(r.accidentInsurerId) },
            {
              header: "内容",
              wrap: true,
              width: "w-2/5",
              cell: (r) =>
                [
                  r.coveredRange && `認めた範囲：${r.coveredRange}`,
                  r.explainedOn && `${formatShortDate(r.explainedOn)} に説明`,
                  r.illnessReport && `傷病届：${r.illnessReport}`,
                  r.endReason && r.endReason !== "決定" && r.endReason,
                  r.endNote,
                ]
                  .filter(Boolean)
                  .join("　") || "―",
            },
          ]}
        />
      </Section>

      <Section
        title="月ごとの書類"
        note={isWork ? "労災の請求は、レセプト一覧で行います" : "会計を確定し、診断書がそろうと、明細書を作れます"}
      >
        <DataTable
          rows={months}
          title={(row) => formatMonth(row.month)}
          titleHeader="診療月"
          detail={(row) => `${row.scope}　${row.method}`}
          empty={isWork ? "労災の分は、ここには出ません。" : "事故の分の会計は、まだありません。"}
          columns={[
            { header: "請求額", width: "w-28", align: "right", cell: (row) => formatYen(row.amount) },
            {
              header: "診断書",
              width: "w-44",
              cell: (row) => {
                const certificate = certificateFor(data, accident.id, row.periodStart, row.periodEnd);
                if (row.method === "健康保険") return "―";
                return certificate ? (
                  <span className="flex items-center gap-1">
                    <Badge variant={CERTIFICATE_VARIANT[certificate.status]}>{certificate.status}</Badge>
                    <Button
                      variant="ghost"
                      size="xs"
                      onClick={() => setDialog({ kind: "診断書", month: row.month, certificate })}
                    >
                      {certificate.status === "確定" ? "直す" : "続き"}
                    </Button>
                    <Button variant="ghost" size="xs" onClick={() => setDialog({ kind: "診断書を印刷", certificate })}>
                      見る
                    </Button>
                  </span>
                ) : (
                  <Button variant="secondary" size="xs" onClick={() => setDialog({ kind: "診断書", month: row.month })}>
                    {isDoctor ? "書く" : "下書きを作る"}
                  </Button>
                );
              },
            },
            {
              header: "明細書",
              width: "w-52",
              cell: ({ draft, statement }) => {
                if (statement) {
                  const overdue = overdueDays(data, statement);
                  return (
                    <span className="flex items-center gap-1">
                      <Badge variant={overdue > 0 ? delayTone(overdue) : STATEMENT_VARIANT[statement.status]}>
                        {overdue > 0 ? `入金が ${overdue} 日遅れ` : statement.status}
                      </Badge>
                      <Button
                        variant="ghost"
                        size="xs"
                        onClick={() => setDialog({ kind: "明細書", statementId: statement.id })}
                      >
                        見る
                      </Button>
                    </span>
                  );
                }
                if (!draft) return "―";
                if (draft.isOngoing) return <span className="text-muted-foreground">診療中の月</span>;
                return draft.missing.length > 0 ? (
                  <span className="flex flex-wrap gap-1">
                    {draft.missing.map((item) => (
                      <Badge key={item} variant="pending">
                        {item}
                      </Badge>
                    ))}
                  </span>
                ) : (
                  <Button variant="secondary" size="xs" onClick={() => setDialog({ kind: "明細書", draft })}>
                    作る
                  </Button>
                );
              },
            },
          ]}
        />
      </Section>

      {disability && (
        <Section title="後遺障害診断書">
          <div className="flex items-center gap-2 rounded-lg bg-muted px-5 py-3">
            <Badge variant={CERTIFICATE_VARIANT[disability.status]}>{disability.status}</Badge>
            <span>
              第 {disability.version} 版　症状固定日 {formatShortDate(disability.symptomFixedOn)}
              {disability.handedOn && `　${formatShortDate(disability.handedOn)} に${disability.handedTo}へ渡した`}
            </span>
            {accident.endedOn !== disability.symptomFixedOn && (
              <Badge variant="problem">症状固定日が変わったので、新しい版が要ります</Badge>
            )}
            <span className="ml-auto flex gap-1.5">
              <Button
                variant="secondary"
                size="xs"
                onClick={() => setDialog({ kind: "後遺障害を印刷", certificate: disability })}
              >
                見る
              </Button>
              {disability.status === "確定" && !disability.handedOn && (
                <Button variant="secondary" size="xs" onClick={() => setDialog({ kind: "後遺障害を渡す" })}>
                  渡した日を登録
                </Button>
              )}
            </span>
          </div>
        </Section>
      )}

      <Section
        title="保険会社"
        actions={
          <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "保険会社" })}>
            足す
          </Button>
        }
      >
        <DataTable
          rows={insurers}
          title={(i) => insurerName(i.id)}
          titleHeader="会社"
          empty="まだ分からないときは、空のままでかまいません。"
          columns={[
            { header: "役割", width: "w-36", cell: (i) => i.role },
            { header: "受付番号", width: "w-36", cell: (i) => i.claimNumber ?? i.policyNumber ?? "―" },
            {
              header: "担当者",
              width: "w-44",
              cell: (i) => [i.contactPerson, i.contactPhone].filter(Boolean).join("　") || "―",
            },
            {
              header: "操作",
              width: "w-18",
              cell: (insurer) => (
                <Button variant="ghost" size="xs" onClick={() => setDialog({ kind: "保険会社", insurer })}>
                  直す
                </Button>
              ),
            },
          ]}
        />
      </Section>

      <Section title="情報を渡す同意" note="渡す相手と内容ごとに要ります">
        <DataTable
          rows={consents}
          title={(c) => insurerName(c.accidentInsurerId)}
          titleHeader="渡す相手"
          empty="同意書はまだありません。同意がないと、保険会社に文書を渡せません。"
          columns={[
            { header: "渡してよいもの", width: "w-2/5", wrap: true, cell: (c) => c.items.join("、") },
            { header: "同意日", width: "w-32", cell: (c) => `${formatShortDate(c.consentedOn)}　${c.signer}` },
            {
              header: "状態",
              width: "w-44",
              cell: (consent) =>
                consent.revokedOn ? (
                  <Badge variant="outline">{formatShortDate(consent.revokedOn)} に取消</Badge>
                ) : (
                  <span className="flex items-center gap-1">
                    <Badge variant="done">有効</Badge>
                    <Button
                      variant="ghost"
                      size="xs"
                      className="text-muted-foreground"
                      onClick={() => setDialog({ kind: "同意を取り消す", consent })}
                    >
                      取り消す
                    </Button>
                  </span>
                ),
            },
          ]}
        />
      </Section>

      <Section title="保険会社との連絡">
        {contacts.length === 0 ? (
          <p className="rounded-lg bg-muted px-4 py-6 text-center text-muted-foreground">記録はまだありません。</p>
        ) : (
          <ol className="divide-y border-b">
            {contacts.map((c) => (
              <li key={c.id} className="flex gap-4 py-2.5">
                <span className="w-36 flex-none text-muted-foreground">{formatDateTime(c.contactedAt)}</span>
                <div className="min-w-0">
                  <p className="font-bold">
                    {c.kind}
                    <span className="ml-3 text-xs font-normal text-muted-foreground">
                      {[
                        insurerNameOf(data, c.accidentInsurerId),
                        c.direction === "受けた" ? "相手から" : "こちらから",
                        c.by,
                      ]
                        .filter(Boolean)
                        .join("　")}
                    </span>
                  </p>
                  <p className="whitespace-pre-wrap">{c.content}</p>
                </div>
              </li>
            ))}
          </ol>
        )}
      </Section>

      {dialog?.kind === "事故" && (
        <AccidentDialog
          patientId={patient.id}
          accident={dialog.accident}
          onClose={(id) => {
            close();
            if (id) onSelect(id);
          }}
        />
      )}
      {dialog?.kind === "保険会社" && (
        <InsurerDialog accidentId={accident.id} insurer={dialog.insurer} onClose={close} />
      )}
      {dialog?.kind === "支払方法" && <RouteDialog accident={accident} onClose={close} />}
      {dialog?.kind === "傷病届" && current && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="第三者行為による傷病届"
          description="患者が保険者に出したことを、確かめてから登録します。"
          fields={[{ name: "date", label: "届を出した日", type: "date", required: true }]}
          initial={{ date: today }}
          validate={({ date }) => ({ date: date > today ? "未来の日付は選べません。" : undefined })}
          onSave={({ date }) => {
            fileIllnessReport(current.id, date);
            close();
          }}
        />
      )}
      {dialog?.kind === "同意" && <ConsentDialog accidentId={accident.id} onClose={close} />}
      {dialog?.kind === "連絡" && <ContactDialog accidentId={accident.id} onClose={close} />}
      {dialog?.kind === "終わり" && <EndingDialog accident={accident} onClose={close} />}
      {dialog?.kind === "診断書" && (
        <CertificateDialog accident={accident} month={dialog.month} certificate={dialog.certificate} onClose={close} />
      )}
      {dialog?.kind === "後遺障害" && <DisabilityDialog accident={accident} certificate={disability} onClose={close} />}
      {dialog?.kind === "明細書" && (
        <StatementDialog draft={dialog.draft} statementId={dialog.statementId} onClose={close} />
      )}
      {dialog?.kind === "後遺障害を渡す" && disability && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="後遺障害診断書を渡した日"
          fields={[
            {
              name: "handedTo",
              label: "渡した相手",
              type: "select",
              options: ["患者", "保険会社"],
              required: true,
              width: "half",
            },
            { name: "handedOn", label: "日付", type: "date", required: true, width: "half" },
          ]}
          initial={{ handedTo: "患者", handedOn: today }}
          validate={({ handedTo }) => ({
            handedTo:
              handedTo === "保険会社" && !consents.some((c) => !c.revokedOn && c.items.includes("後遺障害診断書"))
                ? "後遺障害診断書を渡す同意がありません。先に同意書を登録してください。"
                : undefined,
          })}
          onSave={({ handedTo, handedOn }) => {
            handDisabilityCertificate(disability.id, handedTo as DisabilityCertificate["handedTo"], handedOn);
            close();
          }}
        />
      )}
      <ConfirmDialog
        open={dialog?.kind === "同意を取り消す"}
        onOpenChange={(open) => !open && close()}
        title="同意を取り消しますか"
        description="今日から、この保険会社に向けた文書を印刷も送付もできなくなります。一括対応のときは、支払方法も切り替えてください。"
        action="取り消す"
        onConfirm={() => dialog?.kind === "同意を取り消す" && revokeConsent(dialog.consent.id)}
      />
      <PrintDialog
        open={dialog?.kind === "診断書を印刷" || dialog?.kind === "後遺障害を印刷"}
        onOpenChange={(open) => !open && close()}
        title="診断書のプレビュー"
        fileName={["診断書", patient.patientNumber]}
      >
        {dialog?.kind === "診断書を印刷" && (
          <CertificateSheet certificate={dialog.certificate} patient={patient} institution={data.institution} />
        )}
        {dialog?.kind === "後遺障害を印刷" && (
          <DisabilitySheet
            certificate={dialog.certificate}
            accidentDate={accident.accidentDate}
            patient={patient}
            institution={data.institution}
          />
        )}
      </PrintDialog>
    </PatientLayout>
  );
}

function Item({ label, children }: { label: string; children?: React.ReactNode }) {
  return (
    <>
      <dt className="text-muted-foreground">{label}</dt>
      <dd>{children || "―"}</dd>
    </>
  );
}
