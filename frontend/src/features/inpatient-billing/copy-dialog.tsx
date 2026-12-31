"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { describeUnit } from "@/features/billing/accounting";
import { graphql } from "@/gql";
import { useAction } from "@/lib/query";
import { useCalendar, type CalendarRow } from "./calendar";

const COPY = graphql(`
  mutation CopyFromPreviousMonth($calendarId: Long!, $unitIds: [Long!]!) {
    copyFromPreviousMonth(calendarId: $calendarId, calculationUnitIds: $unitIds) {
      totalPoints
    }
  }
`);

/** 自動で算定する項目と食事は、取り込みで計上されるので、写さない */
const isCopyable = ({ items }: CalendarRow) =>
  items.every(({ item }) => item.origin !== "自動" && item.mealFeeId === null);

/** 前の月の項目を選んで、同じ日に写す（UC-065 の A3） */
export function CopyDialog({
  calendarId,
  previousId,
  onClose,
}: {
  calendarId: number;
  previousId: number;
  onClose: () => void;
}) {
  const act = useAction();
  const query = useCalendar(previousId);
  const rows = query.data?.costCalendar.rows.filter(isCopyable) ?? [];
  // 手で足したものは、初めから選んでおく
  const [changed, setChanged] = useState<Record<number, boolean>>({});
  const isChosen = ({ unit, items }: CalendarRow) =>
    changed[unit.id] ?? items.some(({ item }) => item.origin === "手動");

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="前の月から写す"
      description="選んだ項目を、同じ日に、同じ回数で付けます。入院していない日と、もう付いている日は飛ばします。"
      fields={[]}
      note={() => (
        <Loaded query={query}>
          {() => (
            <ul className="divide-y rounded-lg bg-muted px-4 py-1">
              {rows.length === 0 && <li className="py-2 text-muted-foreground">写せる項目はありません。</li>}
              {rows.map((row) => (
                <li key={row.unit.id}>
                  <label className="flex items-center gap-2.5 py-2">
                    <input
                      type="checkbox"
                      className="size-4.5 accent-primary"
                      checked={isChosen(row)}
                      onChange={(event) => setChanged({ ...changed, [row.unit.id]: event.target.checked })}
                    />
                    <span className="font-medium">{describeUnit(row)}</span>
                    <span className="ml-auto text-xs whitespace-nowrap text-muted-foreground">{row.days.length}日</span>
                  </label>
                </li>
              ))}
            </ul>
          )}
        </Loaded>
      )}
      action="写す"
      onSave={async () => {
        await act(COPY, { calendarId, unitIds: rows.filter(isChosen).map(({ unit }) => unit.id) });
        onClose();
      }}
    />
  );
}
