"use client";

import { useState } from "react";
import { FormDialog, SEPARATOR, type FormField, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { HospitalSettingsQuery, MedicalInstitutionInput, RoomInput, WardInput } from "@/gql/graphql";
import { formatDate, isActiveOn } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { MasterSection } from "./master-section";
import { MasterTabs } from "./master-tabs";
import { decimalText, flag, isYes, mark, numberOrNull, numberText, textOrNull } from "./master-values";
import { useCan } from "./permissions";

const HOSPITAL_SETTINGS = graphql(`
  query HospitalSettings {
    hospitalSettings {
      medicalInstitution {
        name
        institutionCode
        address
        phoneNumber
        accidentInsuranceCode
        administratorName
        annualAmbulanceCount
        isRefillEnabled
        isTaxExempt
        taxExemptFrom
        outpatientDocuments
        overdueAfterMinutes
        skipsZeroInvoice
        hintStartedOn
      }
      wards {
        ward {
          id
          name
          wardType
          isCommunityCare
          isDpc
          validFrom
          validTo
        }
        rooms {
          id
          name
          bedCount
          areaPerBed
          roomCharge
          memo
          validFrom
          validTo
        }
      }
    }
  }
`);

const UPDATE_INSTITUTION = graphql(`
  mutation UpdateMedicalInstitution($input: MedicalInstitutionInput!) {
    updateMedicalInstitution(input: $input) {
      id
    }
  }
`);

const REGISTER_WARD = graphql(`
  mutation RegisterWard($input: WardInput!) {
    registerWard(input: $input) {
      id
    }
  }
`);

const CHANGE_WARD = graphql(`
  mutation ChangeWard($id: Long!, $effectiveFrom: Date!, $input: WardInput!) {
    changeWard(wardId: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_WARD = graphql(`
  mutation EndWard($id: Long!, $lastDay: Date!) {
    endWard(wardId: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const REGISTER_ROOM = graphql(`
  mutation RegisterRoom($wardId: Long!, $input: RoomInput!) {
    registerRoom(wardId: $wardId, input: $input) {
      id
    }
  }
`);

const CHANGE_ROOM = graphql(`
  mutation ChangeRoom($id: Long!, $effectiveFrom: Date!, $input: RoomInput!) {
    changeRoom(roomId: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_ROOM = graphql(`
  mutation EndRoom($id: Long!, $lastDay: Date!) {
    endRoom(roomId: $id, lastDay: $lastDay) {
      id
    }
  }
`);

type Settings = HospitalSettingsQuery["hospitalSettings"];

/** S28 施設（UC-001） */
export function FacilityScreen() {
  return (
    <MasterTabs
      current="施設"
      label="設定する対象"
      tabs={{ 医療機関: InstitutionSection, 病棟: WardSection, 病室: RoomSection }}
    />
  );
}

const DOCUMENTS = ["領収書", "明細書", "処方箋", "薬剤情報", "お薬手帳のシール"];

const INSTITUTION_FIELDS: FormField[] = [
  { name: "name", label: "医療機関名", required: true, width: "half" },
  { name: "institutionCode", label: "医療機関番号（10 桁）", required: true, width: "half" },
  { name: "address", label: "住所", required: true },
  { name: "phoneNumber", label: "電話番号", required: true, width: "half" },
  { name: "administratorName", label: "責任者", width: "half" },
  { name: "accidentInsuranceCode", label: "労災保険指定機関番号", width: "half" },
  { name: "annualAmbulanceCount", label: "直近 1 年間の救急搬送", type: "number", unit: "件", width: "half" },
  { name: "overdueAfterMinutes", label: "予定超過の印を付けるまで", type: "number", unit: "分", width: "half" },
  {
    name: "taxExemptFrom",
    label: "非課税の適用開始日",
    type: "date",
    width: "half",
    when: (v) => isYes(v.isTaxExempt),
  },
  {
    name: "hintStartedOn",
    label: "算定ナビを使い始める日（空なら使いません）",
    type: "date",
  },
  { name: "outpatientDocuments", label: "外来の会計で最初に印刷する帳票", type: "multi", options: DOCUMENTS },
  { name: "isTaxExempt", label: "非課税の医療機関", type: "check", width: "half" },
  { name: "isRefillEnabled", label: "リフィル処方を使う", type: "check", width: "half" },
  { name: "skipsZeroInvoice", label: "0 円の入院の請求書は印刷しない", type: "check" },
];

function InstitutionSection() {
  const query = useData(HOSPITAL_SETTINGS, {});
  const act = useAction();
  const canEdit = useCan("マスター編集");
  const [isEditing, setIsEditing] = useState(false);
  return (
    <>
      <ScreenTitle title="医療機関">
        <Button disabled={!canEdit || !query.data} onClick={() => setIsEditing(true)}>
          直す
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {({ hospitalSettings: { medicalInstitution: institution } }) => (
          <>
            <dl className="grid max-w-3xl grid-cols-[14rem_1fr] gap-y-3 rounded-lg bg-muted px-6 py-5">
              {institutionRows(institution).map(([label, value]) => (
                <div key={label} className="contents">
                  <dt className="text-muted-foreground">{label}</dt>
                  <dd className="font-medium">{value || "―"}</dd>
                </div>
              ))}
            </dl>
            <FormDialog
              open={isEditing}
              onOpenChange={setIsEditing}
              wide
              title="医療機関の情報を直す"
              fields={INSTITUTION_FIELDS}
              initial={{
                name: institution.name,
                institutionCode: institution.institutionCode,
                address: institution.address,
                phoneNumber: institution.phoneNumber,
                administratorName: institution.administratorName ?? "",
                accidentInsuranceCode: institution.accidentInsuranceCode ?? "",
                annualAmbulanceCount: numberText(institution.annualAmbulanceCount),
                overdueAfterMinutes: numberText(institution.overdueAfterMinutes),
                taxExemptFrom: institution.taxExemptFrom ?? "",
                hintStartedOn: institution.hintStartedOn ?? "",
                outpatientDocuments: institution.outpatientDocuments,
                isTaxExempt: flag(institution.isTaxExempt),
                isRefillEnabled: flag(institution.isRefillEnabled),
                skipsZeroInvoice: flag(institution.skipsZeroInvoice),
              }}
              onSave={async (values) => {
                await act(UPDATE_INSTITUTION, { input: toInstitutionInput(values) });
                setIsEditing(false);
              }}
            />
          </>
        )}
      </Loaded>
    </>
  );
}

const institutionRows = (institution: Settings["medicalInstitution"]): [string, string | null][] => [
  ["医療機関名", institution.name],
  ["医療機関番号", institution.institutionCode],
  ["住所", institution.address],
  ["電話番号", institution.phoneNumber],
  ["責任者", institution.administratorName],
  ["労災保険指定機関番号", institution.accidentInsuranceCode],
  [
    "非課税の医療機関",
    institution.isTaxExempt
      ? `はい${institution.taxExemptFrom ? `（${formatDate(institution.taxExemptFrom)}から）` : ""}`
      : "いいえ",
  ],
  ["リフィル処方", institution.isRefillEnabled ? "使う" : "使わない"],
  ["算定ナビ", institution.hintStartedOn ? `${formatDate(institution.hintStartedOn)}から使う` : "使わない"],
  ["外来の会計で最初に印刷する帳票", institution.outpatientDocuments],
  ["0 円の入院の請求書", institution.skipsZeroInvoice ? "印刷しない" : "印刷する"],
  [
    "予定超過の印",
    institution.overdueAfterMinutes === null ? "日が過ぎたときだけ" : `${institution.overdueAfterMinutes} 分過ぎたとき`,
  ],
  [
    "直近 1 年間の救急搬送",
    institution.annualAmbulanceCount === null ? null : `${institution.annualAmbulanceCount} 件`,
  ],
];

const toInstitutionInput = (v: FormValues): MedicalInstitutionInput => ({
  name: v.name,
  institutionCode: v.institutionCode,
  address: v.address,
  phoneNumber: v.phoneNumber,
  administratorName: textOrNull(v.administratorName),
  accidentInsuranceCode: textOrNull(v.accidentInsuranceCode),
  annualAmbulanceCount: numberOrNull(v.annualAmbulanceCount),
  overdueAfterMinutes: numberOrNull(v.overdueAfterMinutes),
  taxExemptFrom: textOrNull(v.taxExemptFrom),
  hintStartedOn: textOrNull(v.hintStartedOn),
  outpatientDocuments: (v.outpatientDocuments
    ? v.outpatientDocuments.split(SEPARATOR)
    : []) as MedicalInstitutionInput["outpatientDocuments"],
  isTaxExempt: isYes(v.isTaxExempt),
  isRefillEnabled: isYes(v.isRefillEnabled),
  skipsZeroInvoice: isYes(v.skipsZeroInvoice),
});

const WARD_TYPES = ["一般", "療養", "地域包括ケア", "回復期リハ", "障害者施設等", "緩和ケア", "精神", "その他"];

const toWardInput = (v: FormValues): WardInput => ({
  name: v.name,
  wardType: v.wardType as WardInput["wardType"],
  isCommunityCare: isYes(v.isCommunityCare),
  isDpc: isYes(v.isDpc),
});

function WardSection() {
  const query = useData(HOSPITAL_SETTINGS, {});
  const act = useAction();
  return (
    <MasterSection
      title="病棟"
      query={query}
      rows={(query.data?.hospitalSettings.wards ?? []).map(({ ward }) => ward)}
      nameOf={(ward) => ward.name}
      columns={[
        { header: "種別", width: "w-32", cell: (ward) => ward.wardType },
        { header: "DPC", width: "w-20", cell: (ward) => mark(ward.isDpc) },
        { header: "地域包括ケア", width: "w-28", cell: (ward) => mark(ward.isCommunityCare) },
      ]}
      fields={[
        { name: "name", label: "病棟名", required: true, width: "half" },
        { name: "wardType", label: "病棟の種別", type: "select", options: WARD_TYPES, required: true, width: "half" },
        { name: "isCommunityCare", label: "地域包括ケアの対象", type: "check", width: "half" },
        { name: "isDpc", label: "DPC の対象", type: "check", width: "half" },
      ]}
      toValues={(ward) => ({
        name: ward.name,
        wardType: ward.wardType,
        isCommunityCare: flag(ward.isCommunityCare),
        isDpc: flag(ward.isDpc),
      })}
      onRegister={(values, period) => act(REGISTER_WARD, { input: { ...toWardInput(values), ...period } })}
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_WARD, { id, effectiveFrom, input: { ...toWardInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_WARD, { id, lastDay })}
    />
  );
}

const toRoomInput = (v: FormValues): RoomInput => ({
  name: v.name,
  bedCount: Number(v.bedCount),
  areaPerBed: textOrNull(v.areaPerBed),
  roomCharge: textOrNull(v.roomCharge),
  memo: textOrNull(v.memo),
});

function RoomSection() {
  const query = useData(HOSPITAL_SETTINGS, {});
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  const wards = query.data?.hospitalSettings.wards ?? [];
  return (
    <MasterSection
      title="病室"
      note="終了日を入れると、その後は患者を入れられません"
      query={query}
      rows={wards.flatMap(({ ward, rooms }) => rooms.map((room) => ({ ...room, ward })))}
      nameHeader="病室"
      nameOf={(room) => room.name}
      searchOf={(room) => [room.ward.name, room.memo]}
      columns={[
        { header: "病棟", width: "w-32", cell: (room) => room.ward.name },
        { header: "病床数", width: "w-20", align: "right", cell: (room) => room.bedCount },
        {
          header: "一人の広さ",
          width: "w-24",
          align: "right",
          cell: (room) => (room.areaPerBed === null ? "―" : `${decimalText(room.areaPerBed)} ㎡`),
        },
        {
          header: "差額（税抜）",
          width: "w-28",
          align: "right",
          cell: (room) => (Number(room.roomCharge) > 0 ? formatYen(Number(room.roomCharge)) : "―"),
        },
      ]}
      fields={[
        {
          name: "wardId",
          label: "病棟",
          type: "select",
          options: wards
            .filter(({ ward }) => isActiveOn(today, ward.validFrom, ward.validTo))
            .map(({ ward }) => ({ value: String(ward.id), label: ward.name })),
          required: true,
          width: "half",
        },
        { name: "name", label: "病室名", required: true, width: "half" },
        { name: "bedCount", label: "病床数", type: "number", unit: "床", required: true, width: "third" },
        { name: "areaPerBed", label: "一人あたりの広さ", type: "number", unit: "㎡", width: "third" },
        { name: "roomCharge", label: "室料差額（1 日、税抜）", type: "number", unit: "円", width: "third" },
        { name: "memo", label: "備考" },
      ]}
      lockedFields={["wardId"]}
      toValues={(room) => ({
        wardId: String(room.ward.id),
        name: room.name,
        bedCount: String(room.bedCount),
        areaPerBed: decimalText(room.areaPerBed),
        roomCharge: decimalText(room.roomCharge),
        memo: room.memo ?? "",
      })}
      onRegister={(values, period) =>
        act(REGISTER_ROOM, { wardId: Number(values.wardId), input: { ...toRoomInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_ROOM, { id, effectiveFrom, input: { ...toRoomInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_ROOM, { id, lastDay })}
    />
  );
}
