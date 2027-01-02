"use client";

import { useState } from "react";
import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { OutsideClaimInput } from "@/gql/graphql";
import { fileUrl } from "@/lib/api";
import { formatTime, toLocal, toOffset } from "@/lib/format";
import { useDepartments, useDoctors } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { PLACES } from "./admission-dialog";
import { formatBed, parseBedValue, useBedChoices } from "./bed";
import { RoomChargeNote } from "./room-charge-note";
import type { OutsideVisit, Stay } from "./stay";

const PLAN_TRANSFER = graphql(`
  mutation PlanTransfer($id: Long!, $input: TransferInput!) {
    planTransfer(hospitalizationId: $id, input: $input) {
      id
    }
  }
`);

const PLAN_DEPARTMENT_CHANGE = graphql(`
  mutation PlanDepartmentChange($id: Long!, $input: DepartmentChangeInput!) {
    planDepartmentChange(hospitalizationId: $id, input: $input) {
      id
    }
  }
`);

const PLAN_DISCHARGE = graphql(`
  mutation PlanDischarge($id: Long!, $plannedOn: Date!, $plannedAt: DateTime) {
    planDischarge(hospitalizationId: $id, plannedOn: $plannedOn, plannedAt: $plannedAt) {
      dayNumber
    }
  }
`);

export const COMPLETE_ADMISSION = graphql(`
  mutation CompleteAdmission($id: Long!, $admittedAt: DateTime) {
    completeAdmission(id: $id, admittedAt: $admittedAt) {
      dayNumber
    }
  }
`);

const COMPLETE_DISCHARGE = graphql(`
  mutation CompleteDischarge($id: Long!, $dischargedAt: DateTime, $destination: String!) {
    completeDischarge(hospitalizationId: $id, dischargedAt: $dischargedAt, dischargeDestination: $destination) {
      dayNumber
    }
  }
`);

const REGISTER_VISIT = graphql(`
  mutation RegisterOutsideVisit($id: Long!, $input: OutsideVisitInput!) {
    registerOutsideVisit(hospitalizationId: $id, input: $input) {
      explanation
    }
  }
`);

const UPDATE_VISIT = graphql(`
  mutation UpdateOutsideVisit($id: Long!, $input: OutsideVisitInput!) {
    updateOutsideVisit(id: $id, input: $input) {
      explanation
    }
  }
`);

const REMOVE_VISIT = graphql(`
  mutation RemoveOutsideVisit($id: Long!) {
    removeOutsideVisit(id: $id)
  }
`);

const PREPARE_VISIT = graphql(`
  query PrepareOutsideVisit($id: Long!, $visitedOn: Date!, $claim: OutsideClaimInput!) {
    prepareOutsideVisit(hospitalizationId: $id, visitedOn: $visitedOn, claim: $claim) {
      deductionPercent
      settlement
      ward {
        isDpc
      }
      referralLetters {
        id
        title
        storageKey
      }
    }
  }
`);

type Props = { stay: Stay; now: string; onClose: () => void };

/** 入院中の患者への、予定と記録の入力。どれも、患者の名前を見出しに添える */
function StayForm({
  stay,
  title,
  description,
  onClose,
  onSave,
  ...props
}: Pick<Props, "stay" | "onClose"> & {
  title: string;
  description?: string;
  onSave: (values: FormValues) => Promise<unknown>;
} & Pick<
    React.ComponentProps<typeof FormDialog>,
    "fields" | "initial" | "note" | "onValuesChange" | "onDelete" | "wide"
  >) {
  return (
    <FormDialog
      {...props}
      open
      onOpenChange={(open) => !open && onClose()}
      title={title}
      description={
        <>
          <span className="mr-2 font-bold text-foreground">{stay.patient.name}</span>
          {description}
        </>
      }
      onSave={async (values) => {
        await onSave(values);
        onClose();
      }}
    />
  );
}

/** 転棟、転室の予定（UC-024）。bed は、病棟の図で置いた病床 */
export function TransferDialog({ stay, now, bed, onClose }: Props & { bed?: string }) {
  const act = useAction();
  const [on, setOn] = useState(now.slice(0, 10));
  const beds = useBedChoices(on, {});
  return (
    <StayForm
      stay={stay}
      title="転棟、転室を登録"
      description={`今は ${formatBed(stay)} です。移ったあとに「完了」を押すと変わります。`}
      fields={[
        { name: "movedAt", label: "移動日時", type: "datetime-local", required: true },
        { name: "bed", label: "病床", type: "select", options: beds.choices, required: true },
      ]}
      initial={{ movedAt: now, bed: bed ?? "" }}
      onValuesChange={(values, changed) => {
        if (changed === "movedAt" && values.movedAt && !values.movedAt.startsWith(on)) {
          setOn(values.movedAt.slice(0, 10));
          return { ...values, bed: "" };
        }
        return values;
      }}
      note={(values) => <RoomChargeNote room={beds.roomOf(values.bed ?? "")} patientId={stay.patient.id} />}
      onClose={onClose}
      onSave={({ movedAt, bed }) =>
        act(PLAN_TRANSFER, {
          id: stay.hospitalization.id,
          input: { ...parseBedValue(bed), movedAt: toOffset(movedAt) },
        })
      }
    />
  );
}

/** 転科と、担当医の変更の予定（UC-024） */
export function DepartmentChangeDialog({ stay, now, onClose }: Props) {
  const act = useAction();
  const today = now.slice(0, 10);
  const departments = useDepartments(today);
  const doctors = useDoctors(today);
  return (
    <StayForm
      stay={stay}
      title="転科を登録"
      description={`今は ${stay.department?.name}、担当は ${stay.doctor?.name} です。`}
      fields={[
        { name: "department", label: "診療科", type: "select", options: departments, required: true, width: "half" },
        { name: "doctor", label: "担当医", type: "select", options: doctors, required: true, width: "half" },
        { name: "startDate", label: "転科日", type: "date", required: true },
      ]}
      initial={{ startDate: today, department: String(stay.department?.id ?? "") }}
      onClose={onClose}
      onSave={({ department, doctor, startDate }) =>
        act(PLAN_DEPARTMENT_CHANGE, {
          id: stay.hospitalization.id,
          input: { departmentId: Number(department), doctorId: Number(doctor), startDate },
        })
      }
    />
  );
}

/** 退院予定日（UC-025 の手順 1、A1） */
export function DischargePlanDialog({ stay, now, onClose }: Props) {
  const act = useAction();
  const { id, dischargedOn, dischargedAt } = stay.hospitalization;
  return (
    <StayForm
      stay={stay}
      title="退院予定を登録"
      description="医事課が、退院の請求を準備できるようになります。同じ日に次の患者が入るときは、時刻も入れてください。"
      fields={[
        { name: "plannedOn", label: "退院予定日", type: "date", required: true, width: "half" },
        { name: "time", label: "時刻", type: "time", width: "half" },
      ]}
      initial={{
        plannedOn: dischargedOn ?? now.slice(0, 10),
        time: dischargedAt ? formatTime(toLocal(dischargedAt)) : "",
      }}
      onClose={onClose}
      onSave={({ plannedOn, time }) =>
        act(PLAN_DISCHARGE, { id, plannedOn, plannedAt: time ? toOffset(`${plannedOn}T${time}`) : null })
      }
    />
  );
}

/** 入院の予定日を過ぎてから完了するときは、病室に入った日時を確かめる。入院料は、この日から数える */
export function AdmissionCompletionDialog({ stay, now, onClose }: Props) {
  const act = useAction();
  const { id, admittedOn } = stay.hospitalization;
  return (
    <StayForm
      stay={stay}
      title="入院を完了"
      description="入院の予定日を過ぎています。病室に入った日時を確かめてください。入院料は、この日から数えます。"
      fields={[{ name: "admittedAt", label: "入院した日時", type: "datetime-local", required: true }]}
      initial={{ admittedAt: `${admittedOn}T${now.slice(11, 16)}` }}
      onClose={onClose}
      onSave={({ admittedAt }) => act(COMPLETE_ADMISSION, { id, admittedAt: toOffset(admittedAt) })}
    />
  );
}

/** 退院の完了（UC-025 の手順 3） */
export function DischargeDialog({ stay, now, onClose }: Props) {
  const act = useAction();
  return (
    <StayForm
      stay={stay}
      title="退院を完了"
      description="食事のオーダーは、退院日の夕食で止まります。"
      fields={[
        { name: "dischargedAt", label: "退院日時", type: "datetime-local", required: true, width: "half" },
        {
          name: "destination",
          label: "退院先",
          type: "select",
          options: [...PLACES, "死亡"],
          required: true,
          width: "half",
        },
      ]}
      initial={{ dischargedAt: now, destination: PLACES[0] }}
      onClose={onClose}
      onSave={({ dischargedAt, destination }) =>
        act(COMPLETE_DISCHARGE, {
          id: stay.hospitalization.id,
          // 日時を直していなければ、今の時刻を秒まで入れてもらう。同じ分の移動より前にならない
          dischargedAt: dischargedAt === now ? undefined : toOffset(dischargedAt),
          destination,
        })
      }
    />
  );
}

const VISIT_FIELDS: FormField[] = [
  { name: "visitedOn", label: "受診日", type: "date", required: true, width: "half" },
  { name: "departmentName", label: "診療科", required: true, width: "half" },
  { name: "institutionName", label: "医療機関名", required: true, width: "half" },
  { name: "institutionCode", label: "医療機関コード", required: true, width: "half" },
  { name: "reason", label: "理由", required: true },
  { name: "isBundled", label: "相手が、入院料に含まれる内容を算定した", type: "check" },
  { name: "isExpensive", label: "PET などの高額な検査だった", type: "check", width: "half" },
  { name: "isSettled", label: "相手は自分では請求しない", type: "check", width: "half" },
];

const claimOf = (values: FormValues): OutsideClaimInput => ({
  includesBundledServices: values.isBundled === YES,
  includesExpensiveScan: values.isExpensive === YES,
  isSettledByAgreement: values.isSettled === YES,
});

/** 入院中の、他の医療機関の受診（UC-026）。visit を渡すと直す */
export function OutsideVisitDialog({ stay, now, visit, onClose }: Props & { visit?: OutsideVisit }) {
  const act = useAction();
  const { id } = stay.hospitalization;
  return (
    <StayForm
      stay={stay}
      wide
      title={visit ? "他の医療機関の受診を直す" : "他の医療機関の受診を登録"}
      description="相手が何を算定したかは、受診のあとで直せます。"
      fields={VISIT_FIELDS}
      initial={visit ? initialOf(visit) : { visitedOn: now.slice(0, 10) }}
      note={(values) =>
        values.visitedOn && <VisitPreview id={id} visitedOn={values.visitedOn} claim={claimOf(values)} />
      }
      onClose={onClose}
      onSave={({ visitedOn, departmentName, institutionName, institutionCode, reason, ...flags }) => {
        const input = { visitedOn, departmentName, institutionName, institutionCode, reason, claim: claimOf(flags) };
        return visit ? act(UPDATE_VISIT, { id: visit.id, input }) : act(REGISTER_VISIT, { id, input });
      }}
      onDelete={
        visit &&
        (async () => {
          await act(REMOVE_VISIT, { id: visit.id });
          onClose();
        })
      }
    />
  );
}

function initialOf({ claim, ...visit }: OutsideVisit): FormValues {
  return {
    visitedOn: visit.visitedOn,
    departmentName: visit.departmentName,
    institutionName: visit.institutionName,
    institutionCode: visit.institutionCode ?? "",
    reason: visit.reason,
    isBundled: claim?.includesBundledServices ? YES : "",
    isExpensive: claim?.includesExpensiveScan ? YES : "",
    isSettled: claim?.isSettledByAgreement ? YES : "",
  };
}

/** 減算の割合と、持っていく診療情報提供書（手順 2） */
function VisitPreview({ id, visitedOn, claim }: { id: number; visitedOn: string; claim: OutsideClaimInput }) {
  const { data, error } = useData(PREPARE_VISIT, { id, visitedOn, claim });
  if (error) return <Notice tone="problem">{error.message}</Notice>;
  if (!data) return null;
  const { deductionPercent, settlement, ward, referralLetters } = data.prepareOutsideVisit;
  return (
    <Notice tone="info" title={settlement}>
      {deductionPercent > 0
        ? `その日の入院料を ${deductionPercent}% 減らします。理由、診療科、相手のコードを摘要欄に書きます。`
        : ward.isDpc
          ? "DPC の病棟なので、費用は当院がまとめて請求し、入院料は減らしません。"
          : "費用は当院が請求し、入院料は減らしません。"}
      <span className="mt-1 block">
        診療情報提供書：
        {referralLetters.length === 0
          ? "患者の「ファイル」にありません"
          : referralLetters.map((letter) => (
              <a
                key={letter.id}
                href={fileUrl(letter.storageKey)}
                target="_blank"
                rel="noreferrer"
                className="mr-2 underline"
              >
                {letter.title}
              </a>
            ))}
      </span>
    </Notice>
  );
}
