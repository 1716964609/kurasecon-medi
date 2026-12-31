"use client";

import type { FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { DosageUsageInput, NonInsuredServiceInput, PaymentMethodInput, VisitPurposeInput } from "@/gql/graphql";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { MasterSection } from "./master-section";
import { decimalText, flag, isYes, mark, textOrNull } from "./master-values";

// S33 院内マスターのうち、診療と会計で選ぶもの（UC-010）

const DEPARTMENTS = graphql(`
  query AllDepartments {
    departments(includesAll: true) {
      id
      name
      validFrom
      validTo
    }
  }
`);

const REGISTER_DEPARTMENT = graphql(`
  mutation RegisterDepartment($input: DepartmentInput!) {
    registerDepartment(input: $input) {
      id
    }
  }
`);

const CHANGE_DEPARTMENT = graphql(`
  mutation ChangeDepartment($id: Long!, $effectiveFrom: Date!, $input: DepartmentInput!) {
    changeDepartment(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_DEPARTMENT = graphql(`
  mutation EndDepartment($id: Long!, $lastDay: Date!) {
    endDepartment(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_DEPARTMENTS = graphql(`
  mutation ImportDepartments($csv: String!, $isCheckOnly: Boolean!) {
    importDepartments(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

export function DepartmentSection() {
  const query = useData(DEPARTMENTS, {});
  const act = useAction();
  return (
    <MasterSection
      title="診療科"
      query={query}
      rows={query.data?.departments ?? []}
      nameOf={(row) => row.name}
      columns={[]}
      fields={[{ name: "name", label: "診療科名", required: true }]}
      toValues={(row) => ({ name: row.name })}
      onRegister={(values, period) => act(REGISTER_DEPARTMENT, { input: { name: values.name, ...period } })}
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_DEPARTMENT, { id, effectiveFrom, input: { name: values.name, validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_DEPARTMENT, { id, lastDay })}
      csv={{
        headers: "名称",
        options: "開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_DEPARTMENTS, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importDepartments,
      }}
    />
  );
}

const VISIT_PURPOSES = graphql(`
  query AllVisitPurposes {
    visitPurposes(includesAll: true) {
      id
      name
      sortOrder
      validFrom
      validTo
    }
  }
`);

const REGISTER_VISIT_PURPOSE = graphql(`
  mutation RegisterVisitPurpose($input: VisitPurposeInput!) {
    registerVisitPurpose(input: $input) {
      id
    }
  }
`);

const CHANGE_VISIT_PURPOSE = graphql(`
  mutation ChangeVisitPurpose($id: Long!, $effectiveFrom: Date!, $input: VisitPurposeInput!) {
    changeVisitPurpose(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_VISIT_PURPOSE = graphql(`
  mutation EndVisitPurpose($id: Long!, $lastDay: Date!) {
    endVisitPurpose(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_VISIT_PURPOSES = graphql(`
  mutation ImportVisitPurposes($csv: String!, $isCheckOnly: Boolean!) {
    importVisitPurposes(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const toVisitPurposeInput = (v: FormValues): VisitPurposeInput => ({ name: v.name, sortOrder: Number(v.sortOrder) });

export function VisitPurposeSection() {
  const query = useData(VISIT_PURPOSES, {});
  const act = useAction();
  return (
    <MasterSection
      title="来院目的"
      query={query}
      rows={query.data?.visitPurposes ?? []}
      nameOf={(row) => row.name}
      columns={[{ header: "順序", width: "w-20", align: "right", cell: (row) => row.sortOrder }]}
      fields={[
        { name: "name", label: "名称", required: true, width: "half" },
        { name: "sortOrder", label: "順序", type: "number", required: true, width: "half" },
      ]}
      toValues={(row) => ({ name: row.name, sortOrder: String(row.sortOrder) })}
      onRegister={(values, period) =>
        act(REGISTER_VISIT_PURPOSE, { input: { ...toVisitPurposeInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_VISIT_PURPOSE, { id, effectiveFrom, input: { ...toVisitPurposeInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_VISIT_PURPOSE, { id, lastDay })}
      csv={{
        headers: "名称、順序",
        options: "開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_VISIT_PURPOSES, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importVisitPurposes,
      }}
    />
  );
}

const PAYMENT_METHODS = graphql(`
  query AllPaymentMethods {
    paymentMethods(includesAll: true) {
      id
      name
      sortOrder
      isDefaultOutpatient
      isDefaultInpatient
      validFrom
      validTo
    }
  }
`);

const REGISTER_PAYMENT_METHOD = graphql(`
  mutation RegisterPaymentMethod($input: PaymentMethodInput!) {
    registerPaymentMethod(input: $input) {
      id
    }
  }
`);

const CHANGE_PAYMENT_METHOD = graphql(`
  mutation ChangePaymentMethod($id: Long!, $effectiveFrom: Date!, $input: PaymentMethodInput!) {
    changePaymentMethod(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_PAYMENT_METHOD = graphql(`
  mutation EndPaymentMethod($id: Long!, $lastDay: Date!) {
    endPaymentMethod(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_PAYMENT_METHODS = graphql(`
  mutation ImportPaymentMethods($csv: String!, $isCheckOnly: Boolean!) {
    importPaymentMethods(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const toPaymentMethodInput = (v: FormValues): PaymentMethodInput => ({
  name: v.name,
  sortOrder: Number(v.sortOrder),
  isDefaultOutpatient: isYes(v.isDefaultOutpatient),
  isDefaultInpatient: isYes(v.isDefaultInpatient),
});

export function PaymentMethodSection() {
  const query = useData(PAYMENT_METHODS, {});
  const act = useAction();
  return (
    <MasterSection
      title="支払方法"
      query={query}
      rows={query.data?.paymentMethods ?? []}
      nameOf={(row) => row.name}
      columns={[
        { header: "順序", width: "w-20", align: "right", cell: (row) => row.sortOrder },
        { header: "外来の初期値", width: "w-28", cell: (row) => mark(row.isDefaultOutpatient) },
        { header: "入院の初期値", width: "w-28", cell: (row) => mark(row.isDefaultInpatient) },
      ]}
      fields={[
        { name: "name", label: "名称", required: true, width: "half" },
        { name: "sortOrder", label: "順序", type: "number", required: true, width: "half" },
        { name: "isDefaultOutpatient", label: "外来の初期値にする", type: "check", width: "half" },
        { name: "isDefaultInpatient", label: "入院の初期値にする", type: "check", width: "half" },
      ]}
      toValues={(row) => ({
        name: row.name,
        sortOrder: String(row.sortOrder),
        isDefaultOutpatient: flag(row.isDefaultOutpatient),
        isDefaultInpatient: flag(row.isDefaultInpatient),
      })}
      onRegister={(values, period) =>
        act(REGISTER_PAYMENT_METHOD, { input: { ...toPaymentMethodInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_PAYMENT_METHOD, { id, effectiveFrom, input: { ...toPaymentMethodInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_PAYMENT_METHOD, { id, lastDay })}
      csv={{
        headers: "名称、順序",
        options: "外来の初期値、入院の初期値、開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_PAYMENT_METHODS, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importPaymentMethods,
      }}
    />
  );
}

const NON_INSURED_SERVICES = graphql(`
  query AllNonInsuredServices {
    nonInsuredServices(includesAll: true) {
      id
      name
      category
      selectiveKind
      needsConsent
      isPosted
      priceWithTax
      taxRate
      validFrom
      validTo
    }
  }
`);

const REGISTER_NON_INSURED_SERVICE = graphql(`
  mutation RegisterNonInsuredService($input: NonInsuredServiceInput!) {
    registerNonInsuredService(input: $input) {
      id
    }
  }
`);

const CHANGE_NON_INSURED_SERVICE = graphql(`
  mutation ChangeNonInsuredService($id: Long!, $effectiveFrom: Date!, $input: NonInsuredServiceInput!) {
    changeNonInsuredService(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_NON_INSURED_SERVICE = graphql(`
  mutation EndNonInsuredService($id: Long!, $lastDay: Date!) {
    endNonInsuredService(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_NON_INSURED_SERVICES = graphql(`
  mutation ImportNonInsuredServices($csv: String!, $isCheckOnly: Boolean!) {
    importNonInsuredServices(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const SELECTIVE_KINDS = ["評価療養", "患者申出療養", "選定療養", "一部保険外療養"];

const toNonInsuredServiceInput = (v: FormValues): NonInsuredServiceInput => ({
  name: v.name,
  category: textOrNull(v.category),
  selectiveKind: textOrNull(v.selectiveKind) as NonInsuredServiceInput["selectiveKind"],
  priceWithTax: v.priceWithTax,
  taxRate: Number(v.taxRate),
  needsConsent: isYes(v.needsConsent),
  isPosted: isYes(v.isPosted),
});

export function NonInsuredServiceSection() {
  const query = useData(NON_INSURED_SERVICES, {});
  const act = useAction();
  return (
    <MasterSection
      title="保険外診療"
      query={query}
      rows={query.data?.nonInsuredServices ?? []}
      note="同意が要るものは、同意書がないと請求できません"
      nameOf={(row) => row.name}
      searchOf={(row) => [row.category]}
      columns={[
        { header: "分類", width: "w-28", cell: (row) => row.category ?? "―" },
        { header: "金額", width: "w-24", align: "right", cell: (row) => formatYen(Number(row.priceWithTax)) },
        { header: "税率", width: "w-16", align: "right", cell: (row) => `${row.taxRate}%` },
        { header: "同意", width: "w-16", cell: (row) => mark(row.needsConsent) },
        { header: "掲示", width: "w-16", cell: (row) => mark(row.isPosted) },
      ]}
      fields={[
        { name: "name", label: "名称", required: true, width: "half" },
        { name: "category", label: "分類", width: "half" },
        { name: "priceWithTax", label: "税込金額", type: "number", unit: "円", required: true, width: "half" },
        {
          name: "taxRate",
          label: "税率（%）",
          type: "select",
          options: ["0", "8", "10"],
          required: true,
          width: "half",
        },
        {
          name: "selectiveKind",
          label: "保険外併用療養費の種類（一般の自費なら空）",
          type: "select",
          options: SELECTIVE_KINDS,
        },
        { name: "needsConsent", label: "文書による同意が必要", type: "check", width: "half" },
        { name: "isPosted", label: "院内とウェブサイトに掲示済み", type: "check", width: "half" },
      ]}
      toValues={(row) => ({
        name: row.name,
        category: row.category ?? "",
        priceWithTax: decimalText(row.priceWithTax),
        taxRate: String(row.taxRate),
        selectiveKind: row.selectiveKind ?? "",
        needsConsent: flag(row.needsConsent),
        isPosted: flag(row.isPosted),
      })}
      onRegister={(values, period) =>
        act(REGISTER_NON_INSURED_SERVICE, { input: { ...toNonInsuredServiceInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_NON_INSURED_SERVICE, { id, effectiveFrom, input: { ...toNonInsuredServiceInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_NON_INSURED_SERVICE, { id, lastDay })}
      csv={{
        headers: "名称、税込金額、税率",
        options: "分類、保険外併用療養費の種類、同意が必要、掲示済み、開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_NON_INSURED_SERVICES, { csv, isCheckOnly }, isCheckOnly ? [] : undefined))
            .importNonInsuredServices,
      }}
    />
  );
}

const DOSAGE_USAGES = graphql(`
  query AllDosageUsages {
    dosageUsages(includesAll: true) {
      id
      name
      isAsNeeded
      validFrom
      validTo
    }
  }
`);

const REGISTER_DOSAGE_USAGE = graphql(`
  mutation RegisterDosageUsage($input: DosageUsageInput!) {
    registerDosageUsage(input: $input) {
      id
    }
  }
`);

const CHANGE_DOSAGE_USAGE = graphql(`
  mutation ChangeDosageUsage($id: Long!, $effectiveFrom: Date!, $input: DosageUsageInput!) {
    changeDosageUsage(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_DOSAGE_USAGE = graphql(`
  mutation EndDosageUsage($id: Long!, $lastDay: Date!) {
    endDosageUsage(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_DOSAGE_USAGES = graphql(`
  mutation ImportDosageUsages($csv: String!, $isCheckOnly: Boolean!) {
    importDosageUsages(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const toDosageUsageInput = (v: FormValues): DosageUsageInput => ({ name: v.name, isAsNeeded: isYes(v.isAsNeeded) });

export function DosageUsageSection() {
  const query = useData(DOSAGE_USAGES, {});
  const act = useAction();
  return (
    <MasterSection
      title="用法"
      query={query}
      rows={query.data?.dosageUsages ?? []}
      nameOf={(row) => row.name}
      columns={[{ header: "頓用", width: "w-20", cell: (row) => mark(row.isAsNeeded) }]}
      fields={[
        { name: "name", label: "用法", required: true, placeholder: "例：1 日 3 回毎食後" },
        { name: "isAsNeeded", label: "頓用", type: "check" },
      ]}
      toValues={(row) => ({ name: row.name, isAsNeeded: flag(row.isAsNeeded) })}
      onRegister={(values, period) =>
        act(REGISTER_DOSAGE_USAGE, { input: { ...toDosageUsageInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_DOSAGE_USAGE, { id, effectiveFrom, input: { ...toDosageUsageInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_DOSAGE_USAGE, { id, lastDay })}
      csv={{
        headers: "名称、頓用",
        options: "開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_DOSAGE_USAGES, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importDosageUsages,
      }}
    />
  );
}
