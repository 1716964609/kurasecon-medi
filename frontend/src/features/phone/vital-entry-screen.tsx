"use client";

import { useRouter } from "next/navigation";
import { use, useState } from "react";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { judge } from "@/features/measurements/measurement-value";
import { groupForCharts } from "@/features/measurements/vital-chart";
import { SAVE_VITALS, useVitalsCategory, useVitalSheets, type VitalSheet } from "@/features/wards/ward-vitals";
import { useWardStatus } from "@/features/wards/ward-status";
import { toOffset } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { describeAt } from "./describe-stay";
import { showFlash } from "./flash";
import { PatientAlertRow, PatientTitle } from "./patient-title";
import { Card, EmptyCard, PhonePage } from "./phone-page";
import { inpatientsOf, usePhoneWard, type Inpatient } from "./phone-ward";
import { latestOf, useRecentVitals } from "./vitals";

const LIST = "/m/vitals";

/** 一人分の検温。保存すると、次のまだの人に進む（UC-030） */
export function VitalEntryScreen({ params }: { params: Promise<{ patientId: string }> }) {
  const { patientId } = use(params);
  const now = useNow();
  return now && <VitalEntry key={patientId} patientId={Number(patientId)} now={now} />;
}

function VitalEntry({ patientId, now }: { patientId: number; now: string }) {
  const today = now.slice(0, 10);
  const { ward } = usePhoneWard(today);
  const query = useWardStatus(today, null);
  const all = inpatientsOf(query.data);
  const stay = all.find(({ patient }) => patient.id === patientId);
  // 記録を探した患者が、いま選んでいる病棟にいないこともある
  const wardId = stay?.ward.id ?? ward?.id;
  const sheets = useVitalSheets(wardId, useVitalsCategory());

  const sheet = sheets.data?.find(({ patient }) => patient.id === patientId);
  if (stay && sheet)
    return <EntryForm stay={stay} sheet={sheet} neighbors={all.filter((one) => one.ward.id === wardId)} now={now} />;
  return (
    <PhonePage title="検温" back={LIST}>
      <Loaded query={{ ...sheets, data: query.data && sheets.data, error: query.error ?? sheets.error }}>
        {() => <EmptyCard>入院中の患者だけに、検温を入れられます。</EmptyCard>}
      </Loaded>
    </PhonePage>
  );
}

function EntryForm({
  stay,
  sheet,
  neighbors,
  now,
}: {
  stay: Inpatient;
  sheet: VitalSheet;
  /** 同じ病棟の患者。病床の順 */
  neighbors: Inpatient[];
  now: string;
}) {
  const router = useRouter();
  const act = useAction();
  const { isSending, reasons, submit, clear } = useSubmit();
  const categoryId = useVitalsCategory();
  // 画面は裏に残ることがあるので、選び直すまでは、いつも今の時刻を使う
  const [chosenAt, setChosenAt] = useState<string | null>(null);
  const at = chosenAt ?? now;
  const [values, setValues] = useState<Record<number, string>>({});
  const today = now.slice(0, 10);
  const vitals = useRecentVitals(
    neighbors.map(({ patient }) => patient.id),
    today,
  );
  const records = vitals.recordsOf(stay.patient.id);
  const groups = groupForCharts(sheet.items.filter(({ item, isVisible }) => isVisible && item.inputType === "数字"));
  const filled = Object.entries(values).filter(([, value]) => value);

  // 病床の順で、この人より後ろの、まだの人。いなければ、初めから探す
  const index = neighbors.findIndex(({ patient }) => patient.id === stay.patient.id);
  const next = [...neighbors.slice(index + 1), ...neighbors.slice(0, index)].find(
    ({ patient }) => vitals.isLoaded && !vitals.isDoneToday(patient.id),
  );

  const save = () =>
    submit(async () => {
      await act(SAVE_VITALS, {
        categoryId: categoryId!,
        rows: [
          {
            patientId: stay.patient.id,
            recordedAt: toOffset(at),
            values: filled.map(([itemId, value]) => ({ measurementItemId: Number(itemId), value })),
          },
        ],
      });
      setValues({});
      setChosenAt(null);
      showFlash(`${stay.patient.name} さんの検温を保存しました`);
      router.replace(next ? `${LIST}/${next.patient.id}` : LIST);
    });

  return (
    <PhonePage
      back={LIST}
      title={<PatientTitle name={stay.patient.name} detail={`${stay.ward.name}　${stay.place}`} />}
      below={<PatientAlertRow patientId={stay.patient.id} alerts={stay.alerts} />}
      footer={
        <Button
          size="lg"
          className="flex-1"
          disabled={filled.length === 0 || !at || isSending || categoryId === undefined}
          onClick={save}
        >
          {next ? "保存して、次の人へ" : "保存する"}
        </Button>
      }
    >
      <Refusal reasons={reasons} />
      <Card>
        {records[0] && (
          <p className="border-b pb-2 text-xs text-muted-foreground">
            前回は {describeAt(records[0].record.recordedAt, today)}
          </p>
        )}
        <div className="divide-y">
          {groups.map(({ title, items }) => {
            const last = items.map(({ item }) => latestOf(records, item.id));
            const flag = items.map(({ item, normalRange }) => judge(values[item.id] ?? "", normalRange)).find(Boolean);
            return (
              <div key={title} className="flex min-h-16 items-center gap-2 py-2">
                <div className="min-w-0 flex-1">
                  <p className="flex items-center gap-1.5 text-base">
                    {title}
                    {flag && <Badge variant="problem">{flag}</Badge>}
                  </p>
                  {last[0] && (
                    <p className="text-xs text-muted-foreground">
                      前回 {last.map((value) => value?.value ?? "―").join("/")}
                      {last[0].at !== records[0].record.recordedAt && `　${describeAt(last[0].at, today)}`}
                    </p>
                  )}
                </div>
                {items.map(({ item }, position) => (
                  <span key={item.id} className="flex items-center gap-1.5">
                    {position > 0 && <span className="text-lg text-muted-foreground">/</span>}
                    <Input
                      inputMode={item.decimalPlaces ? "decimal" : "numeric"}
                      enterKeyHint="next"
                      autoComplete="off"
                      aria-label={item.name}
                      className={cn(
                        "h-12 border-input px-2 text-right text-2xl font-bold tabular-nums",
                        items.length > 1 ? "w-18" : "w-24",
                        flag && "text-problem",
                      )}
                      value={values[item.id] ?? ""}
                      onKeyDown={focusNext}
                      onChange={(event) => {
                        clear();
                        setValues({ ...values, [item.id]: toNumber(event.target.value) });
                      }}
                    />
                  </span>
                ))}
                <span className="w-10 flex-none text-xs text-muted-foreground">{items[0].item.unit}</span>
              </div>
            );
          })}
        </div>
      </Card>
      <label className="flex items-center justify-between gap-3 rounded-xl bg-background px-4 py-2.5 shadow-raised">
        記録日時
        <Input
          type="datetime-local"
          className="w-56"
          value={at}
          onChange={(event) => setChosenAt(event.target.value)}
        />
      </label>
    </PhonePage>
  );
}

/** 日本語の入力のまま打っても、数字として受け取る */
const toNumber = (text: string) => text.normalize("NFKC").replace(/[^0-9.]/g, "");

/** 改行のキーで、次の欄へ進む */
function focusNext(event: React.KeyboardEvent<HTMLInputElement>) {
  if (event.key !== "Enter") return;
  event.preventDefault();
  const fields = [...document.querySelectorAll<HTMLInputElement>("main input[inputmode]")];
  const next = fields[fields.indexOf(event.currentTarget) + 1];
  if (next) next.focus();
  else event.currentTarget.blur();
}
