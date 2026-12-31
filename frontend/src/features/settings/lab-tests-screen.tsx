"use client";

import { SEPARATOR, YES, type FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { AllLabTestsQuery, LabTestInput } from "@/gql/graphql";
import { isActiveOn } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { procedureField } from "./code-field";
import { MasterSection } from "./master-section";
import { MasterTabs } from "./master-tabs";
import { useProcedureNames } from "./national-names";
import { decimalText, flag, isYes, mark, numberOrNull, numberText, textOrNull } from "./master-values";

const LAB_TESTS = graphql(`
  query AllLabTests {
    labTests(includesAll: true) {
      id
      name
      formalName
      kana
      jlac10Code
      testCode
      parentTestId
      medicalProcedureMasterId
      isOrderable
      isClaimable
      isExternal
      laboratoryName
      resultCategory
      sortOrder
      unit
      decimalPlaces
      maleLowerLimit
      maleUpperLimit
      femaleLowerLimit
      femaleUpperLimit
      validFrom
      validTo
    }
  }
`);

const REGISTER_LAB_TEST = graphql(`
  mutation RegisterLabTest($input: LabTestInput!) {
    registerLabTest(input: $input) {
      id
    }
  }
`);

const CHANGE_LAB_TEST = graphql(`
  mutation ChangeLabTest($id: Long!, $effectiveFrom: Date!, $input: LabTestInput!) {
    changeLabTest(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_LAB_TEST = graphql(`
  mutation EndLabTest($id: Long!, $lastDay: Date!) {
    endLabTest(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const LAB_TEST_GROUPS = graphql(`
  query AllLabTestGroups {
    labTestGroups {
      group {
        id
        name
      }
      labTests {
        id
        name
      }
    }
  }
`);

const REGISTER_GROUP = graphql(`
  mutation RegisterLabTestGroup($name: String!, $labTestIds: [Long!]!) {
    registerLabTestGroup(name: $name, labTestIds: $labTestIds) {
      group {
        id
      }
    }
  }
`);

const UPDATE_GROUP = graphql(`
  mutation UpdateLabTestGroup($id: Long!, $name: String!, $labTestIds: [Long!]!) {
    updateLabTestGroup(id: $id, name: $name, labTestIds: $labTestIds) {
      group {
        id
      }
    }
  }
`);

/** S34 検査項目（UC-011） */
export function LabTestsScreen() {
  return <MasterTabs current="検査項目" tabs={{ 検査項目: LabTestSection, グループ: LabTestGroupSection }} />;
}

type LabTest = AllLabTestsQuery["labTests"][number];
const EXTERNAL = "院外";

function LabTestSection() {
  const query = useData(LAB_TESTS, {});
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  const tests = query.data?.labTests ?? [];
  const names = new Map(tests.map(({ id, name }) => [id, name]));
  const procedures = useProcedureNames(tests.map((test) => test.medicalProcedureMasterId));
  const parents = tests.filter((test) => test.parentTestId === null && isActiveOn(today, test.validFrom, test.validTo));
  return (
    <MasterSection
      title="検査項目"
      query={query}
      rows={tests}
      nameOf={(test) => test.name}
      detailOf={(test) => test.parentTestId !== null && `${names.get(test.parentTestId)}の子`}
      searchOf={(test) => [test.kana, test.formalName, test.jlac10Code, test.resultCategory]}
      columns={[
        { header: "結果の分類", width: "w-28", cell: (test) => test.resultCategory ?? "―" },
        { header: "基準値（男性／女性）", width: "w-52", cell: limitsText },
        { header: "場所", width: "w-16", cell: (test) => (test.isExternal ? EXTERNAL : "院内") },
        { header: "請求", width: "w-16", cell: (test) => mark(test.isClaimable) },
        { header: "オーダー", width: "w-20", cell: (test) => mark(test.isOrderable) },
      ]}
      fields={[
        { name: "name", label: "検査の名称", required: true, width: "half" },
        { name: "formalName", label: "正式名称", width: "half" },
        { name: "kana", label: "読み", width: "half" },
        {
          name: "parentTestId",
          label: "親項目",
          type: "select",
          options: parents.map(({ id, name }) => ({ value: String(id), label: name })),
          width: "half",
        },
        {
          name: "place",
          label: "院内か院外か",
          type: "select",
          options: ["院内", EXTERNAL],
          required: true,
          width: "half",
        },
        {
          name: "laboratoryName",
          label: "検査機関",
          required: true,
          width: "half",
          when: (v) => v.place === EXTERNAL,
        },
        { name: "jlac10Code", label: "JLAC10（17 桁）", maxLength: 17, width: "half" },
        { name: "testCode", label: "検査システムのコード", width: "half" },
        { name: "isOrderable", label: "医師がオーダーできる", type: "check", width: "half" },
        { name: "isClaimable", label: "請求する", type: "check", width: "half" },
        { ...procedureField({ name: "procedureCode", label: "請求する診療行為" }), when: (v) => isYes(v.isClaimable) },
        { name: "resultCategory", label: "結果の分類（空なら未分類）", width: "half" },
        { name: "sortOrder", label: "結果の表示順", type: "number", width: "half" },
        { name: "unit", label: "結果の単位", width: "half" },
        { name: "decimalPlaces", label: "小数点以下の桁数", type: "number", width: "half" },
        { name: "maleLowerLimit", label: "基準値の下限（男性）", type: "number", width: "half" },
        { name: "maleUpperLimit", label: "基準値の上限（男性）", type: "number", width: "half" },
        { name: "femaleLowerLimit", label: "基準値の下限（女性）", type: "number", width: "half" },
        { name: "femaleUpperLimit", label: "基準値の上限（女性）", type: "number", width: "half" },
      ]}
      initial={{ place: "院内", isOrderable: YES, isClaimable: YES }}
      lockedFields={["place", "laboratoryName"]}
      validate={(values, test) => ({
        procedureCode:
          test?.medicalProcedureMasterId && isYes(values.isClaimable) && !values.procedureCode
            ? "請求する診療行為を選んでください。"
            : undefined,
      })}
      toValues={(test) => ({ ...toValues(test), procedureCode: procedures.codeOf(test.medicalProcedureMasterId) })}
      onRegister={(values, period) => act(REGISTER_LAB_TEST, { input: { ...toInput(values), ...period } })}
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_LAB_TEST, { id, effectiveFrom, input: { ...toInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_LAB_TEST, { id, lastDay })}
    />
  );
}

function limitsText(test: LabTest) {
  const range = (lower: string | null, upper: string | null) =>
    lower === null && upper === null ? "―" : `${decimalText(lower)}～${decimalText(upper)}`;
  const male = range(test.maleLowerLimit, test.maleUpperLimit);
  const female = range(test.femaleLowerLimit, test.femaleUpperLimit);
  return [male === female ? male : `${male}／${female}`, test.unit].filter(Boolean).join(" ");
}

const toValues = (test: LabTest): FormValues => ({
  name: test.name,
  formalName: test.formalName ?? "",
  kana: test.kana ?? "",
  parentTestId: numberText(test.parentTestId),
  place: test.isExternal ? EXTERNAL : "院内",
  laboratoryName: test.laboratoryName ?? "",
  jlac10Code: test.jlac10Code ?? "",
  testCode: test.testCode ?? "",
  isOrderable: flag(test.isOrderable),
  isClaimable: flag(test.isClaimable),
  resultCategory: test.resultCategory ?? "",
  sortOrder: numberText(test.sortOrder),
  unit: test.unit ?? "",
  decimalPlaces: numberText(test.decimalPlaces),
  maleLowerLimit: decimalText(test.maleLowerLimit),
  maleUpperLimit: decimalText(test.maleUpperLimit),
  femaleLowerLimit: decimalText(test.femaleLowerLimit),
  femaleUpperLimit: decimalText(test.femaleUpperLimit),
});

const toInput = (v: FormValues): LabTestInput => ({
  name: v.name,
  formalName: textOrNull(v.formalName),
  kana: textOrNull(v.kana),
  parentTestId: numberOrNull(v.parentTestId),
  isExternal: v.place === EXTERNAL,
  laboratoryName: textOrNull(v.laboratoryName),
  jlac10Code: textOrNull(v.jlac10Code),
  testCode: textOrNull(v.testCode),
  isOrderable: isYes(v.isOrderable),
  isClaimable: isYes(v.isClaimable),
  procedureCode: textOrNull(v.procedureCode),
  resultCategory: textOrNull(v.resultCategory),
  sortOrder: numberOrNull(v.sortOrder),
  unit: textOrNull(v.unit),
  decimalPlaces: numberOrNull(v.decimalPlaces),
  maleLowerLimit: textOrNull(v.maleLowerLimit),
  maleUpperLimit: textOrNull(v.maleUpperLimit),
  femaleLowerLimit: textOrNull(v.femaleLowerLimit),
  femaleUpperLimit: textOrNull(v.femaleUpperLimit),
});

function LabTestGroupSection() {
  const query = useData(LAB_TEST_GROUPS, {});
  const tests = useData(LAB_TESTS, {}).data?.labTests ?? [];
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  const toVariables = ({ name, labTestIds }: FormValues) => ({
    name,
    labTestIds: labTestIds.split(SEPARATOR).map(Number),
  });
  return (
    <MasterSection
      title="検査項目のグループ"
      note="オーダーの画面で、検査をまとめて見せる分け方です"
      query={query}
      rows={(query.data?.labTestGroups ?? []).map(({ group, labTests }) => ({ ...group, labTests }))}
      nameHeader="グループ"
      nameOf={(group) => group.name}
      searchOf={(group) => group.labTests.map(({ name }) => name)}
      columns={[
        {
          header: "検査項目",
          width: "w-1/2",
          wrap: true,
          cell: (group) => group.labTests.map(({ name }) => name).join(SEPARATOR) || "―",
        },
      ]}
      fields={[
        { name: "name", label: "グループ名", required: true },
        {
          name: "labTestIds",
          label: "検査項目",
          type: "multi",
          options: tests
            .filter((test) => isActiveOn(today, test.validFrom, test.validTo))
            .map(({ id, name }) => ({ value: String(id), label: name })),
          required: true,
        },
      ]}
      toValues={(group) => ({ name: group.name, labTestIds: group.labTests.map(({ id }) => id).join(SEPARATOR) })}
      onRegister={(values) => act(REGISTER_GROUP, toVariables(values))}
      onUpdate={({ id }, values) => act(UPDATE_GROUP, { id, ...toVariables(values) })}
    />
  );
}
