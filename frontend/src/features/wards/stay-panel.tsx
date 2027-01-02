"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { CostEstimateDialog, NearLimitNotice } from "@/features/estimates/cost-estimate-dialog";
import { ExplainDialog } from "@/features/explanations/explain-dialog";
import { PatientLanguageBadges } from "@/features/languages/language-badges";
import { graphql } from "@/gql";
import { formatAge, formatDateTime, formatShortDate, formatTime, toLocal } from "@/lib/format";
import { useAllWards, useDepartments } from "@/lib/masters";
import { useAction } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { AdmissionDialog } from "./admission-dialog";
import { bedName, formatBed } from "./bed";
import { PatientLabelDialog, PRINT_PATIENT_LABEL, type PatientLabel } from "./patient-label";
import { isInHospital, useStay, type OutsideVisit, type StayDetail } from "./stay";
import {
  AdmissionCompletionDialog,
  COMPLETE_ADMISSION,
  DepartmentChangeDialog,
  DischargeDialog,
  DischargePlanDialog,
  OutsideVisitDialog,
  TransferDialog,
} from "./stay-dialogs";

const CANCEL_HOSPITALIZATION = graphql(`
  mutation CancelHospitalization($id: Long!) {
    cancelHospitalization(id: $id)
  }
`);

const CANCEL_DISCHARGE = graphql(`
  mutation CancelDischarge($id: Long!) {
    cancelDischarge(hospitalizationId: $id) {
      dayNumber
    }
  }
`);

const COMPLETE_TRANSFER = graphql(`
  mutation CompleteTransfer($id: Long!, $actual: TransferInput) {
    completeTransfer(id: $id, actual: $actual) {
      dayNumber
    }
  }
`);

const CANCEL_TRANSFER = graphql(`
  mutation CancelTransfer($id: Long!) {
    cancelTransfer(id: $id)
  }
`);

const COMPLETE_DEPARTMENT_CHANGE = graphql(`
  mutation CompleteDepartmentChange($id: Long!, $actual: DepartmentChangeInput) {
    completeDepartmentChange(id: $id, actual: $actual) {
      dayNumber
    }
  }
`);

const CANCEL_DEPARTMENT_CHANGE = graphql(`
  mutation CancelDepartmentChange($id: Long!) {
    cancelDepartmentChange(id: $id)
  }
`);

/** 選んだ患者の、入院と移動と退院の操作（UC-023～026） */
export function StayPanel({ id, now, onRemoved }: { id: number; now: string; onRemoved: () => void }) {
  const query = useStay(id);
  if (query.error?.code === "NOT_FOUND")
    return <p className="px-1 text-muted-foreground">この入院は、もうありません。</p>;
  return (
    <Loaded query={query}>
      {(detail) => <StayActions key={id} detail={detail} now={now} onRemoved={onRemoved} />}
    </Loaded>
  );
}

const DIALOGS = {
  入院を完了: AdmissionCompletionDialog,
  "転棟、転室": TransferDialog,
  転科: DepartmentChangeDialog,
  他院受診: OutsideVisitDialog,
  退院予定: DischargePlanDialog,
  退院を完了: DischargeDialog,
};

function StayActions({ detail, now, onRemoved }: { detail: StayDetail; now: string; onRemoved: () => void }) {
  const act = useAction();
  const router = useRouter();
  const { isSending, reasons, submit } = useSubmit();
  const [dialog, setDialog] = useState<keyof typeof DIALOGS | "入院の予定" | "入院の取消" | "説明" | "見込み" | null>(
    null,
  );
  const [label, setLabel] = useState<PatientLabel | null>(null);
  const { hospitalization: stay, outsideVisits } = detail;
  const { patient } = stay;
  const { id, status, admittedOn, feeStartDate, dischargedOn, dischargedAt, dischargeDestination } =
    stay.hospitalization;
  const close = () => setDialog(null);
  const Dialog = dialog && dialog in DIALOGS ? DIALOGS[dialog as keyof typeof DIALOGS] : null;

  const print = (kind: "リストバンド" | "ベッドネーム") =>
    submit(async () => {
      const { printLabels } = await act(PRINT_PATIENT_LABEL, { kind, patientId: patient.id });
      setLabel(printLabels[0]);
    });
  const open = (name: NonNullable<typeof dialog>, text: string = name) => (
    <ActionItem onClick={() => setDialog(name)}>{text}</ActionItem>
  );

  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="flex items-center gap-2 text-lg font-bold">
          {patient.name}
          <Badge variant={status === "入院予定" ? "pending" : "secondary"}>{status}</Badge>
        </h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}　{formatAge(patient.birthDate, now.slice(0, 10))} {patient.sex}
        </p>
        <div className="mt-2 flex flex-wrap gap-1 empty:hidden">
          <PatientLanguageBadges patientId={patient.id} />
        </div>
        <p className="mt-2 text-xs text-muted-foreground">
          {formatBed(stay)}
          <span className="block">
            {stay.department?.name}　{stay.doctor?.name}
          </span>
          <span className="block">
            入院日 {admittedOn ? formatShortDate(admittedOn) : "未定"}
            {feeStartDate && feeStartDate !== admittedOn && `　起算日 ${formatShortDate(feeStartDate)}`}
          </span>
          {dischargedOn && (
            <span className="block">
              {status === "退院済" ? "退院日" : "退院予定日"} {formatShortDate(dischargedOn)}
              {dischargedAt && ` ${formatTime(toLocal(dischargedAt))}`}　{dischargeDestination}
            </span>
          )}
        </p>
      </div>
      <Refusal reasons={reasons} />
      <NearLimitNotice patientId={patient.id} encounter={{ hospitalizationId: id }} />
      {isInHospital(stay) && <PlannedMoves detail={detail} now={now} isSending={isSending} onSend={submit} />}

      {status === "入院予定" ? (
        <ActionGroup>
          <ActionItem
            disabled={!stay.room || isSending}
            title={stay.room ? undefined : "病床を決めてください"}
            onClick={() =>
              admittedOn && admittedOn < now.slice(0, 10)
                ? setDialog("入院を完了")
                : submit(() => act(COMPLETE_ADMISSION, { id }))
            }
          >
            入院を完了
          </ActionItem>
          {open("入院の予定", "入院の予定を直す")}
          {open("入院の取消", "入院を取り消す")}
        </ActionGroup>
      ) : (
        <ActionGroup>
          <ActionItem onClick={() => router.push(`/patients/${patient.id}/records`)}>記録を開く</ActionItem>
          <ActionItem onClick={() => router.push(`/patients/${patient.id}/orders`)}>オーダーを開く</ActionItem>
          <ActionItem onClick={() => router.push(`/patients/${patient.id}/data`)}>データを開く</ActionItem>
        </ActionGroup>
      )}

      {status !== "退院済" && (
        <ActionGroup>
          {open("説明", "説明する")}
          {open("見込み", "費用の見込み")}
        </ActionGroup>
      )}

      {isInHospital(stay) && (
        <>
          <ActionGroup>
            {open("転棟、転室")}
            {open("転科")}
            {open("他院受診")}
          </ActionGroup>
          <ActionGroup>
            {open("退院予定", status === "退院予定" ? "退院予定を直す" : "退院予定")}
            {status === "退院予定" && (
              <ActionItem disabled={isSending} onClick={() => submit(() => act(CANCEL_DISCHARGE, { id }))}>
                退院予定を取り消す
              </ActionItem>
            )}
            {open("退院を完了")}
          </ActionGroup>
          <ActionGroup>
            <ActionItem disabled={isSending} onClick={() => print("リストバンド")}>
              リストバンドを印刷
            </ActionItem>
            <ActionItem disabled={isSending} onClick={() => print("ベッドネーム")}>
              ベッドネームを印刷
            </ActionItem>
          </ActionGroup>
          <ActionGroup>{open("入院の取消", "入院を取り消す")}</ActionGroup>
        </>
      )}
      {status === "退院済" && (
        <ActionGroup>
          <ActionItem disabled={isSending} onClick={() => submit(() => act(CANCEL_DISCHARGE, { id }))}>
            退院を取り消す
          </ActionItem>
        </ActionGroup>
      )}
      {outsideVisits.length > 0 && <OutsideVisits detail={detail} now={now} />}

      {Dialog && <Dialog stay={stay} now={now} onClose={close} />}
      {dialog === "説明" && (
        <ExplainDialog
          patientId={patient.id}
          patientName={patient.name}
          encounter={{ hospitalizationId: id }}
          onClose={close}
        />
      )}
      {dialog === "見込み" && (
        <CostEstimateDialog
          patientId={patient.id}
          encounter={{ hospitalizationId: id }}
          through={dischargedOn ?? now.slice(0, 10)}
          onClose={close}
        />
      )}
      {dialog === "入院の予定" && <AdmissionDialog today={now.slice(0, 10)} stay={stay} onClose={close} />}
      <ConfirmDialog
        open={dialog === "入院の取消"}
        onOpenChange={(isOpen) => !isOpen && close()}
        title="入院を取り消しますか"
        description={`${patient.name} さんの入院の登録を消します。元には戻せません。${
          status === "入院予定" ? "" : "オーダーや会計などの記録が残っていると、取り消せません。"
        }`}
        action="入院を取り消す"
        onConfirm={async () => {
          await act(CANCEL_HOSPITALIZATION, { id });
          onRemoved();
        }}
      />
      {label && <PatientLabelDialog sheet={label} onClose={() => setLabel(null)} />}
    </>
  );
}

type Send = (action: () => Promise<unknown>) => void;

/** 転棟、転室、転科の予定。完了して初めて、居場所と担当が変わる（BR-053） */
function PlannedMoves({
  detail: { movementHistory },
  now,
  isSending,
  onSend,
}: {
  detail: StayDetail;
  now: string;
  isSending: boolean;
  onSend: Send;
}) {
  const act = useAction();
  const staffName = useStaffName();
  const wards = useAllWards();
  const departments = useDepartments(now.slice(0, 10));
  return (
    <>
      {movementHistory.locations
        .filter((move) => !move.isCompleted)
        .map(({ id, wardId, roomId, bedPosition, movedAt }) => {
          const ward = wards.find((w) => w.ward.id === wardId);
          const room = ward?.rooms.find((r) => r.id === roomId);
          // 予定より早く移ったときは、移った時刻を残す
          const place = { wardId, roomId, bedPosition };
          const isEarly = movedAt !== null && toLocal(movedAt) > now;
          return (
            <PlannedMove
              key={`location-${id}`}
              title="転棟、転室の予定"
              on={movedAt && formatDateTime(toLocal(movedAt))}
              to={`${ward?.ward.name ?? ""} ${room ? bedName(room, bedPosition) : "（病室は未定）"}`}
              isSending={isSending}
              onComplete={() =>
                onSend(() =>
                  act(COMPLETE_TRANSFER, {
                    id,
                    actual: isEarly ? { ...place, movedAt: new Date().toISOString() } : undefined,
                  }),
                )
              }
              onCancel={() => onSend(() => act(CANCEL_TRANSFER, { id }))}
            />
          );
        })}
      {movementHistory.departments
        .filter((move) => !move.isCompleted)
        .map(({ id, departmentId, doctorId, startDate }) => {
          const today = now.slice(0, 10);
          const actual = startDate && startDate > today ? { departmentId, doctorId, startDate: today } : undefined;
          return (
            <PlannedMove
              key={`department-${id}`}
              title="転科の予定"
              on={startDate && formatShortDate(startDate)}
              to={`${departments.find((d) => d.value === String(departmentId))?.label ?? ""} ${staffName(doctorId)}`}
              isSending={isSending}
              onComplete={() => onSend(() => act(COMPLETE_DEPARTMENT_CHANGE, { id, actual }))}
              onCancel={() => onSend(() => act(CANCEL_DEPARTMENT_CHANGE, { id }))}
            />
          );
        })}
    </>
  );
}

function PlannedMove({
  title,
  on,
  to,
  isSending,
  onComplete,
  onCancel,
}: {
  title: string;
  on: string | null;
  to: string;
  isSending: boolean;
  onComplete: () => void;
  onCancel: () => void;
}) {
  return (
    <Notice tone="info" title={title}>
      {on ?? "日付未定"}
      <span className="block">{to}</span>
      <span className="mt-2 flex gap-2">
        <Button size="xs" disabled={isSending} onClick={onComplete}>
          完了
        </Button>
        <Button size="xs" variant="secondary" disabled={isSending} onClick={onCancel}>
          予定を消す
        </Button>
      </span>
    </Notice>
  );
}

/** 他の医療機関の受診の記録と、相手に渡す説明（UC-026 の手順 4） */
function OutsideVisits({ detail: { hospitalization: stay, outsideVisits }, now }: { detail: StayDetail; now: string }) {
  const [editing, setEditing] = useState<OutsideVisit | null>(null);
  const [explanation, setExplanation] = useState<string | null>(null);
  return (
    <section aria-label="他院受診" className="flex flex-col gap-2 rounded-lg bg-background px-3.5 py-2.5 text-xs">
      <h3 className="text-sm font-bold">他院受診</h3>
      {outsideVisits.map(({ outsideVisit: visit, explanation: text }) => (
        <div key={visit.id}>
          <p>
            {formatShortDate(visit.visitedOn)} {visit.institutionName}
            {visit.deductionPercent > 0 && `　−${visit.deductionPercent}%`}
          </p>
          <Button variant="ghost" size="xs" className="-ml-1.5 text-info" onClick={() => setExplanation(text)}>
            渡す説明
          </Button>
          <Button variant="ghost" size="xs" className="text-info" onClick={() => setEditing(visit)}>
            直す
          </Button>
        </div>
      ))}
      {editing && <OutsideVisitDialog stay={stay} now={now} visit={editing} onClose={() => setEditing(null)} />}
      {explanation && (
        <PrintDialog
          open
          onOpenChange={() => setExplanation(null)}
          title="相手の医療機関に渡す説明"
          fileName={["他院受診の説明", stay.patient.patientNumber]}
        >
          <p className="whitespace-pre-line">{explanation}</p>
        </PrintDialog>
      )}
    </section>
  );
}
