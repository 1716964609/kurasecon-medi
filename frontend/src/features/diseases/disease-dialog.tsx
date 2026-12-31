"use client";

import { useState } from "react";
import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { SearchResults } from "@/components/search-list";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { DiseaseInput, DiseaseModifierInput } from "@/gql/graphql";
import { useDoctors } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { useAccidentOptions } from "@/features/accidents/accidents";
import { useMe } from "@/lib/use-me";
import { DPC_ROLES, OUTCOMES, useCombinations, type DiseaseView } from "./disease";

const SEARCH = graphql(`
  query SearchDiseases($keyword: String!) {
    searchDiseases(keyword: $keyword) {
      code
      name
      icd10Code
    }
  }
`);

const COMPOSE = graphql(`
  query ComposeDisease($code: String!, $modifiers: [DiseaseModifierInput!], $isSuspected: Boolean) {
    composeDisease(diseaseCode: $code, modifiers: $modifiers, isSuspected: $isSuspected) {
      displayName
      icd10Code
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterDisease($patientId: Long!, $doctorId: Long, $input: DiseaseInput!) {
    registerPatientDisease(patientId: $patientId, doctorId: $doctorId, input: $input) {
      disease {
        id
      }
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateDisease($id: Long!, $doctorId: Long, $input: DiseaseInput!) {
    updatePatientDisease(id: $id, doctorId: $doctorId, input: $input) {
      disease {
        id
      }
    }
  }
`);

type Master = { code: string; name: string };
export const parseMaster = (value: string | undefined): Master | null => (value ? JSON.parse(value) : null);

const POSITIONS = [
  { value: "接頭語", label: "病名の前" },
  { value: "接尾語", label: "病名の後" },
];

function modifiersOf({ modifiers }: FormValues): DiseaseModifierInput[] {
  const rows: FormValues[] = modifiers ? JSON.parse(modifiers) : [];
  return rows.map(({ name = "", code = "", position }) => ({
    name,
    code,
    position: position === "接尾語" ? "接尾語" : "接頭語",
  }));
}

/** D07 傷病名の入力（UC-029）。record は直す元 */
export function DiseaseDialog({
  patientId,
  record,
  today,
  isInpatient,
  doctorId,
  onClose,
}: {
  patientId: number;
  record?: DiseaseView;
  today: string;
  isInpatient: boolean;
  /** 職員が入力したときに、確認を頼む医師 */
  doctorId: number | null;
  onClose: () => void;
}) {
  const act = useAction();
  const me = useMe();
  const doctors = useDoctors(today);
  const combinations = useCombinations(patientId, today);
  const accidents = useAccidentOptions(patientId);
  const disease = record?.disease;

  async function save(values: FormValues) {
    const input: DiseaseInput = {
      diseaseCode: parseMaster(values.master)!.code,
      modifiers: modifiersOf(values),
      scope: values.scope as DiseaseInput["scope"],
      startDate: values.startDate,
      insuranceCombinationId: values.combination ? Number(values.combination) : null,
      isMain: values.isMain === YES,
      isSuspected: values.isSuspected === YES,
      outcome: (values.outcome || null) as DiseaseInput["outcome"],
      endDate: values.endDate || null,
      dpcRole: (values.dpcRole || null) as DiseaseInput["dpcRole"],
      showsOnReceipt: values.hidesFromReceipt !== YES,
      trafficAccidentId: values.accident ? Number(values.accident) : null,
      // 画面にない項目は、前のまま残す
      isForStatistics: disease?.isForStatistics,
      isWorkRelated: disease?.isWorkRelated,
      managementFee: disease?.managementFee,
    };
    const doctor = values.doctor ? Number(values.doctor) : null;
    await (disease
      ? act(UPDATE, { id: disease.id, doctorId: doctor, input })
      : act(REGISTER, { patientId, doctorId: doctor, input }));
    onClose();
  }

  const fields: FormField[] = [
    {
      name: "master",
      label: "病名",
      type: "custom",
      required: true,
      render: (props) => <DiseaseField {...props} />,
    },
    {
      name: "modifiers",
      label: "修飾語",
      type: "rows",
      columns: [
        { name: "name", label: "修飾語", width: "third" },
        { name: "code", label: "コード", width: "third" },
        { name: "position", label: "付ける位置", type: "select", options: POSITIONS, required: true, width: "third" },
      ],
    },
    {
      name: "scope",
      label: "入外区分",
      type: "select",
      options: ["外来", "入院", "入院・外来"],
      required: true,
      width: "half",
    },
    { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
    { name: "isMain", label: "主病", type: "check", width: "third" },
    { name: "isSuspected", label: "疑い", type: "check", width: "third" },
    { name: "hidesFromReceipt", label: "レセプトに載せない", type: "check", width: "third" },
    {
      name: "combination",
      label: "この保険のレセプトだけに載せる",
      type: "select",
      options: combinations.map(({ id, name }) => ({ value: String(id), label: name })),
      when: (v) => v.hidesFromReceipt !== YES,
    },
    {
      name: "accident",
      label: "原因となった交通事故",
      type: "select",
      options: accidents,
      when: () => accidents.length > 0,
    },
    { name: "dpcRole", label: "DPC での役割", type: "select", options: DPC_ROLES, when: (v) => v.scope !== "外来" },
    { name: "outcome", label: "転帰", type: "select", options: OUTCOMES, width: "half", when: () => !!record },
    { name: "endDate", label: "転帰日", type: "date", required: true, width: "half", when: (v) => !!v.outcome },
    {
      name: "doctor",
      label: "確認を頼む医師",
      type: "select",
      options: doctors,
      required: true,
      when: () => me?.staff.role !== "医師",
    },
  ];

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`傷病名を${record ? "直す" : "追加"}`}
      fields={fields}
      initial={{
        master: record ? JSON.stringify(record.master) : "",
        modifiers: record?.modifiers.length
          ? JSON.stringify(record.modifiers.map(({ modifierCode: code, name, position }) => ({ name, code, position })))
          : "",
        scope: disease?.scope ?? (isInpatient ? "入院" : "外来"),
        startDate: disease?.startDate ?? today,
        isMain: disease?.isMain ? YES : "",
        isSuspected: disease?.isSuspected ? YES : "",
        hidesFromReceipt: disease && !disease.showsOnReceipt ? YES : "",
        combination: disease?.insuranceCombinationId ? String(disease.insuranceCombinationId) : "",
        accident: disease?.patientTrafficAccidentId ? String(disease.patientTrafficAccidentId) : "",
        dpcRole: disease?.dpcRole ?? "",
        outcome: disease?.outcome ?? "",
        endDate: disease?.endDate ?? today,
        doctor: doctorId ? String(doctorId) : "",
      }}
      note={(values) => <Composed values={values} />}
      onSave={save}
    />
  );
}

/** 修飾語を組み合わせた病名と ICD-10 を示す（UC-029 の手順 4） */
function Composed({ values }: { values: FormValues }) {
  const master = parseMaster(values.master);
  const modifiers = modifiersOf(values).filter(({ name, code }) => name && code);
  const variables = useDebounced(
    JSON.stringify({ code: master?.code ?? "", modifiers, isSuspected: values.isSuspected === YES }),
  );
  const { data } = useData(COMPOSE, JSON.parse(variables), { enabled: !!JSON.parse(variables).code });
  if (!master || !data) return null;
  const { displayName, icd10Code } = data.composeDisease;
  return (
    <p className="rounded-lg bg-row-selected px-3.5 py-2">
      <span className="mr-3 text-[0.9375rem] font-bold">{displayName}</span>
      {icd10Code && <span className="text-xs text-muted-foreground">ICD-10 {icd10Code}</span>}
    </p>
  );
}

/** 傷病名を探して選ぶ欄。値は、コードと名前の JSON（parseMaster で読む） */
export function DiseaseField({
  id,
  value,
  invalid,
  onChange,
}: {
  id: string;
  value: string;
  invalid: boolean;
  onChange: (value: string) => void;
}) {
  const [keyword, setKeyword] = useState("");
  const settled = useDebounced(keyword.trim());
  const isReady = settled !== "" && settled === keyword.trim();
  const { data } = useData(SEARCH, { keyword: settled }, { enabled: isReady });
  const master = parseMaster(value);

  if (master) {
    return (
      <div className="flex h-9.5 items-center justify-between rounded-lg bg-muted pr-1.5 pl-3 font-medium">
        {master.name}
        <Button variant="ghost" size="xs" onClick={() => onChange("")}>
          選び直す
        </Button>
      </div>
    );
  }
  return (
    <SearchResults
      id={id}
      label="病名"
      placeholder="病名の一部かコードで探す"
      invalid={invalid}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isReady ? data?.searchDiseases.slice(0, 8) : undefined}
      itemKey={({ code }) => code}
      onSelect={(found) => {
        setKeyword("");
        onChange(JSON.stringify({ code: found.code, name: found.name }));
      }}
    >
      {({ name, icd10Code }) => (
        <>
          <span className="font-bold">{name}</span>
          <span className="text-xs text-muted-foreground">{icd10Code}</span>
        </>
      )}
    </SearchResults>
  );
}
