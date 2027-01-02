"use client";

import { useState } from "react";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { describeBundling, describeUnit, type Combination, type Unit } from "@/features/billing/accounting";
import { AccountingSetDialog } from "@/features/billing/accounting-set-dialog";
import { AddUnit } from "@/features/billing/add-unit";
import { ProblemList } from "@/features/billing/problem-list";
import { UnitDialog } from "@/features/billing/unit-dialog";
import { UnitTable } from "@/features/billing/unit-table";
import type { Choice } from "@/components/form";
import { graphql } from "@/gql";
import type { CalculationUnitInput, CalendarUnitChangeInput, CostCalendarDayQuery } from "@/gql/graphql";
import { formatDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const DAY = graphql(`
  query CostCalendarDay($calendarId: Long!, $date: Date!) {
    costCalendarDay(calendarId: $calendarId, date: $date) {
      totalPoints
      units {
        ...UnitFields
      }
      bundledItems {
        calculationItemId
        name
        bundledBy
        containers
      }
      problems {
        ...ProblemFields
      }
    }
  }
`);

const EDIT_DAY = graphql(`
  mutation EditCalendarDay(
    $calendarId: Long!
    $date: Date!
    $changes: [CalendarUnitChangeInput!]
    $additions: [CalculationUnitInput!]
  ) {
    editCalendarDay(calendarId: $calendarId, date: $date, changes: $changes, additions: $additions) {
      totalPoints
    }
  }
`);

type Props = {
  calendarId: number;
  patientId: number;
  date: string;
  combinations: Combination[];
  departments: Choice[];
  canEdit: boolean;
  onClose: () => void;
};

/** D13 日別会計（UC-065 の A2）。外来会計と同じ表を使う */
export function DayDialog(props: Props) {
  const query = useData(DAY, { calendarId: props.calendarId, date: props.date });
  return (
    <Dialog open onOpenChange={(open) => !open && props.onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>{formatDate(props.date)} の会計</DialogTitle>
          <DialogDescription>
            この日の項目だけを直します。
            {query.data && `合計 ${formatNumber(query.data.costCalendarDay.totalPoints)}点`}
          </DialogDescription>
        </DialogHeader>
        <Loaded query={query}>{({ costCalendarDay }) => <DayBody {...props} day={costCalendarDay} />}</Loaded>
      </DialogContent>
    </Dialog>
  );
}

function DayBody({
  calendarId,
  patientId,
  date,
  combinations,
  departments,
  canEdit,
  day: { units, bundledItems, problems },
  onClose,
}: Props & { day: CostCalendarDayQuery["costCalendarDay"] }) {
  const act = useAction();
  const { reasons, submit } = useSubmit();
  const [openUnit, setOpenUnit] = useState<Unit | null>(null);
  const [isAddingSet, setIsAddingSet] = useState(false);
  const change = (...changes: CalendarUnitChangeInput[]) => act(EDIT_DAY, { calendarId, date, changes });
  const add = (additions: CalculationUnitInput[]) => act(EDIT_DAY, { calendarId, date, additions });

  return (
    <>
      <div className="flex min-h-0 flex-col gap-3 overflow-y-auto p-1">
        <Refusal reasons={reasons} />
        <ProblemList
          problems={problems}
          isReadOnly={!canEdit}
          choosing={
            canEdit
              ? {
                  on: date,
                  setting: "入院",
                  onChoose: (procedureCode) => add([{ items: [{ procedureCode, quantity: "1" }] }]),
                }
              : undefined
          }
        />
        <UnitTable
          units={units}
          combinations={combinations}
          {...(canEdit && {
            onTimes: ({ unit }: Unit, count: number) => submit(() => change({ calculationUnitId: unit.id, count })),
            onInsurance: ({ unit }: Unit, insuranceCombinationId: number) =>
              submit(() => change({ calculationUnitId: unit.id, insuranceCombinationId })),
            onOpen: setOpenUnit,
            onRemove: ({ unit }: Unit) => submit(() => change({ calculationUnitId: unit.id, count: 0 })),
          })}
        />
        {bundledItems.length > 0 && (
          <section aria-label="包括の理由" className="rounded-lg bg-muted px-4 py-3 text-[0.8125rem]">
            <h3 className="mb-1 font-bold">点数に入れない項目</h3>
            <ul>
              {bundledItems.map((item) => (
                <li key={item.calculationItemId}>
                  {item.name}
                  <span className="ml-2 text-muted-foreground">
                    {item.containers.length > 0
                      ? `${item.containers.join("、")}に含まれる`
                      : item.bundledBy && describeBundling(item.bundledBy)}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        )}
        {canEdit && (
          <>
            <Button variant="secondary" className="flex-none self-start" onClick={() => setIsAddingSet(true)}>
              セットから足す
            </Button>
            <AddUnit on={date} setting="入院" combinations={combinations} onAdd={(input) => add([input])} />
          </>
        )}
      </div>
      <DialogFooter>
        <Button variant="secondary" onClick={onClose}>
          閉じる
        </Button>
      </DialogFooter>
      {isAddingSet && (
        <AccountingSetDialog
          scope="入院"
          patientId={patientId}
          on={date}
          onAdd={add}
          onClose={() => setIsAddingSet(false)}
        />
      )}
      {openUnit && (
        <UnitDialog
          unit={openUnit}
          description={`${formatDate(date)} の「${describeUnit(openUnit)}」だけを直します。`}
          combinations={combinations}
          departments={departments}
          onClose={() => setOpenUnit(null)}
          onSave={({ unit, departmentId, items }) =>
            change({ calculationUnitId: openUnit.unit.id, ...unit, departmentId, items })
          }
        />
      )}
    </>
  );
}
