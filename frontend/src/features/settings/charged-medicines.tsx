"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { parseMaster } from "@/features/diseases/disease-dialog";
import { graphql } from "@/gql";
import type { ChargedMedicinesQuery, LongListedMedicineInput, OtcSimilarMedicineInput } from "@/gql/graphql";
import { formatPeriod } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useAsOf } from "./as-of-date";
import { diseaseField } from "./code-field";
import { csvField } from "./csv-import-dialog";
import { mark } from "./master-values";
import { readRows, type FileKind } from "./national-files";
import { useMedicineNames } from "./national-names";
import { useCan } from "./permissions";

// S32 のうち、特別の料金を払う薬（UC-006）。国の一覧を、適用開始日からまるごと入れ替える

const CHARGED = graphql(`
  query ChargedMedicines($on: Date!) {
    chargeStandards(on: $on) {
      otcSimilarMedicines {
        id
        medicineMasterId
        quarterPrice
        insuredPrice
        isExemptForPregnancy
        isExemptForLactation
        longTermCondition
        effectiveFrom
        effectiveTo
      }
      otcExemptIndications {
        id
        otcSimilarMedicineId
        indication
      }
      longListedMedicines {
        id
        medicineMasterId
        highestGenericPrice
        halfDifference
        insuredPrice
        effectiveFrom
        effectiveTo
      }
    }
  }
`);

const UPDATE_OTC = graphql(`
  mutation UpdateOtcSimilarMedicines(
    $effectiveFrom: Date!
    $rows: [OtcSimilarMedicineInput!]!
    $abolished: [String!]!
  ) {
    updateOtcSimilarMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {
      id
    }
  }
`);

const UPDATE_LONG_LISTED = graphql(`
  mutation UpdateLongListedMedicines(
    $effectiveFrom: Date!
    $rows: [LongListedMedicineInput!]!
    $abolished: [String!]!
  ) {
    updateLongListedMedicines(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCodes: $abolished) {
      id
    }
  }
`);

const REGISTER_INDICATION = graphql(`
  mutation RegisterOtcExemptIndications($id: Long!, $indications: [OtcExemptIndicationInput!]!) {
    registerOtcExemptIndications(otcSimilarMedicineId: $id, indications: $indications) {
      id
    }
  }
`);

const OTC_COLUMNS: FileKind["columns"] = [
  { header: "医薬品コード", name: "medicineCode", required: true },
  { header: "薬価の 4 分の 1", name: "quarterPrice", type: "decimal", required: true },
  { header: "保険の計算に使う価格", name: "insuredPrice", type: "decimal", required: true },
  { header: "妊婦を除く", name: "isExemptForPregnancy", type: "flag" },
  { header: "授乳婦を除く", name: "isExemptForLactation", type: "flag" },
  { header: "長期使用で除く条件", name: "longTermCondition" },
];
const LONG_LISTED_COLUMNS: FileKind["columns"] = [
  { header: "医薬品コード", name: "medicineCode", required: true },
  { header: "後発品の最高価", name: "highestGenericPrice", type: "decimal", required: true },
  { header: "差額の 2 分の 1", name: "halfDifference", type: "decimal", required: true },
  { header: "保険の計算に使う価格", name: "insuredPrice", type: "decimal", required: true },
];

const price = (value: string) => `${Number(value)}円`;

type OtcMedicine = ChargedMedicinesQuery["chargeStandards"]["otcSimilarMedicines"][number];

export function OtcSimilarSection() {
  const { on, input } = useAsOf("OTC 類似薬");
  const query = useData(CHARGED, { on }, { enabled: on !== "" });
  const act = useAction();
  const canEdit = useCan("マスター編集");
  const [dialog, setDialog] = useState<"入れ替え" | OtcMedicine | null>(null);
  const { otcSimilarMedicines = [], otcExemptIndications = [] } = query.data?.chargeStandards ?? {};
  const { nameOf } = useMedicineNames(otcSimilarMedicines.map((medicine) => medicine.medicineMasterId));
  const indicationsOf = (id: number) =>
    otcExemptIndications.filter(({ otcSimilarMedicineId }) => otcSimilarMedicineId === id);
  return (
    <section aria-label="OTC 類似薬">
      <ScreenTitle title="OTC 類似薬" note={`${otcSimilarMedicines.length}件`}>
        {input}
        <Button className="font-bold" disabled={!canEdit} onClick={() => setDialog("入れ替え")}>
          新しい一覧に入れ替える
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={otcSimilarMedicines.map((medicine) => ({ ...medicine, id: String(medicine.id), medicine }))}
            title={({ medicine }) => nameOf(medicine.medicineMasterId)}
            titleHeader="医薬品"
            empty="この日に使う一覧は、まだありません。"
            columns={[
              {
                header: "薬価の 4 分の 1",
                width: "w-28",
                align: "right",
                cell: ({ medicine }) => price(medicine.quarterPrice),
              },
              { header: "妊婦を除く", width: "w-24", cell: ({ medicine }) => mark(medicine.isExemptForPregnancy) },
              { header: "授乳婦を除く", width: "w-24", cell: ({ medicine }) => mark(medicine.isExemptForLactation) },
              {
                header: "OTC にない効能",
                width: "w-1/5",
                wrap: true,
                cell: ({ medicine }) =>
                  indicationsOf(medicine.id)
                    .map(({ indication }) => indication)
                    .join("、") || "―",
              },
              {
                header: "期間",
                width: "w-36",
                cell: ({ medicine }) => formatPeriod(medicine.effectiveFrom, medicine.effectiveTo),
              },
              {
                header: "操作",
                width: "w-24",
                cell: ({ medicine }) => (
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-info hover:text-info"
                    disabled={!canEdit}
                    onClick={() => setDialog(medicine)}
                  >
                    効能を足す
                  </Button>
                ),
              },
            ]}
          />
        )}
      </Loaded>
      {dialog === "入れ替え" && (
        <ReplaceDialog
          title="OTC 類似薬の一覧を入れ替える"
          columns={OTC_COLUMNS}
          onReplace={(effectiveFrom, rows, abolished) =>
            act(UPDATE_OTC, { effectiveFrom, rows: rows as OtcSimilarMedicineInput[], abolished })
          }
          onClose={() => setDialog(null)}
        />
      )}
      {dialog !== null && dialog !== "入れ替え" && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title="OTC にない効能を足す"
          description={`${nameOf(dialog.medicineMasterId)}を、この効能の病気に使うときは、特別の料金を徴収しません。`}
          fields={[
            { name: "indication", label: "効能", required: true },
            diseaseField({ name: "disease", label: "当たる傷病名" }),
          ]}
          onSave={async ({ indication, disease }) => {
            const diseaseCode = parseMaster(disease)?.code ?? null;
            await act(REGISTER_INDICATION, { id: dialog.id, indications: [{ indication, diseaseCode }] });
            setDialog(null);
          }}
        />
      )}
    </section>
  );
}

export function LongListedSection() {
  const { on, input } = useAsOf("長期収載品");
  const query = useData(CHARGED, { on }, { enabled: on !== "" });
  const act = useAction();
  const canEdit = useCan("マスター編集");
  const [isReplacing, setIsReplacing] = useState(false);
  const medicines = query.data?.chargeStandards.longListedMedicines ?? [];
  const { nameOf } = useMedicineNames(medicines.map((medicine) => medicine.medicineMasterId));
  return (
    <section aria-label="長期収載品">
      <ScreenTitle title="長期収載品" note={`${medicines.length}件`}>
        {input}
        <Button className="font-bold" disabled={!canEdit} onClick={() => setIsReplacing(true)}>
          新しい一覧に入れ替える
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={medicines.map((medicine) => ({ ...medicine, id: String(medicine.id) }))}
            title={(medicine) => nameOf(medicine.medicineMasterId)}
            titleHeader="先発品"
            empty="この日に使う一覧は、まだありません。"
            columns={[
              {
                header: "後発品の最高価",
                width: "w-32",
                align: "right",
                cell: (medicine) => price(medicine.highestGenericPrice),
              },
              {
                header: "差額の 2 分の 1",
                width: "w-32",
                align: "right",
                cell: (medicine) => price(medicine.halfDifference),
              },
              {
                header: "保険の計算に使う価格",
                width: "w-36",
                align: "right",
                cell: (medicine) => price(medicine.insuredPrice),
              },
              {
                header: "期間",
                width: "w-36",
                cell: (medicine) => formatPeriod(medicine.effectiveFrom, medicine.effectiveTo),
              },
            ]}
          />
        )}
      </Loaded>
      {isReplacing && (
        <ReplaceDialog
          title="長期収載品の一覧を入れ替える"
          columns={LONG_LISTED_COLUMNS}
          onReplace={(effectiveFrom, rows, abolished) =>
            act(UPDATE_LONG_LISTED, { effectiveFrom, rows: rows as LongListedMedicineInput[], abolished })
          }
          onClose={() => setIsReplacing(false)}
        />
      )}
    </section>
  );
}

/** 国の一覧の CSV で入れ替える。前の一覧にあって新しい一覧にない薬は、廃止するコードに書く */
function ReplaceDialog({
  title,
  columns,
  onReplace,
  onClose,
}: {
  title: string;
  columns: FileKind["columns"];
  onReplace: (effectiveFrom: string, rows: unknown[], abolished: string[]) => Promise<unknown>;
  onClose: () => void;
}) {
  const [file, setFile] = useState<ReturnType<typeof readRows>>({ rows: [], problems: [] });
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={title}
      description="適用開始日から使う一覧を、全件入れます。いまの一覧は、その前日で終わります。"
      fields={[
        { name: "effectiveFrom", label: "適用開始日", type: "date", required: true },
        csvField((csv) => setFile(readRows(csv, columns))),
        { name: "abolished", label: "一覧から外す薬のコード（1 行に一つ）", type: "textarea" },
      ]}
      validate={() => ({ file: file.problems.length > 0 ? "読めない行を直してください。" : undefined })}
      note={({ file: name }) => (
        <div className="flex flex-col gap-3">
          <p className="text-xs text-muted-foreground">
            見出し：{columns.map(({ header, required }) => `${header}${required ? "＊" : ""}`).join("、")}
          </p>
          {name && file.problems.length === 0 && <Notice tone="info">{file.rows.length} 件を読みました。</Notice>}
          {file.problems.length > 0 && (
            <Notice tone="problem" title="読めない行があります">
              <ul>
                {file.problems.slice(0, 20).map((problem) => (
                  <li key={problem}>{problem}</li>
                ))}
              </ul>
            </Notice>
          )}
        </div>
      )}
      action="入れ替える"
      onSave={async ({ effectiveFrom, abolished }) => {
        await onReplace(effectiveFrom, file.rows, abolished.split(/\s+/).filter(Boolean));
        onClose();
      }}
    />
  );
}
