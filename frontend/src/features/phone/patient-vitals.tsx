"use client";

import { ThermometerIcon } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { buttonVariants } from "@/components/ui/button";
import { useMeasurements, useMeasurementSheet } from "@/features/measurements/measurement-sheet";
import { groupForCharts, VitalChart } from "@/features/measurements/vital-chart";
import { useVitalsCategory } from "@/features/wards/ward-vitals";
import { addDays } from "@/lib/format";
import { cn } from "@/lib/utils";
import { EmptyCard } from "./phone-page";
import type { ChartPartProps } from "./patient-screen";

const PERIODS = { "3日": 2, "7日": 6, "30日": 29 } as const;
type Period = keyof typeof PERIODS;

/** 検温の動き。数値ごとに、折れ線を一つずつ縦に並べる */
export function PatientVitals({ patient, now, stay }: ChartPartProps) {
  const today = now.slice(0, 10);
  const [period, setPeriod] = useState<Period>("7日");
  const categoryId = useVitalsCategory();
  const sheet = useMeasurementSheet(patient.id, categoryId).data;
  const query = useMeasurements(patient.id, categoryId, addDays(today, -PERIODS[period]), today);
  const groups = groupForCharts((sheet ?? []).filter(({ item, isVisible }) => isVisible && item.inputType === "数字"));
  return (
    <>
      <div className="flex items-center justify-between gap-2">
        <Chips label="期間" options={Object.keys(PERIODS) as Period[]} value={period} onChange={setPeriod} />
        {stay && (
          <Link href={`/m/vitals/${patient.id}`} className={cn(buttonVariants({ size: "sm" }), "h-9")}>
            <ThermometerIcon data-icon="inline-start" aria-hidden />
            検温を入れる
          </Link>
        )}
      </div>
      <Loaded query={{ ...query, data: sheet && query.data }}>
        {(measurements) =>
          measurements.length === 0 ? (
            <EmptyCard>この期間の検温はありません。</EmptyCard>
          ) : (
            <div className="flex flex-col gap-3 [&_figure]:rounded-xl [&_figure]:bg-background [&_figure]:shadow-raised">
              {groups.map((group) => (
                <VitalChart key={group.title} group={group} measurements={measurements} />
              ))}
            </div>
          )
        }
      </Loaded>
    </>
  );
}
