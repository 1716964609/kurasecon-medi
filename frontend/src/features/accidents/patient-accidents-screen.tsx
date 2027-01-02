"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { PatientLayout, withPatient, type PatientScreenProps } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import {
  daysBetween,
  formatDate,
  formatDateTime,
  formatMonth,
  formatPeriod,
  formatShortDate,
  toLocal,
} from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction } from "@/lib/query";
import { useMe, useStaffName } from "@/lib/use-me";
import { useUrlFilters } from "@/lib/use-url-filters";
import { AccidentDialog, ConsentDialog, ContactDialog, InsurerDialog } from "./accident-dialogs";
import {
  currentRoute,
  insurerOptions,
  useAccidentMonths,
  usePatientAccidents,
  type AccidentMonth,
  type Certificate,
  type Insurer,
  type ResidualCertificate,
  type TrafficAccident,
} from "./accidents";
import { CertificateDialog, CertificatePrint } from "./certificate-dialog";
import { EndingDialog, HandoverDialog, ResidualDialog, ResidualPrint } from "./ending-dialogs";
import { ACCIDENT_VARIANT, CERTIFICATE_VARIANT, DELAY_TONE, METHOD_VARIANT, STATEMENT_VARIANT } from "./labels";
import { canChangeRoute, RouteDialog } from "./route-dialog";
import { StatementDialog } from "./statement-dialog";
import { monthKey } from "./statements";

const RECORD_ILLNESS_REPORT = graphql(`
  mutation RecordIllnessReport($routeId: Long!, $on: Date!) {
    recordIllnessReport(routeId: $routeId, on: $on) {
      accident {
        id
      }
    }
  }
`);

const REVOKE_CONSENT = graphql(`
  mutation RevokeDisclosureConsent($id: Long!, $on: Date!) {
    revokeDisclosureConsent(id: $id, on: $on) {
      accident {
        id
      }
    }
  }
`);

type Dialog =
  | { kind: "事故"; accident?: TrafficAccident["accident"] }
  | { kind: "保険会社"; insurer?: Insurer }
  | { kind: "支払方法" | "同意" | "連絡" | "終わり" | "後遺障害" }
  | { kind: "後遺障害を印刷" | "後遺障害を渡す"; id: number }
  | { kind: "傷病届"; routeId: number }
  | { kind: "診断書"; month: string }
  | { kind: "診断書を印刷"; id: number }
  | { kind: "明細書"; month: AccidentMonth }
  | { kind: "同意を取り消す"; id: number };

/** S41 患者の交通事故（UC-080、UC-081、UC-083、UC-086～089） */
export const PatientAccidentsScreen = withPatient(function PatientAccidents({ patient, now }) {
  const query = usePatientAccidents(patient.id);
  const { params, setParam } = useUrlFilters();
  const [isAdding, setIsAdding] = useState(false);
  const accidents = query.data?.patientTrafficAccidents ?? [];
  const selected = accidents.find(({ accident }) => String(accident.id) === params.get("accident")) ?? accidents[0];

  if (selected) {
    return (
      <AccidentDetail
        key={selected.accident.id}
        patient={patient}
        now={now}
        view={selected}
        accidents={accidents.map(({ accident }) => accident)}
        onSelect={(id) => setParam("accident", String(id))}
      />
    );
  }
  return (
    <PatientLayout patientId={patient.id} now={now} currentTab="交通事故">
      <Loaded query={query}>
        {() => (
          <div className="flex flex-col items-start gap-4">
            <p>交通事故の登録はありません。</p>
            <Button onClick={() => setIsAdding(true)}>交通事故を登録</Button>
          </div>
        )}
      </Loaded>
      {isAdding && (
        <AccidentDialog
          patientId={patient.id}
          today={now.slice(0, 10)}
          accidents={[]}
          onClose={() => setIsAdding(false)}
        />
      )}
    </PatientLayout>
  );
});

function AccidentDetail({
  patient,
  now,
  view,
  accidents,
  onSelect,
}: PatientScreenProps & {
  view: TrafficAccident;
  accidents: TrafficAccident["accident"][];
  onSelect: (id: number) => void;
}) {
  const act = useAction();
  const today = now.slice(0, 10);
  const isDoctor = useMe()?.staff.role === "医師";
  const staffName = useStaffName();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);

  const { accident, routes, insurers, consents, contacts, deadlines } = view;
  const current = currentRoute(view, today);
  const isWork = routes.some(({ route }) => route.method === "労災");
  const canDecide = canChangeRoute(view, current);
  const residual = view.residualCertificates.findLast(({ certificate }) => certificate.status !== "差し替え済");

  return (
    <PatientLayout
      patientId={patient.id}
      now={now}
      currentTab="交通事故"
      panel={
        <>
          <div className="px-1 pb-1">
            <p className="text-xs text-muted-foreground">今の支払方法</p>
            {current && accident.status === "治療中" ? (
              <>
                <Badge variant={METHOD_VARIANT[current.route.method]} className="mt-1">
                  {current.route.method}
                </Badge>
                {current.insurerName && <p className="mt-1">{current.insurerName}</p>}
              </>
            ) : (
              <p className="font-bold">治療は終わっています</p>
            )}
          </div>
          {current?.route.method === "確認中" && (
            <Notice tone="pending" title="支払方法が決まっていません">
              {waitingLabel(current.route.startDate, today)}決まるまで、会計は確定できません。
            </Notice>
          )}
          {current?.route.illnessReportStatus === "未提出" && (
            <Notice
              tone="pending"
              title="傷病届が未提出"
              action="提出日を登録"
              onAction={() => setDialog({ kind: "傷病届", routeId: current.route.id })}
            >
              患者に、保険者へ出すよう伝えてください。会計とレセプトは止まりません。
            </Notice>
          )}
          {view.notices.map((notice) => (
            <Notice key={notice} tone="info">
              {notice}
            </Notice>
          ))}
          {!isWork && (
            <dl className="flex flex-col gap-2 rounded-lg bg-background px-3.5 py-3">
              <div>
                <dt className="text-xs text-muted-foreground">自院が計算した診療費の合計</dt>
                <dd className="text-lg font-bold">{formatYen(Number(view.calculatedTotal ?? 0))}</dd>
                <dd className="text-xs text-muted-foreground">
                  ほかの医療機関の分、休業損害、慰謝料は入っていません。限度額の残りは、ここでは分かりません。
                </dd>
              </div>
              {deadlines.map(({ kind, lastDay, daysLeft }) => (
                <div key={kind}>
                  <dt className="text-xs text-muted-foreground">自賠責に請求できる最後の日（{kind}）</dt>
                  <dd className={daysLeft <= 30 ? "font-bold text-pending" : "font-medium"}>
                    {formatDate(lastDay)}
                    {daysLeft < 0 ? "　過ぎています" : daysLeft <= 30 && `　あと ${daysLeft} 日`}
                  </dd>
                </div>
              ))}
            </dl>
          )}
          {canDecide && (
            <ActionGroup>
              <ActionItem className="font-bold" onClick={() => setDialog({ kind: "支払方法" })}>
                {current?.route.method === "確認中" ? "支払方法を決める" : "支払方法を切り替える"}
              </ActionItem>
            </ActionGroup>
          )}
          <ActionGroup>
            <ActionItem onClick={() => setDialog({ kind: "連絡" })}>連絡を記録</ActionItem>
            <ActionItem onClick={() => setDialog({ kind: "同意" })}>同意書を登録</ActionItem>
          </ActionGroup>
          {isDoctor && (
            <ActionGroup>
              <ActionItem onClick={() => setDialog({ kind: "終わり" })}>
                {accident.status === "治療中" ? "治療の終わり" : "治療の終わりを直す"}
              </ActionItem>
              {accident.status === "症状固定" && (
                <ActionItem onClick={() => setDialog({ kind: "後遺障害" })}>
                  {!residual
                    ? "後遺障害診断書"
                    : residual.certificate.status === "確定"
                      ? "後遺障害診断書を直す"
                      : "後遺障害診断書の続き"}
                </ActionItem>
              )}
            </ActionGroup>
          )}
          <ActionGroup>
            <ActionItem onClick={() => setDialog({ kind: "事故" })}>別の事故を登録</ActionItem>
          </ActionGroup>
        </>
      }
    >
      {accidents.length > 1 && (
        <div role="group" aria-label="事故" className="flex flex-wrap gap-1.5">
          {accidents.map(({ id, accidentDate }) => (
            <Button
              key={id}
              size="sm"
              variant={id === accident.id ? "default" : "secondary"}
              aria-pressed={id === accident.id}
              onClick={() => onSelect(id)}
            >
              {formatShortDate(accidentDate)} の事故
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
            {accident.endedOn && `　${formatShortDate(accident.endedOn)}　医師 ${staffName(accident.endedBy)}`}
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
          <Item label="前の医療機関">
            {accident.previousInstitution &&
              [
                accident.previousInstitution,
                accident.previousFirstVisitOn && `${formatShortDate(accident.previousFirstVisitOn)} 初診`,
              ]
                .filter(Boolean)
                .join("　")}
          </Item>
          {accident.memo && <Item label="備考">{accident.memo}</Item>}
          {accident.endChangedReason && <Item label="直した理由">{accident.endChangedReason}</Item>}
        </dl>
      </Section>

      <Section title="支払方法" note="だれが診療費を払うかを、期間ごとに持ちます">
        <DataTable
          rows={routes.toReversed().map((row) => ({ ...row, id: String(row.route.id) }))}
          title={({ route }) => route.method}
          titleHeader="方法"
          detail={({ route }) => (route.copaymentPayer === "保険会社" ? "一部負担金は保険会社が払う" : undefined)}
          columns={[
            { header: "期間", width: "w-44", cell: ({ route }) => formatPeriod(route.startDate, route.endDate) },
            {
              header: "支払う会社",
              width: "w-40",
              cell: ({ route, insurerName, insuranceName }) =>
                insurerName ?? (route.method === "健康保険" || route.method === "労災" ? insuranceName : "―"),
            },
            {
              header: "内容",
              wrap: true,
              width: "w-2/5",
              cell: ({ route, explainedByName }) =>
                [
                  route.coveredRange && `認めた範囲：${route.coveredRange}`,
                  route.explainedOn && `${formatShortDate(route.explainedOn)} に${explainedByName}が説明`,
                  route.illnessReportStatus &&
                    `傷病届：${route.illnessReportStatus}${route.illnessReportOn ? `（${formatShortDate(route.illnessReportOn)}）` : ""}`,
                  route.endReason && route.endReason !== "決定" && route.endReason,
                  route.endNote,
                  route.correctionNote,
                ]
                  .filter(Boolean)
                  .join("　") || "―",
            },
          ]}
        />
      </Section>

      <MonthSection view={view} isDoctor={isDoctor} isWork={isWork} onOpen={setDialog} />

      {residual && <ResidualSection view={residual} onOpen={setDialog} />}

      <Section
        title="保険会社"
        actions={
          <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "保険会社" })}>
            足す
          </Button>
        }
      >
        <DataTable
          rows={insurers.map((row) => ({ ...row, id: String(row.accidentInsurer.id) }))}
          title={({ autoInsurer }) => autoInsurer.name}
          titleHeader="会社"
          empty="まだ分からないときは、空のままでかまいません。"
          columns={[
            { header: "役割", width: "w-36", cell: ({ accidentInsurer }) => accidentInsurer.role },
            {
              header: "受付番号",
              width: "w-36",
              cell: ({ accidentInsurer: i }) => i.claimNumber ?? i.policyNumber ?? "―",
            },
            {
              header: "担当者",
              width: "w-44",
              cell: ({ accidentInsurer: i }) => [i.contactPerson, i.contactPhone].filter(Boolean).join("　") || "―",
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
          rows={consents.map((row) => ({ ...row, id: String(row.consent.id) }))}
          title={({ insurerName }) => insurerName}
          titleHeader="渡す相手"
          empty="同意書はまだありません。同意がないと、保険会社に文書を渡せません。"
          columns={[
            { header: "渡してよいもの", width: "w-2/5", wrap: true, cell: ({ documents }) => documents.join("、") },
            {
              header: "同意日",
              width: "w-32",
              cell: ({ consent }) => `${formatShortDate(consent.consentedOn)}　${consent.signer}`,
            },
            {
              header: "状態",
              width: "w-44",
              cell: ({ consent }) =>
                consent.revokedOn ? (
                  <Badge variant="outline">{formatShortDate(consent.revokedOn)} に取消</Badge>
                ) : (
                  <span className="flex items-center gap-1">
                    <Badge variant="done">有効</Badge>
                    <Button
                      variant="ghost"
                      size="xs"
                      className="text-muted-foreground"
                      onClick={() => setDialog({ kind: "同意を取り消す", id: consent.id })}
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
            {contacts.map(({ contact, insurerName, staffName: by }) => (
              <li key={contact.id} className="flex gap-4 py-2.5">
                <span className="w-36 flex-none text-muted-foreground">
                  {formatDateTime(toLocal(contact.contactedAt))}
                </span>
                <div className="min-w-0">
                  <p className="font-bold">
                    {contact.kind}
                    <span className="ml-3 text-xs font-normal text-muted-foreground">
                      {[insurerName, contact.direction === "受けた" ? "相手から" : "こちらから", by]
                        .filter(Boolean)
                        .join("　")}
                    </span>
                  </p>
                  <p className="whitespace-pre-wrap">{contact.content}</p>
                </div>
              </li>
            ))}
          </ol>
        )}
      </Section>

      {dialog?.kind === "事故" && (
        <AccidentDialog
          patientId={patient.id}
          today={today}
          accidents={accidents}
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
      {dialog?.kind === "支払方法" && current && (
        <RouteDialog accident={view} current={current} today={today} onClose={close} />
      )}
      {dialog?.kind === "傷病届" && (
        <FormDialog
          open
          onOpenChange={close}
          title="第三者行為による傷病届"
          description="患者が保険者に出したことを、確かめてから登録します。"
          fields={[{ name: "on", label: "届を出した日", type: "date", required: true }]}
          initial={{ on: today }}
          onSave={async ({ on }) => {
            await act(RECORD_ILLNESS_REPORT, { routeId: dialog.routeId, on });
            close();
          }}
        />
      )}
      {dialog?.kind === "同意" && <ConsentDialog accident={view} today={today} onClose={close} />}
      {dialog?.kind === "連絡" && (
        <ContactDialog accidentId={accident.id} insurers={insurerOptions(view)} now={now} onClose={close} />
      )}
      {dialog?.kind === "診断書" && (
        <CertificateDialog accident={accident} month={dialog.month} today={today} isDoctor={isDoctor} onClose={close} />
      )}
      {dialog?.kind === "終わり" && <EndingDialog accident={accident} today={today} onClose={close} />}
      {dialog?.kind === "後遺障害" && <ResidualDialog accidentId={accident.id} onClose={close} />}
      {dialog?.kind === "後遺障害を印刷" && (
        <ResidualPrint id={dialog.id} patientNumber={patient.patientNumber} onClose={close} />
      )}
      {dialog?.kind === "後遺障害を渡す" && (
        <HandoverDialog id={dialog.id} accident={view} today={today} onClose={close} />
      )}
      {dialog?.kind === "診断書を印刷" && (
        <CertificatePrint id={dialog.id} patientNumber={patient.patientNumber} onClose={close} />
      )}
      {dialog?.kind === "明細書" && (
        <StatementDialog month={dialog.month} patientId={patient.id} today={today} onClose={close} />
      )}
      {dialog?.kind === "同意を取り消す" && (
        <FormDialog
          open
          onOpenChange={close}
          title="同意を取り消す"
          description="この日から、この保険会社に向けた文書を印刷も送付もできなくなります。一括対応のときは、支払方法も切り替えてください。"
          fields={[{ name: "on", label: "取り消す日", type: "date", required: true }]}
          initial={{ on: today }}
          action="取り消す"
          onSave={async ({ on }) => {
            await act(REVOKE_CONSENT, { id: dialog.id, on });
            close();
          }}
        />
      )}
    </PatientLayout>
  );
}

/** 後遺障害診断書がどこまで進んだか（UC-089） */
function ResidualSection({
  view: { certificate, doctorName, needsRevision },
  onOpen,
}: {
  view: ResidualCertificate;
  onOpen: (dialog: Dialog) => void;
}) {
  const { id, status, version, symptomFixedOn, handedOn, handedTo } = certificate;
  return (
    <Section title="後遺障害診断書">
      <div className="flex flex-wrap items-center gap-2 rounded-lg bg-muted px-5 py-3">
        <Badge variant={CERTIFICATE_VARIANT[status]}>{status}</Badge>
        <span>
          第 {version} 版　症状固定日 {formatShortDate(symptomFixedOn)}　医師 {doctorName}
          {handedOn && `　${formatShortDate(handedOn)} に${handedTo}へ渡した`}
        </span>
        {needsRevision && <Badge variant="problem">症状固定日が変わったので、新しい版が要ります</Badge>}
        {status === "確定" && (
          <span className="ml-auto flex gap-1.5">
            <Button variant="secondary" size="xs" onClick={() => onOpen({ kind: "後遺障害を印刷", id })}>
              見る
            </Button>
            {!handedOn && (
              <Button variant="secondary" size="xs" onClick={() => onOpen({ kind: "後遺障害を渡す", id })}>
                渡した日を登録
              </Button>
            )}
          </span>
        )}
      </div>
    </Section>
  );
}

/** 診療月ごとに、会計、診断書、明細書がどこまで進んだか */
function MonthSection({
  view: { accident, certificates },
  isDoctor,
  isWork,
  onOpen,
}: {
  view: TrafficAccident;
  isDoctor: boolean;
  isWork: boolean;
  onOpen: (dialog: Dialog) => void;
}) {
  const query = useAccidentMonths(accident.id);
  /** その期間の、新しい版。下書きがあれば、それを先に見せる */
  const certificateFor = ({ periodStart, periodEnd }: AccidentMonth) =>
    certificates.findLast(
      ({ certificate }) =>
        certificate.status !== "差し替え済" &&
        certificate.periodStart <= periodEnd &&
        certificate.periodEnd >= periodStart,
    );
  return (
    <Section
      title="月ごとの書類"
      note={isWork ? "労災の請求は、レセプト一覧で行います" : "会計を確定し、診断書がそろうと、明細書を作れます"}
    >
      <Loaded query={query}>
        {({ accidentMonths }) => (
          <DataTable
            rows={accidentMonths.toReversed().map((month) => ({ ...month, id: monthKey(month) }))}
            title={({ treatmentMonth }) => formatMonth(treatmentMonth)}
            titleHeader="診療月"
            detail={({ scope, route }) => `${scope}　${route.method}`}
            empty={
              isWork
                ? "労災の分は、ここには出ません。"
                : "事故の分の会計は、まだありません。支払方法を決めると、ここに出ます。"
            }
            columns={[
              {
                header: "請求額",
                width: "w-28",
                align: "right",
                cell: ({ billedAmount }) => formatYen(Number(billedAmount)),
              },
              {
                header: "診断書",
                width: "w-44",
                cell: (month) =>
                  month.route.method === "健康保険" ? (
                    "―"
                  ) : (
                    <CertificateCell
                      month={month.treatmentMonth}
                      view={certificateFor(month)}
                      isDoctor={isDoctor}
                      onOpen={onOpen}
                    />
                  ),
              },
              {
                header: "明細書",
                width: "w-52",
                wrap: true,
                cell: (month) => <StatementCell month={month} onOpen={onOpen} />,
              },
            ]}
          />
        )}
      </Loaded>
    </Section>
  );
}

function CertificateCell({
  month,
  view,
  isDoctor,
  onOpen,
}: {
  month: string;
  view: Certificate | undefined;
  isDoctor: boolean;
  onOpen: (dialog: Dialog) => void;
}) {
  if (!view) {
    return (
      <Button variant="secondary" size="xs" onClick={() => onOpen({ kind: "診断書", month })}>
        {isDoctor ? "書く" : "下書きを作る"}
      </Button>
    );
  }
  const { id, status, periodStart } = view.certificate;
  return (
    <span className="flex items-center gap-1">
      <Badge variant={CERTIFICATE_VARIANT[status]}>{status}</Badge>
      <Button variant="ghost" size="xs" onClick={() => onOpen({ kind: "診断書", month: periodStart.slice(0, 7) })}>
        {status === "確定" ? "直す" : "続き"}
      </Button>
      {status === "確定" && (
        <Button variant="ghost" size="xs" onClick={() => onOpen({ kind: "診断書を印刷", id })}>
          見る
        </Button>
      )}
    </span>
  );
}

function StatementCell({ month, onOpen }: { month: AccidentMonth; onOpen: (dialog: Dialog) => void }) {
  const { statement, collection, missing, isOngoing } = month;
  if (statement) {
    return (
      <span className="flex flex-wrap items-center gap-1">
        {statement.needsRevision && <Badge variant="problem">請求後変更</Badge>}
        <Badge variant={collection?.delay ? DELAY_TONE[collection.delay] : STATEMENT_VARIANT[statement.status]}>
          {collection?.delay ? `入金が ${collection.lateDays} 日遅れ` : statement.status}
        </Badge>
        <Button variant="ghost" size="xs" onClick={() => onOpen({ kind: "明細書", month })}>
          見る
        </Button>
      </span>
    );
  }
  // 窓口で全額のときは、治療の途中でも、今日までの分を作れる（BR-347）
  if (isOngoing && month.route.method !== "窓口で全額") {
    return <span className="text-muted-foreground">診療中の月</span>;
  }
  return missing.length > 0 ? (
    <span className="flex flex-wrap gap-1">
      {missing.map(({ kind }) => (
        <Badge key={kind} variant="pending">
          {kind}
        </Badge>
      ))}
    </span>
  ) : (
    <Button variant="secondary" size="xs" onClick={() => onOpen({ kind: "明細書", month })}>
      作る
    </Button>
  );
}

/** 支払方法が決まらないまま、診療を続けている長さ */
export function waitingLabel(startDate: string, today: string) {
  const days = daysBetween(startDate, today);
  return days > 0 ? `診療を始めてから ${days} 日たっています。` : "";
}

function Item({ label, children }: { label: string; children?: React.ReactNode }) {
  return (
    <>
      <dt className="text-muted-foreground">{label}</dt>
      <dd>{children || "―"}</dd>
    </>
  );
}
