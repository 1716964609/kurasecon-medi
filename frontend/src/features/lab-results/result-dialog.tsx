"use client";

import { useState } from "react";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import type { OrderView } from "@/features/orders/order-view";
import { graphql } from "@/gql";
import type { LabResultSheetQuery } from "@/gql/graphql";
import { addDays, formatDate, formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { formatRange } from "./range";

const SHEET = graphql(`
  query LabResultSheet($orderId: Long!, $patientId: Long!, $from: Date!, $to: Date!) {
    labTestResultSheet(orderId: $orderId) {
      entries {
        category
        enteredByName
        labTest {
          id
          name
          unit
        }
        range {
          lowerLimit
          upperLimit
        }
        result {
          value
          abnormalFlag
          comment
          source
          enteredAt
        }
      }
    }
    labTestResults(patientId: $patientId, from: $from, to: $to) {
      rows {
        labTest {
          id
        }
        cells {
          testedOn
          result {
            value
          }
        }
      }
    }
  }
`);

const ENTER = graphql(`
  mutation EnterLabResults($orderId: Long!, $results: [LabTestResultInput!]!) {
    enterLabTestResults(orderId: $orderId, results: $results) {
      order {
        id
      }
    }
  }
`);

const HISTORY = graphql(`
  query LabResultHistory($orderId: Long!, $labTestId: Long!) {
    labTestResultHistory(orderId: $orderId, labTestId: $labTestId) {
      enteredByName
      result {
        id
        value
        enteredAt
      }
    }
  }
`);

/** 前回の値を探す日数。一度に読めるのは 1 年分まで */
const DAYS_TO_SEARCH = 364;

type Entry = LabResultSheetQuery["labTestResultSheet"]["entries"][number];
type Entered = Record<number, { value: string; comment: string }>;

/** D20 検体検査 1 件の結果。まだなければ入力から始める（UC-076） */
export function LabResultDialog({
  order,
  onClose,
}: {
  order: Pick<OrderView["order"], "id" | "patientId" | "startDate">;
  onClose: () => void;
}) {
  const testedOn = order.startDate!;
  const query = useData(SHEET, {
    orderId: order.id,
    patientId: order.patientId,
    from: addDays(testedOn, -DAYS_TO_SEARCH),
    to: addDays(testedOn, -1),
  });
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>検体検査の結果</DialogTitle>
          <DialogDescription>{formatDate(testedOn)} の検査</DialogDescription>
        </DialogHeader>
        <Loaded query={query}>{(data) => <Results orderId={order.id} data={data} onClose={onClose} />}</Loaded>
      </DialogContent>
    </Dialog>
  );
}

function Results({ orderId, data, onClose }: { orderId: number; data: LabResultSheetQuery; onClose: () => void }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const { entries } = data.labTestResultSheet;
  const hasResult = entries.some(({ result }) => result);
  const [entered, setEntered] = useState<Entered | null>(hasResult ? null : {});
  const categories = [...new Set(entries.map(({ category }) => category))];

  function previousOf(labTestId: number) {
    const cells = data.labTestResults
      .flatMap(({ rows }) => rows)
      .find(({ labTest }) => labTest.id === labTestId)?.cells;
    const last = cells?.findLast(({ result }) => result);
    return last ? `${last.result!.value}（${formatShortDate(last.testedOn)}）` : "―";
  }

  const startEditing = () =>
    setEntered(
      Object.fromEntries(
        entries.map(({ labTest, result }) => [
          labTest.id,
          { value: result?.value ?? "", comment: result?.comment ?? "" },
        ]),
      ),
    );

  async function save(values: Entered) {
    const results = Object.entries(values).map(([id, { value, comment }]) => ({
      labTestId: Number(id),
      value: value.trim() || null,
      comment: comment.trim() || null,
    }));
    await act(ENTER, { orderId, results });
    setEntered(null);
  }

  return (
    <form
      className="flex min-h-0 flex-col gap-4"
      onSubmit={(event) => {
        event.preventDefault();
        if (entered) submit(() => save(entered));
      }}
    >
      <div className="min-h-0 overflow-y-auto">
        <table className="w-full table-fixed">
          <thead className="text-left text-xs text-muted-foreground">
            <tr className="[&>th]:pb-2 [&>th]:font-normal">
              <th scope="col">項目</th>
              <th scope="col" className="w-38">
                値
              </th>
              <th scope="col" className="w-24">
                基準値
              </th>
              <th scope="col" className="w-30">
                前回
              </th>
              <th scope="col" className="w-38">
                コメント
              </th>
            </tr>
          </thead>
          {categories.map((category) => (
            <tbody key={category}>
              <tr>
                <th scope="rowgroup" colSpan={5} className="border-b pt-3 pb-1 text-left text-[0.8125rem] font-bold">
                  {category}
                </th>
              </tr>
              {entries
                .filter((entry) => entry.category === category)
                .map((entry) => (
                  <ResultRow
                    key={entry.labTest.id}
                    orderId={orderId}
                    entry={entry}
                    previous={previousOf(entry.labTest.id)}
                    entered={entered && (entered[entry.labTest.id] ?? { value: "", comment: "" })}
                    onChange={(values) => setEntered({ ...entered, [entry.labTest.id]: values })}
                  />
                ))}
            </tbody>
          ))}
        </table>
      </div>
      <p className="text-xs text-muted-foreground">
        {entered
          ? "まだ出ていない項目は、空のまま保存できます。H と L の印は、保存すると付きます。"
          : "結果があるオーダーは、変えることも取り消すこともできません。"}
      </p>
      <Refusal reasons={reasons} />
      <DialogFooter>
        {entered ? (
          <>
            <Button variant="secondary" onClick={hasResult ? () => setEntered(null) : onClose}>
              やめる
            </Button>
            <Button type="submit" disabled={isSending || Object.keys(entered).length === 0}>
              結果を保存
            </Button>
          </>
        ) : (
          <>
            <Button variant="secondary" onClick={startEditing}>
              結果を直す
            </Button>
            <Button onClick={onClose}>閉じる</Button>
          </>
        )}
      </DialogFooter>
    </form>
  );
}

function ResultRow({
  orderId,
  entry: { labTest, range, result, enteredByName },
  previous,
  entered,
  onChange,
}: {
  orderId: number;
  entry: Entry;
  previous: string;
  /** 入力しているとき */
  entered: Entered[number] | null;
  onChange: (values: Entered[number]) => void;
}) {
  const [showsHistory, setShowsHistory] = useState(false);
  const flag = !entered && result?.abnormalFlag;
  return (
    <tr className="[&>td]:border-b [&>td]:py-1.5 [&>td]:align-top">
      <td className="pr-3">
        <span className="font-medium">{labTest.name}</span>
        {!entered && result && (
          <span className="block text-xs text-muted-foreground">
            {result.source}：{enteredByName}　{formatDateTime(toLocal(result.enteredAt))}
            <Button variant="ghost" size="xs" onClick={() => setShowsHistory(!showsHistory)}>
              {showsHistory ? "閉じる" : "履歴"}
            </Button>
            {showsHistory && <ResultHistory orderId={orderId} labTestId={labTest.id} />}
          </span>
        )}
      </td>
      <td>
        <span className="flex items-center gap-1.5">
          {entered ? (
            <Input
              aria-label={`${labTest.name}の値`}
              className="h-8 w-22 text-right"
              value={entered.value}
              onChange={(event) => onChange({ ...entered, value: event.target.value })}
            />
          ) : result ? (
            <span className={cn(flag && "font-bold")}>{result.value}</span>
          ) : (
            <span className="text-muted-foreground">結果待ち</span>
          )}
          {(entered || result) && <span className="text-xs text-muted-foreground">{labTest.unit}</span>}
          {flag && <Badge variant="problem">{flag}</Badge>}
        </span>
      </td>
      <td className="text-muted-foreground">{formatRange(range)}</td>
      <td className="text-muted-foreground">{previous}</td>
      <td>
        {entered ? (
          <Input
            aria-label={`${labTest.name}のコメント`}
            className="h-8"
            maxLength={500}
            value={entered.comment}
            onChange={(event) => onChange({ ...entered, comment: event.target.value })}
          />
        ) : (
          result?.comment
        )}
      </td>
    </tr>
  );
}

/** 直す前の値も残る（BR-245） */
function ResultHistory(variables: { orderId: number; labTestId: number }) {
  const { data } = useData(HISTORY, variables);
  return data?.labTestResultHistory.map(({ enteredByName, result }) => (
    <span key={result.id} className="block">
      {result.value}　{enteredByName}　{formatDateTime(toLocal(result.enteredAt))}
    </span>
  ));
}
