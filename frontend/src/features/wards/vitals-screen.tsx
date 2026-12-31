"use client";

import { useState } from "react";
import { DataTable, type Column } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { judge } from "@/features/measurements/measurement-value";
import { graphql } from "@/gql";
import type { WardMeasurementSheetsQuery } from "@/gql/graphql";
import { toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { bedName } from "./bed";
import { useWardStatus } from "./ward-status";
import { withWard } from "./with-ward";

const VITALS_CATEGORY = graphql(`
  query VitalsCategory {
    measurementCategories {
      category {
        id
        name
        isStandard
      }
    }
  }
`);

const SHEETS = graphql(`
  query WardMeasurementSheets($wardId: Long!, $categoryId: Long!) {
    wardMeasurementSheets(wardId: $wardId, measurementCategoryId: $categoryId) {
      patient {
        id
        patientNumber
        name
      }
      items {
        isVisible
        item {
          id
          name
          unit
          inputType
          decimalPlaces
        }
        normalRange {
          lowerLimit
          upperLimit
        }
      }
    }
  }
`);

const SAVE = graphql(`
  mutation SaveWardMeasurements($categoryId: Long!, $rows: [WardMeasurementRowInput!]!) {
    saveWardMeasurements(measurementCategoryId: $categoryId, rows: $rows) {
      recordedBy
    }
  }
`);

/** 一括入力に使う標準の分類 */
const VITALS = "バイタルサイン";

type Sheet = WardMeasurementSheetsQuery["wardMeasurementSheets"][number];
type Row = { id: string; sheet: Sheet };
/** 患者の番号、項目の番号の順 */
type Values = Record<number, Record<number, string>>;

/** S14 バイタルの一括入力（UC-030 の A1） */
export const VitalsScreen = withWard("vitals", function Vitals({ ward, now, layout }) {
  const act = useAction();
  const { isSending, reasons, submit, clear } = useSubmit();
  const categories = useData(VITALS_CATEGORY, {}).data?.measurementCategories;
  const categoryId = categories?.find(({ category }) => category.isStandard && category.name === VITALS)?.category.id;
  const query = useData(
    SHEETS,
    { wardId: ward.id, categoryId: categoryId ?? 0 },
    { enabled: categoryId !== undefined },
  );
  const beds = useBeds(ward.id, now.slice(0, 10));
  const [at, setAt] = useState(now);
  const [values, setValues] = useState<Values>({});
  const [savedCount, setSavedCount] = useState<number | null>(null);

  const sheets = query.data?.wardMeasurementSheets ?? [];
  const items = (sheets[0]?.items ?? []).filter(({ item }) => item.inputType === "数字");
  const filled = sheets.filter(({ patient }) => Object.values(values[patient.id] ?? {}).some(Boolean));

  function setValue(patientId: number, itemId: number, value: string) {
    clear();
    setSavedCount(null);
    setValues({ ...values, [patientId]: { ...values[patientId], [itemId]: value } });
  }

  const save = () =>
    submit(async () => {
      const rows = filled.map(({ patient }) => ({
        patientId: patient.id,
        recordedAt: toOffset(at),
        values: Object.entries(values[patient.id])
          .filter(([, value]) => value)
          .map(([itemId, value]) => ({ measurementItemId: Number(itemId), value })),
      }));
      await act(SAVE, { categoryId: categoryId!, rows });
      setSavedCount(rows.length);
      setValues({});
    });

  return layout(
    <>
      <ScreenTitle
        title="バイタルの一括入力"
        note={savedCount === null ? "H は高い、L は低い値です" : `${savedCount}人分を保存しました`}
      >
        <Input
          type="datetime-local"
          aria-label="記録日時"
          className="w-52"
          value={at}
          onChange={(event) => setAt(event.target.value)}
        />
        <Button className="font-bold" disabled={filled.length === 0 || !at || isSending} onClick={save}>
          {filled.length > 0 ? `${filled.length}人分を保存` : "保存"}
        </Button>
      </ScreenTitle>
      <div className="mb-3 empty:hidden">
        <Refusal reasons={reasons} />
      </div>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={sheets.map((sheet) => ({ id: String(sheet.patient.id), sheet }))}
            title={({ sheet }) => sheet.patient.name}
            titleHeader="患者"
            detail={({ sheet }) => beds.get(sheet.patient.id) ?? sheet.patient.patientNumber}
            empty="この病棟に入院中の患者はいません。"
            columns={items.map(({ item }): Column<Row> => ({
              header: (
                <>
                  {item.name}
                  <span className="block pb-1.5">{item.unit}</span>
                </>
              ),
              key: String(item.id),
              width: "w-26",
              cell: ({ sheet }) => (
                <ValueCell
                  sheet={sheet}
                  itemId={item.id}
                  value={values[sheet.patient.id]?.[item.id] ?? ""}
                  onChange={(value) => setValue(sheet.patient.id, item.id, value)}
                />
              ),
            }))}
          />
        )}
      </Loaded>
    </>,
  );
});

/** 患者の番号から、病室と病床の名前を引く */
function useBeds(wardId: number, date: string): Map<number, string> {
  const { data } = useWardStatus(date, wardId);
  const rooms = data?.wards.flatMap((ward) => ward.rooms) ?? [];
  return new Map(
    rooms.flatMap(({ room, patients }) =>
      patients.map(({ patient, bedPosition }) => [patient.id, bedName(room, bedPosition)] as const),
    ),
  );
}

function ValueCell({
  sheet,
  itemId,
  value,
  onChange,
}: {
  sheet: Sheet;
  itemId: number;
  value: string;
  onChange: (value: string) => void;
}) {
  const own = sheet.items.find(({ item }) => item.id === itemId);
  // 患者ごとに、出さないと決めた項目（UC-030 の A2）
  if (!own?.isVisible) return <span className="text-muted-foreground">―</span>;
  const flag = judge(value, own.normalRange);
  return (
    <span className="flex items-center gap-1.5">
      <Input
        type="number"
        step={1 / 10 ** (own.item.decimalPlaces ?? 0)}
        aria-label={`${sheet.patient.name}の${own.item.name}`}
        className={cn("h-8.5 w-18", flag && "font-bold text-problem")}
        value={value}
        onChange={(event) => onChange(event.target.value)}
      />
      {flag && <Badge variant="problem">{flag}</Badge>}
    </span>
  );
}
