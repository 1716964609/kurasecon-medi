"use client";

import { useState } from "react";
import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { PatientSearch } from "@/features/patient/patient-search";
import { graphql } from "@/gql";
import type { HospitalizationInput } from "@/gql/graphql";
import { useDepartments, useDoctors } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { parseBedValue, toBedValue, useBedChoices } from "./bed";
import { RoomChargeNote } from "./room-charge-note";
import type { Stay } from "./stay";

const PLAN = graphql(`
  mutation PlanHospitalization($patientId: Long!, $input: HospitalizationInput!) {
    planHospitalization(patientId: $patientId, input: $input) {
      hospitalization {
        id
      }
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateHospitalization($id: Long!, $input: HospitalizationInput!) {
    updateHospitalization(id: $id, input: $input) {
      hospitalization {
        id
      }
    }
  }
`);

const OTHER_STAYS = graphql(`
  query OtherStays($patientId: Long!) {
    hospitalizations(patientId: $patientId) {
      hospitalization {
        id
        status
      }
    }
  }
`);

export const PLACES = ["自宅", "他の病院", "介護施設"];

type Props = {
  today: string;
  /** 病棟の図で選んだ病床か、置いた病床 */
  bed?: string;
  /** 患者の画面から開いたとき */
  patient?: { id: number; name: string; patientNumber: string };
  /** 直す予定 */
  stay?: Stay;
  onClose: () => void;
  onSaved?: (hospitalizationId: number) => void;
};

/** 入院の予定の登録と、直すとき（UC-023） */
export function AdmissionDialog({ today, bed, stay, onClose, onSaved, ...props }: Props) {
  const act = useAction();
  const [patient, setPatient] = useState(props.patient ?? stay?.patient);
  const [on, setOn] = useState(stay?.hospitalization.admittedOn ?? today);
  const currentBed =
    bed ??
    (stay?.ward
      ? toBedValue({
          wardId: stay.ward.id,
          roomId: stay.room?.id ?? null,
          bedPosition: stay.location?.bedPosition ?? null,
        })
      : undefined);
  const beds = useBedChoices(on, { allowsUndecided: true, current: currentBed });
  const departments = useDepartments(on);
  const doctors = useDoctors(on);
  const isPatientFixed = !!(props.patient || stay);

  async function save(values: FormValues) {
    const input = toInput(values, stay);
    const id = stay
      ? (await act(UPDATE, { id: stay.hospitalization.id, input })).updateHospitalization.hospitalization.id
      : (await act(PLAN, { patientId: patient!.id, input })).planHospitalization.hospitalization.id;
    onClose();
    onSaved?.(id);
  }

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={stay ? "入院の予定を直す" : "入院を登録"}
      description={
        <>
          {isPatientFixed && <span className="mr-2 font-bold text-foreground">{patient!.name}</span>}
          「入院予定」として登録します。日付と病室は、決まってからでも入れられます。
        </>
      }
      fields={[
        ...(isPatientFixed
          ? []
          : [
              {
                name: "patient",
                label: "患者",
                type: "custom" as const,
                required: true,
                render: ({
                  id,
                  invalid,
                  onChange,
                }: {
                  id: string;
                  invalid: boolean;
                  onChange: (value: string) => void;
                }) =>
                  patient ? (
                    <div className="flex h-9.5 items-center justify-between rounded-lg bg-muted pr-1.5 pl-3 font-medium">
                      {patient.patientNumber}　{patient.name}
                      <Button
                        type="button"
                        variant="ghost"
                        size="xs"
                        onClick={() => {
                          setPatient(undefined);
                          onChange("");
                        }}
                      >
                        選び直す
                      </Button>
                    </div>
                  ) : (
                    <PatientSearch
                      id={id}
                      invalid={invalid}
                      onSelect={(choice) => {
                        setPatient(choice.patient);
                        onChange(String(choice.patient.id));
                      }}
                    />
                  ),
              },
            ]),
        { name: "admittedOn", label: "入院日", type: "date", width: "half" },
        { name: "bed", label: "病床", type: "select", options: beds.choices, required: true, width: "half" },
        { name: "department", label: "診療科", type: "select", options: departments, required: true, width: "half" },
        { name: "doctor", label: "担当医", type: "select", options: doctors, required: true, width: "half" },
        { name: "source", label: "入院元", type: "select", options: PLACES, width: "half" },
        {
          name: "sourceName",
          label: "入院元の名称",
          width: "half",
          when: ({ source }) => !!source && source !== PLACES[0],
        },
        {
          // 自宅からでも、診療所の求めで入院したことが分かれば、加算を確かめるよう知らせられる（BR-545）
          name: "sourceName",
          label: "紹介した医療機関（あれば）",
          width: "half",
          when: ({ source }) => source === PLACES[0],
        },
        { name: "feeStartDate", label: "入院起算日（続けて数えるとき）", type: "date", width: "half" },
        { name: "isEmergency", label: "緊急入院", type: "check", width: "half" },
      ]}
      initial={initialOf(stay, currentBed, today)}
      onValuesChange={(values, changed) => {
        if (changed !== "admittedOn") return values;
        setOn(values.admittedOn || today);
        // 空いている病床は日によって違うので、選び直してもらう
        const place = values.bed && parseBedValue(values.bed);
        return place ? { ...values, bed: toBedValue({ ...place, roomId: null, bedPosition: null }) } : values;
      }}
      note={(values) => (
        <div className="flex flex-col gap-2.5 empty:hidden">
          {patient && !stay && <OtherStaysNote patientId={patient.id} />}
          {values.source === "他の病院" && (
            <Notice tone="info">
              日数を続けて数えるかどうかは、患者の「個人」の「過去の入院」で確かめてください。
            </Notice>
          )}
          <RoomChargeNote room={beds.roomOf(values.bed ?? "")} patientId={patient?.id} />
        </div>
      )}
      action={stay ? "保存" : "登録する"}
      onSave={save}
    />
  );
}

function initialOf(stay: Stay | undefined, bed: string | undefined, today: string): FormValues {
  if (!stay) return { admittedOn: today, bed: bed ?? "" };
  const { hospitalization, department, doctor } = stay;
  const { admittedOn, feeStartDate, admissionSource, admissionSourceName, isEmergency } = hospitalization;
  return {
    admittedOn: admittedOn ?? "",
    bed: bed ?? "",
    department: String(department?.id ?? ""),
    doctor: String(doctor?.id ?? ""),
    source: admissionSource ?? "",
    sourceName: admissionSourceName ?? "",
    // 起算日の初期値は入院日なので、違うときだけ見せる
    feeStartDate: feeStartDate && feeStartDate !== admittedOn ? feeStartDate : "",
    isEmergency: isEmergency ? YES : "",
  };
}

function toInput(values: FormValues, stay: Stay | undefined): HospitalizationInput {
  const kept = stay?.hospitalization;
  return {
    ...parseBedValue(values.bed),
    admittedOn: values.admittedOn || null,
    departmentId: Number(values.department),
    doctorId: Number(values.doctor),
    feeStartDate: values.feeStartDate || null,
    admissionSource: values.source || null,
    admissionSourceName: values.sourceName || null,
    isEmergency: values.isEmergency === YES,
    isCommunityCareTarget: kept?.isCommunityCareTarget,
    isOver90DaysExempt: kept?.isOver90DaysExempt,
    over90DaysReason: kept?.over90DaysReason,
  };
}

/** 同じ人の入院を、重ねて登録しないように知らせる */
function OtherStaysNote({ patientId }: { patientId: number }) {
  const { data } = useData(OTHER_STAYS, { patientId });
  const other = data?.hospitalizations.find(({ hospitalization }) => hospitalization.status !== "退院済");
  if (!other) return null;
  return <Notice tone="pending">この患者には、「{other.hospitalization.status}」の入院がもうあります。</Notice>;
}
