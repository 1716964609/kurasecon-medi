"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { withPatient } from "@/fake/screens/layout/patient-layout";
import type { MeasurementRecord, Patient } from "@/fake/types";
import { CalendarView } from "@/fake/screens/calendar/calendar-view";
import { ResultsView } from "@/fake/screens/lab-results/results-view";
import { useUrlFilters } from "@/lib/use-url-filters";
import { MeasurementDialog } from "./measurement-dialog";
import { TablesView } from "./tables-view";

const VIEWS = { カレンダー: CalendarView, グラフと表: TablesView, 検査結果: ResultsView } as const;
type ViewName = keyof typeof VIEWS;
const VIEW_NAMES = Object.keys(VIEWS) as ViewName[];

/** S07 データ（UC-030、UC-049、UC-050、UC-075、UC-076） */
export const DataScreen = withPatient(function Data({ patient }: { patient: Patient }) {
  const { params, setParam } = useUrlFilters();
  const [target, setTarget] = useState<{ category: string; record?: MeasurementRecord } | null>(null);
  const view = VIEW_NAMES.find((name) => name === params.get("view")) ?? VIEW_NAMES[0];
  const View = VIEWS[view];

  return (
    <View
      patient={patient}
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
      {target && (
        <MeasurementDialog
          key={`${target.category}-${target.record?.id}`}
          patient={patient}
          {...target}
          onClose={() => setTarget(null)}
        />
      )}
    </View>
  );
});
