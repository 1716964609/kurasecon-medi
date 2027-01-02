"use client";

import { useState } from "react";
import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { SearchResults } from "@/components/search-list";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { AccidentInsuranceInput, HealthInsuranceInput, PatientSubsidyInput } from "@/gql/graphql";
import { isActiveOn } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { numberWarnings } from "./check-digit";
import { PATIENT_COVERAGE, type CoverageKind, type CoverageRecords, type CoverageTarget } from "./coverage";
import { insuranceLabel, insuranceNumbers } from "./insurance-label";

const REGISTER_HEALTH = graphql(`
  mutation RegisterHealthInsurance($patientId: Long!, $input: HealthInsuranceInput!) {
    registerHealthInsurance(patientId: $patientId, input: $input) {
      warnings
    }
  }
`);
const UPDATE_HEALTH = graphql(`
  mutation UpdateHealthInsurance($id: Long!, $input: HealthInsuranceInput!) {
    updateHealthInsurance(id: $id, input: $input) {
      warnings
    }
  }
`);
const REGISTER_ACCIDENT = graphql(`
  mutation RegisterAccidentInsurance($patientId: Long!, $input: AccidentInsuranceInput!) {
    registerAccidentInsurance(patientId: $patientId, input: $input) {
      id
    }
  }
`);
const UPDATE_ACCIDENT = graphql(`
  mutation UpdateAccidentInsurance($id: Long!, $input: AccidentInsuranceInput!) {
    updateAccidentInsurance(id: $id, input: $input) {
      id
    }
  }
`);
const REMOVE_ACCIDENT = graphql(`
  mutation RemoveAccidentInsurance($id: Long!) {
    removeAccidentInsurance(id: $id)
  }
`);
const REGISTER_SUBSIDY = graphql(`
  mutation RegisterPatientSubsidy($patientId: Long!, $input: PatientSubsidyInput!) {
    registerPatientSubsidy(patientId: $patientId, input: $input) {
      warnings
    }
  }
`);
const UPDATE_SUBSIDY = graphql(`
  mutation UpdatePatientSubsidy($id: Long!, $input: PatientSubsidyInput!) {
    updatePatientSubsidy(id: $id, input: $input) {
      warnings
    }
  }
`);
const SAVE_CEILING = graphql(`
  mutation SaveCeilingAmount($patientId: Long!, $id: Long, $input: CeilingAmountInput!) {
    saveCeilingAmount(patientId: $patientId, id: $id, input: $input) {
      id
    }
  }
`);
const SAVE_EXEMPTION = graphql(`
  mutation SaveBurdenExemption($patientId: Long!, $id: Long, $input: BurdenExemptionInput!) {
    saveBurdenExemption(patientId: $patientId, id: $id, input: $input) {
      id
    }
  }
`);
const SAVE_CARE = graphql(`
  mutation SaveCareInsurance($patientId: Long!, $id: Long, $input: CareInsuranceInput!) {
    saveCareInsurance(patientId: $patientId, id: $id, input: $input) {
      id
    }
  }
`);
const DEFAULT_BURDEN_RATE = graphql(`
  query DefaultBurdenRate(
    $patientId: Long!
    $insuranceSystem: PatientHealthInsuranceInsuranceSystem!
    $validFrom: Date!
  ) {
    defaultBurdenRate(patientId: $patientId, insuranceSystem: $insuranceSystem, validFrom: $validFrom)
  }
`);
const PUBLIC_SUBSIDIES = graphql(`
  query PublicSubsidyChoices($on: Date!) {
    publicSubsidies(on: $on) {
      subsidy {
        id
        lawNumber
        name
      }
    }
  }
`);
const LABOR_OFFICES = graphql(`
  query LaborOffices($name: String!) {
    laborOffices(name: $name) {
      code
      bureauCode
      name
    }
  }
`);

type Act = ReturnType<typeof useAction>;
type SaveProps<Kind extends CoverageKind> = {
  act: Act;
  patientId: number;
  record: CoverageRecords[Kind] | undefined;
  values: FormValues;
};

type CoverageForm<Kind extends CoverageKind> = {
  description?: string;
  fields: FormField[];
  /** 新しく登録するときは record がない */
  initial: (record: CoverageRecords[Kind] | undefined, today: string) => FormValues;
  /** 保存はできるが、確かめてほしいこと */
  warnings?: (values: FormValues) => string[];
  save: (props: SaveProps<Kind>) => Promise<unknown>;
  remove?: (act: Act, record: CoverageRecords[Kind]) => Promise<unknown>;
};

const PERIOD: FormField[] = [
  { name: "validFrom", label: "開始日", type: "date", required: true, width: "half" },
  { name: "validTo", label: "終了日", type: "date", width: "half" },
];
const periodOf = (values: FormValues) => ({ validFrom: values.validFrom, validTo: values.validTo || null });

/** 記録の値を、そのまま入力欄に入れる文字にする */
const toValues = (record: object | undefined): FormValues =>
  Object.fromEntries(
    Object.entries(record ?? {}).map(([name, value]) => [name, value === true ? YES : String(value || "")]),
  );

const LAW_NUMBER_OF_ASSISTANCE = "12";

/** 特別療養費は、いつも 10 割で計算する */
const isSpecialCare = ({ insuranceSystem }: FormValues) => !!insuranceSystem?.endsWith("（特別療養費）");

// D04。どれも同じ部品で入力し、違いはこの表だけで表す（UC-019～021）
const FORMS: { [Kind in CoverageKind]: CoverageForm<Kind> } = {
  医療保険: {
    fields: [
      {
        name: "insuranceSystem",
        label: "保険制度",
        type: "select",
        options: [
          "協会",
          "組合",
          "共済",
          "国保",
          "後期高齢者",
          "国保（特別療養費）",
          "後期高齢者（特別療養費）",
          "公害",
          "自費",
        ],
        required: true,
        width: "half",
      },
      {
        name: "burdenRate",
        label: "負担割合（割）",
        type: "select",
        options: ["0", "1", "2", "3", "10"],
        required: true,
        width: "half",
        when: (values) => !isSpecialCare(values),
      },
      { name: "insurerNumber", label: "保険者番号", width: "half" },
      { name: "symbol", label: "記号", width: "half" },
      { name: "number", label: "番号", width: "half" },
      {
        name: "relationship",
        label: "本人か家族か",
        type: "select",
        options: ["本人", "家族"],
        required: true,
        width: "half",
      },
      ...PERIOD,
    ],
    initial: (record, today) => ({
      validFrom: today,
      ...toValues(record),
      ...(record && { burdenRate: String(record.burdenRate) }),
    }),
    warnings: (v) => [
      ...numberWarnings("保険者番号", v.insurerNumber, [6, 8]),
      ...(isSpecialCare(v) ? ["10 割で計算し、レセプトには含めません。"] : []),
    ],
    save: ({ act, patientId, record, values }) => {
      const input = {
        insuranceSystem: values.insuranceSystem,
        burdenRate: isSpecialCare(values) ? 10 : Number(values.burdenRate),
        insurerNumber: values.insurerNumber,
        symbol: values.symbol || null,
        number: values.number,
        relationship: values.relationship,
        ...periodOf(values),
      } as HealthInsuranceInput;
      return record ? act(UPDATE_HEALTH, { id: record.id, input }) : act(REGISTER_HEALTH, { patientId, input });
    },
  },
  労災: {
    description: "労災かどうかが決まっていないときも、まず登録できます。労災でなければ削除し、健康保険に戻します。",
    fields: [
      {
        name: "kind",
        label: "種類",
        type: "select",
        options: ["短期給付", "その他（UKE を出力しない）"],
        required: true,
        width: "half",
      },
      { name: "accidentType", label: "区分", type: "select", options: ["業務災害", "通勤災害"], width: "half" },
      { name: "injuredOn", label: "負傷または発病の日", type: "date", width: "half" },
      { name: "laborInsuranceNumber", label: "労働保険番号", width: "half" },
      { name: "businessName", label: "事業の名称", width: "half" },
      { name: "businessAddress", label: "事業場の所在地", width: "half" },
      {
        name: "laborOffice",
        label: "労働基準監督署",
        type: "custom",
        render: (props) => <LaborOfficeField {...props} />,
      },
      { name: "memo", label: "備考（請求には書かない）" },
    ],
    initial: (record) => ({ kind: "短期給付", ...toValues(record) }),
    warnings: (v) => (v.laborInsuranceNumber ? [] : ["労働保険番号は、決まってから補えます。"]),
    save: ({ act, patientId, record, values }) => {
      const input = {
        kind: values.kind,
        accidentType: values.accidentType || null,
        injuredOn: values.injuredOn || null,
        laborInsuranceNumber: values.laborInsuranceNumber || null,
        businessName: values.businessName || null,
        businessAddress: values.businessAddress || null,
        laborOffice: values.laborOffice || null,
        memo: values.memo || null,
      } as AccidentInsuranceInput;
      return record ? act(UPDATE_ACCIDENT, { id: record.id, input }) : act(REGISTER_ACCIDENT, { patientId, input });
    },
    remove: (act, record) => act(REMOVE_ACCIDENT, { id: record.id }),
  },
  公費: {
    description: "医療券がまだ届いていないときは、仮の番号で登録し、患者の備考に書きます。",
    fields: [
      { name: "publicSubsidyId", label: "制度", type: "search", required: true },
      { name: "payerNumber", label: "負担者番号", required: true, width: "half" },
      { name: "recipientNumber", label: "受給者番号", width: "half" },
      { name: "incomeCategory", label: "所得区分", width: "half" },
      { name: "ceilingAmount", label: "自己負担の上限額", type: "number", unit: "円", width: "half" },
      {
        name: "publicAssistanceKind",
        label: "生活保護の本人支払額",
        type: "select",
        options: ["本人支払額なし", "本人支払額あり（入外合算）", "本人支払額あり（入外別）"],
      },
      ...PERIOD,
    ],
    initial: (record, today) => ({ validFrom: today, ...toValues(record?.patientSubsidy) }),
    warnings: (v) => [
      ...numberWarnings("負担者番号", v.payerNumber, [8]),
      ...numberWarnings("受給者番号", v.recipientNumber, [7]),
    ],
    save: ({ act, patientId, record, values }) => {
      const input = {
        publicSubsidyId: Number(values.publicSubsidyId),
        payerNumber: values.payerNumber,
        recipientNumber: values.recipientNumber || null,
        incomeCategory: values.incomeCategory || null,
        ceilingAmount: values.ceilingAmount || null,
        publicAssistanceKind: values.publicAssistanceKind || null,
        ...periodOf(values),
      } as PatientSubsidyInput;
      return record
        ? act(UPDATE_SUBSIDY, { id: record.patientSubsidy.id, input })
        : act(REGISTER_SUBSIDY, { patientId, input });
    },
  },
  限度額: {
    description: "多数回該当は、該当した月から別の 1 件として登録します。",
    fields: [
      {
        name: "incomeCategory",
        label: "所得区分",
        type: "select",
        options: [
          "区分ア",
          "区分イ",
          "区分ウ",
          "区分エ",
          "区分オ",
          "区分オ（境）",
          "現役並みⅠ",
          "現役並みⅡ",
          "現役並みⅢ",
          "一般Ⅰ",
          "一般Ⅱ",
          "住民税非課税Ⅰ",
          "住民税非課税Ⅰ（境）",
          "住民税非課税Ⅰ（老福）",
          "住民税非課税Ⅱ",
        ],
        required: true,
        width: "half",
      },
      { name: "highCostCount", label: "直近 12 か月に上限に達した回数", type: "number", unit: "回", width: "half" },
      { name: "isMultipleApplicable", label: "多数回該当", type: "check", width: "half" },
      { name: "isLongTerm", label: "長期入院該当", type: "check", width: "half" },
      ...PERIOD,
    ],
    initial: (record, today) => ({ validFrom: today, ...toValues(record) }),
    save: ({ act, patientId, record, values }) =>
      act(SAVE_CEILING, {
        patientId,
        id: record?.id ?? null,
        input: {
          incomeCategory: values.incomeCategory as CoverageRecords["限度額"]["incomeCategory"],
          highCostCount: values.highCostCount ? Number(values.highCostCount) : null,
          isMultipleApplicable: values.isMultipleApplicable === YES,
          isLongTerm: values.isLongTerm === YES,
          ...periodOf(values),
        },
      }),
  },
  減免: {
    fields: [
      { name: "kind", label: "区分", type: "select", options: ["減額", "免除", "支払猶予"], required: true },
      ...PERIOD,
    ],
    initial: (record, today) => ({ validFrom: today, ...toValues(record) }),
    warnings: (v) =>
      v.kind === "減額"
        ? ["減額は自動では計算しません。会計で負担額を直してください。"]
        : v.kind
          ? ["負担額を 0 円として計算します。"]
          : [],
    save: ({ act, patientId, record, values }) =>
      act(SAVE_EXEMPTION, {
        patientId,
        id: record?.id ?? null,
        input: { kind: values.kind as CoverageRecords["減免"]["kind"], ...periodOf(values) },
      }),
  },
  介護保険: {
    description: "登録だけを行い、請求には使いません。",
    fields: [
      {
        name: "certificationStatus",
        label: "認定の有無",
        type: "select",
        options: ["有", "無", "不明"],
        required: true,
        width: "half",
      },
      {
        name: "careLevel",
        label: "要介護度",
        type: "select",
        options: ["要支援1", "要支援2", "要介護1", "要介護2", "要介護3", "要介護4", "要介護5"],
        width: "half",
      },
      { name: "validFrom", label: "開始日", type: "date", width: "half" },
      { name: "validTo", label: "終了日", type: "date", width: "half" },
    ],
    initial: (record, today) => ({ validFrom: today, ...toValues(record) }),
    save: ({ act, patientId, record, values }) =>
      act(SAVE_CARE, {
        patientId,
        id: record?.id ?? null,
        input: {
          certificationStatus: values.certificationStatus as CoverageRecords["介護保険"]["certificationStatus"],
          careLevel: values.careLevel,
          validFrom: values.validFrom || null,
          validTo: values.validTo || null,
        },
      }),
  },
};

/** D04 保険と公費の登録（UC-019～021） */
export function CoverageDialog({
  target,
  patientId,
  today,
  onClose,
}: {
  target: CoverageTarget;
  patientId: number;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { data } = useData(PUBLIC_SUBSIDIES, { on: today }, { enabled: target.kind === "公費" });
  const subsidies = data?.publicSubsidies.map(({ subsidy }) => subsidy) ?? [];
  // 新しく登録しようとして、いまの保険を直すほうに移れる
  const [switched, setSwitched] = useState<CoverageTarget | null>(null);
  const { kind, record } = switched ?? target;
  // 種類と記録の組は CoverageTarget が保証している
  const form = FORMS[kind] as CoverageForm<CoverageKind>;

  const isNewInsurance = kind === "医療保険" && !record;
  const coverage = useData(PATIENT_COVERAGE, { patientId }, { enabled: isNewInsurance }).data;
  const current = coverage?.patientInsurances.healthInsurances.find(({ insurance }) =>
    isActiveOn(today, insurance.validFrom, insurance.validTo),
  )?.insurance;

  // 負担割合は、年齢から決まる値を入れておく。所得の高い人などは、職員が変える
  const [basis, setBasis] = useState<FormValues>({ validFrom: today });
  const { data: rate } = useData(
    DEFAULT_BURDEN_RATE,
    {
      patientId,
      insuranceSystem: basis.insuranceSystem as HealthInsuranceInput["insuranceSystem"],
      validFrom: basis.validFrom,
    },
    { enabled: isNewInsurance && !!basis.insuranceSystem && !!basis.validFrom },
  );
  const burdenRate = basis.insuranceSystem ? rate?.defaultBurdenRate : null;

  const fields = form.fields.map((field): FormField => {
    if (field.name === "publicSubsidyId") {
      const options = subsidies.map(({ id, lawNumber, name }) => ({
        value: String(id),
        label: [lawNumber, name].filter(Boolean).join(" "),
      }));
      return { ...field, options };
    }
    if (field.name === "publicAssistanceKind") {
      const isAssistance = (values: FormValues) =>
        subsidies.find(({ id }) => String(id) === values.publicSubsidyId)?.lawNumber === LAW_NUMBER_OF_ASSISTANCE;
      return { ...field, when: isAssistance, required: true };
    }
    return field;
  });

  return (
    <FormDialog
      key={record ? "直す" : "登録"}
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${kind}を${record ? "直す" : "登録"}`}
      description={
        isNewInsurance && current ? (
          <>
            {`いま「${insuranceLabel(current)}　${insuranceNumbers(current)}」が有効です。保険が変わったときだけ、新しく登録してください。`}
            <Button
              variant="ghost"
              size="xs"
              className="ml-1 text-info"
              onClick={() => setSwitched({ kind: "医療保険", record: current })}
            >
              いまの保険を直す
            </Button>
          </>
        ) : (
          form.description
        )
      }
      fields={fields}
      initial={form.initial(record, today)}
      suggested={isNewInsurance && burdenRate != null ? { burdenRate: String(burdenRate) } : undefined}
      onValuesChange={(values) => {
        setBasis(values);
        return values;
      }}
      validate={({ validFrom, validTo }) => ({
        validTo: validFrom && validTo && validTo < validFrom ? "開始日より前にはできません。" : undefined,
      })}
      note={(values) => (
        <div className="flex flex-col gap-2.5">
          {form.warnings?.(values).map((warning) => (
            <Notice key={warning} tone="pending">
              {warning}
            </Notice>
          ))}
        </div>
      )}
      onSave={async (values) => {
        await form.save({ act, patientId, record, values });
        onClose();
      }}
      onDelete={
        record && form.remove
          ? async () => {
              await form.remove?.(act, record);
              onClose();
            }
          : undefined
      }
    />
  );
}

/** 監督署の番号は名前で引くので、一覧から選ぶ（BR-215） */
function LaborOfficeField({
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
  const [keyword, setKeyword] = useState(value);
  const name = useDebounced(keyword.trim());
  const { data } = useData(LABOR_OFFICES, { name }, { enabled: name !== "" && name !== value });
  return (
    <SearchResults
      id={id}
      label="労働基準監督署"
      placeholder="名前で探す"
      invalid={invalid}
      keyword={keyword}
      onKeywordChange={(next) => {
        setKeyword(next);
        if (!next.trim()) onChange("");
      }}
      found={keyword.trim() && keyword !== value ? data?.laborOffices.slice(0, 8) : undefined}
      itemKey={(office) => `${office.bureauCode}-${office.code}`}
      onSelect={(office) => {
        setKeyword(office.name);
        onChange(office.name);
      }}
    >
      {(office) => <span>{office.name}</span>}
    </SearchResults>
  );
}
