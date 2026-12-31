"use client";

import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import type { Hospitalization, Patient } from "@/fake/types";
import { formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { bedLabel, listBeds, outsideVisitReduction, wardOf } from "./stay";
import { useStays } from "./use-stays";

export type StayTarget =
  | { kind: "入院"; bed?: string; patient?: Patient }
  | { kind: "転棟・転室" | "転科" | "退院予定" | "退院" | "他院受診"; stay: Hospitalization };

const PLACES = ["自宅", "他の病院", "介護施設"];
const patientLabel = (p: Patient) => `${p.patientNumber} ${p.name}`;

/** D06 入院の操作（UC-023～026）。target がないときは閉じている */
export function StayDialog({ target, onClose }: { target: StayTarget | null; onClose: () => void }) {
  if (!target) return null;
  return target.kind === "入院" ? (
    <AdmissionDialog key={target.bed} bed={target.bed} patient={target.patient} onClose={onClose} />
  ) : (
    <ChangeDialog key={`${target.kind}-${target.stay.id}`} kind={target.kind} stay={target.stay} onClose={onClose} />
  );
}

function bedField(data: FakeData, required: boolean): FormField {
  return {
    name: "bed",
    label: "病床",
    type: "select",
    options: listBeds(data)
      .filter((bed) => !bed.stay)
      .map((bed) => bed.label),
    required,
  };
}

function findBed(data: FakeData, label: string | undefined) {
  const bed = listBeds(data).find((b) => b.label === label);
  return { roomId: bed?.roomId, bed: bed?.bed };
}

/** 差額のある病室では、同意が要ることを知らせる（UC-057） */
function ExtraChargeNote({ values, patientId }: { values: FormValues; patientId?: string }) {
  const { data } = useFakeStore();
  const { roomId } = findBed(data, values.bed);
  const charge = data.rooms.find((r) => r.id === roomId)?.extraCharge ?? 0;
  if (charge === 0) return null;
  const hasConsent = data.consents.some(
    (c) => c.patientId === patientId && !c.revokedOn && c.serviceName.startsWith("差額ベッド"),
  );
  return (
    <Notice tone={hasConsent ? "info" : "pending"}>
      1 日 {formatYen(charge)} の差額があります。
      {hasConsent ? "同意書はあります。" : "同意書がないと請求できません。患者の「会計」で同意を登録してください。"}
    </Notice>
  );
}

function AdmissionDialog({ bed, patient, onClose }: { bed?: string; patient?: Patient; onClose: () => void }) {
  const { data } = useFakeStore();
  const { add } = useStays();
  const today = data.now.slice(0, 10);
  const candidates = data.patients.filter(
    (p) => !data.hospitalizations.some((h) => h.patientId === p.id && h.status !== "退院済"),
  );
  const patientOf = (values: FormValues) => data.patients.find((p) => patientLabel(p) === values.patient);

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="入院を登録"
      description="「入院予定」として登録します。日付と病床は、決まってからでも入れられます。"
      fields={[
        {
          name: "patient",
          label: "患者",
          type: "search",
          options: candidates.map(patientLabel),
          placeholder: "患者番号、氏名で探す",
          required: true,
          disabled: patient !== undefined,
        },
        { name: "admittedOn", label: "入院日", type: "date", width: "half" },
        { ...bedField(data, false), width: "half" },
        {
          name: "department",
          label: "診療科",
          type: "select",
          options: data.departments,
          required: true,
          width: "half",
        },
        { name: "doctor", label: "担当医", type: "select", options: data.doctors, required: true, width: "half" },
        { name: "admittedFrom", label: "入院元", type: "select", options: PLACES, width: "half" },
        { name: "countedFrom", label: "入院起算日（続けて数えるとき）", type: "date", width: "half" },
        { name: "isEmergency", label: "緊急入院", type: "check" },
      ]}
      initial={{ patient: patient ? patientLabel(patient) : "", admittedOn: today, bed: bed ?? "" }}
      validate={({ admittedOn, countedFrom }) => ({
        // BR-050
        countedFrom: countedFrom && admittedOn && countedFrom > admittedOn ? "入院日より後にはできません。" : undefined,
      })}
      note={(values) => {
        const selected = patientOf(values);
        const prior = data.profileEntries.find((e) => e.kind === "過去の入院" && e.patientId === selected?.id);
        return (
          <div className="flex flex-col gap-2.5">
            {selected && values.admittedFrom === "他の病院" && !prior && (
              <Notice tone="pending">
                過去の入院がまだ登録されていません。起算日を決める前に、患者の「個人」で確かめてください。
              </Notice>
            )}
            <ExtraChargeNote values={values} patientId={selected?.id} />
          </div>
        );
      }}
      action="登録する"
      onSave={(values) => {
        add({
          patientId: patientOf(values)!.id,
          admittedOn: values.admittedOn || undefined,
          countedFrom: values.countedFrom || values.admittedOn || undefined,
          ...findBed(data, values.bed),
          department: values.department,
          doctor: values.doctor,
          admittedFrom: values.admittedFrom,
          isEmergency: values.isEmergency === YES,
        });
        onClose();
      }}
    />
  );
}

function ChangeDialog({
  kind,
  stay,
  onClose,
}: {
  kind: Exclude<StayTarget["kind"], "入院">;
  stay: Hospitalization;
  onClose: () => void;
}) {
  const { data } = useFakeStore();
  const { addMove, change, discharge, addOutsideVisit } = useStays();
  const today = data.now.slice(0, 10);
  const patient = data.patients.find((p) => p.id === stay.patientId)!;
  const ward = wardOf(data, stay);

  const forms: Record<
    typeof kind,
    {
      title: string;
      description?: string;
      fields: FormField[];
      initial: FormValues;
      note?: (values: FormValues) => React.ReactNode;
      save: (values: FormValues) => void;
    }
  > = {
    "転棟・転室": {
      title: "転棟、転室を登録",
      description: `今は ${bedLabel(data, stay.roomId, stay.bed)} です。移ったあとに「完了」を押すと変わります。`,
      fields: [bedField(data, true), { name: "on", label: "移動日", type: "date", required: true }],
      initial: { on: today },
      note: (values) => <ExtraChargeNote values={values} patientId={stay.patientId} />,
      save: (values) => addMove(stay, { kind: "転棟・転室", on: values.on, ...findBed(data, values.bed) }),
    },
    転科: {
      title: "転科を登録",
      description: `今は ${stay.department}、担当は ${stay.doctor} です。`,
      fields: [
        {
          name: "department",
          label: "診療科",
          type: "select",
          options: data.departments,
          required: true,
          width: "half",
        },
        { name: "doctor", label: "担当医", type: "select", options: data.doctors, required: true, width: "half" },
        { name: "on", label: "転科日", type: "date", required: true },
      ],
      initial: { on: today },
      save: ({ department, doctor, on }) => addMove(stay, { kind: "転科", on, department, doctor }),
    },
    退院予定: {
      title: "退院予定を登録",
      description: "医事課が、退院の請求を準備できるようになります。",
      fields: [{ name: "dischargedOn", label: "退院予定日", type: "date", required: true }],
      initial: { dischargedOn: stay.dischargedOn ?? today },
      save: ({ dischargedOn }) => change(stay.id, (h) => ({ ...h, status: "退院予定", dischargedOn })),
    },
    退院: {
      title: "退院を完了",
      description: "食事のオーダーは、退院日の夕食で止まります。",
      fields: [
        { name: "dischargedOn", label: "退院日", type: "date", required: true, width: "half" },
        {
          name: "dischargedTo",
          label: "退院先",
          type: "select",
          options: [...PLACES, "死亡"],
          required: true,
          width: "half",
        },
      ],
      initial: { dischargedOn: stay.dischargedOn ?? today, dischargedTo: "自宅" },
      save: ({ dischargedOn, dischargedTo }) => discharge(stay, dischargedOn, dischargedTo),
    },
    他院受診: {
      title: "他の医療機関の受診を登録",
      fields: [
        { name: "visitedOn", label: "受診日", type: "date", required: true, width: "half" },
        { name: "department", label: "診療科", required: true, width: "half" },
        { name: "institution", label: "医療機関名", required: true, width: "half" },
        { name: "institutionCode", label: "医療機関コード", required: true, width: "half" },
        { name: "reason", label: "理由", required: true },
        { name: "isBundled", label: "相手が、入院料に含まれる内容を算定した", type: "check" },
        { name: "isCostlyTest", label: "PET などの高額な検査だった", type: "check", width: "half" },
        { name: "isBilledTogether", label: "相手は自分では請求しない", type: "check", width: "half" },
      ],
      initial: { visitedOn: today },
      note: (values) => {
        const { reductionRate, billing } = outsideVisitReduction(ward, visitFlags(values));
        return (
          <Notice tone="info" title={billing}>
            {reductionRate > 0
              ? `その日の入院料を ${reductionRate}% 減らします。理由、診療科、相手のコードを摘要欄に書きます。`
              : ward?.isDpc
                ? "DPC の病棟なので、費用は当院がまとめて請求し、入院料は減らしません。"
                : "費用は当院が請求し、入院料は減らしません。"}
          </Notice>
        );
      },
      save: (values) =>
        addOutsideVisit(stay, {
          visitedOn: values.visitedOn,
          institution: values.institution,
          institutionCode: values.institutionCode,
          department: values.department,
          reason: values.reason,
          ...outsideVisitReduction(ward, visitFlags(values)),
        }),
    },
  };
  const form = forms[kind];

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={form.title}
      description={
        <>
          <span className="mr-2 font-bold text-foreground">{patient.name}</span>
          {form.description}
        </>
      }
      fields={form.fields}
      initial={form.initial}
      validate={(values) => {
        const field = ["on", "dischargedOn", "visitedOn"].find((name) => values[name]);
        return field && stay.admittedOn && values[field] < stay.admittedOn
          ? { [field]: `入院日の ${formatShortDate(stay.admittedOn)} より前にはできません。` }
          : {};
      }}
      note={form.note}
      onSave={(values) => {
        form.save(values);
        onClose();
      }}
    />
  );
}

const visitFlags = (values: FormValues) => ({
  isBundled: values.isBundled === YES,
  isCostlyTest: values.isCostlyTest === YES,
  isBilledTogether: values.isBilledTogether === YES,
});
