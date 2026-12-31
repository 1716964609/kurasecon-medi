"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { withPatient, type PatientScreenProps } from "@/components/layout/patient-layout";
import { CalendarView } from "@/features/calendar/calendar-view";
import { ResultsView } from "@/features/lab-results/results-view";
import { graphql } from "@/gql";
import { useData } from "@/lib/query";
import { useUrlFilters } from "@/lib/use-url-filters";
import { MeasurementDialog } from "./measurement-dialog";
import { TablesView } from "./tables-view";

const CATEGORIES = graphql(`
  query MeasurementCategories {
    measurementCategories {
      category {
        id
        name
      }
    }
  }
`);

export type Category = { id: number; name: string };
/** 直す記録。日付は、記録を読み直すときに使う */
type RecordKey = { id: number; at: string };

export type DataViewProps = PatientScreenProps & {
  categories: Category[];
  /** 見方の切り替え */
  header: React.ReactNode;
  /** record を渡すと、その記録を直す */
  onInput: (category: Category, record?: RecordKey) => void;
  children?: React.ReactNode;
};

const VIEWS: Record<string, React.ComponentType<DataViewProps>> = {
  カレンダー: CalendarView,
  グラフと表: TablesView,
  検査結果: ResultsView,
};
const VIEW_NAMES = Object.keys(VIEWS);

/** S07 データ（UC-030、UC-049、UC-050、UC-075、UC-076） */
export const DataScreen = withPatient(function Data({ patient, now }) {
  const { params, setParam } = useUrlFilters();
  const { data } = useData(CATEGORIES, {});
  const [target, setTarget] = useState<{ category: Category; record?: RecordKey } | null>(null);
  const view = VIEW_NAMES.find((name) => name === params.get("view")) ?? VIEW_NAMES[0];
  const View = VIEWS[view];

  return (
    <View
      patient={patient}
      now={now}
      categories={data?.measurementCategories.map(({ category }) => category) ?? []}
      header={
        <Chips
          label="見方"
          options={VIEW_NAMES}
          value={view}
          onChange={(name) => setParam("view", name === VIEW_NAMES[0] ? null : name)}
        />
      }
      onInput={(category, record) => setTarget({ category, record })}
    >
      {target && <MeasurementDialog patientId={patient.id} now={now} {...target} onClose={() => setTarget(null)} />}
    </View>
  );
});
