"use client";

import { IdCardIcon, PlusIcon } from "lucide-react";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { Chips } from "@/components/chips";
import { FilterSelect } from "@/components/filter-select";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { PatientSearchBox } from "@/components/layout/patient-search-box";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { formatDate, minutesBetween, toLocal } from "@/lib/format";
import { useDoctors, useVisitPurposes } from "@/lib/masters";
import { useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { QualificationDialog } from "./qualification-dialog";
import { ReceptionDialog, type ReceivedPatient } from "./reception-dialog";
import { ReceptionFloor } from "./reception-floor";
import { ReceptionTable } from "./reception-table";
import { ReceptionToday } from "./reception-today";
import { SessionPanel } from "./session-panel";
import { SESSIONS } from "./session-row";

const STATUSES = ["受付", "診察中", "会計待", "会計済"] as const;

/** ほかの職員の受付と、診察の進み具合を映す間隔 */
const POLL_SECONDS = 15;

/** S03 外来受付（UC-016、UC-017、UC-018） */
export function ReceptionScreen() {
  const now = useNow();
  return now && <Reception now={now} />;
}

function Reception({ now }: { now: string }) {
  // 氏名は個人情報なので URL に入れない（NFR-030）
  const [keyword, setKeyword] = useState("");
  const [isReadingCard, setIsReadingCard] = useState(false);
  /** 受付を作る画面。カードで確かめた患者がいれば、初めから選んでおく */
  const [adding, setAdding] = useState<{ patient?: ReceivedPatient } | null>(null);
  const { params, setParam } = useUrlFilters();

  const today = now.slice(0, 10);
  const status = params.get("status") ?? ALL;
  const purposeId = params.get("purpose") ?? ALL;
  const doctorId = params.get("doctor");
  const layout = params.get("layout") === "list" ? "一覧" : "院内の図";
  const date = params.get("date") ?? today;
  const purposes = useVisitPurposes(date);
  const doctors = useDoctors(date);
  const query = useData(
    SESSIONS,
    { on: date, doctorId: doctorId ? Number(doctorId) : null },
    { pollSeconds: POLL_SECONDS },
  );

  // 件数は、状態以外の条件で絞り込んだあとの数にする
  const candidates = (query.data?.sessions ?? [])
    .filter(({ visitPurpose }) => purposeId === ALL || String(visitPurpose.id) === purposeId)
    .filter(({ patient }) => matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana));
  const rows = candidates.filter(({ session }) => status === ALL || session.status === status);
  const selected = candidates.find(({ session }) => String(session.id) === params.get("selected"));

  const waits = (query.data?.sessions ?? [])
    .filter(({ session }) => session.status === "受付")
    .map(({ session }) => minutesBetween(toLocal(session.scheduledAt), now));
  const longestWait = Math.max(0, ...waits);

  return (
    <ListLayout
      title="外来"
      panelLabel="選んだ患者"
      menu={[ALL, ...STATUSES].map((label) => (
        <ListMenuItem
          key={label}
          label={label}
          count={
            label === ALL ? candidates.length : candidates.filter(({ session }) => session.status === label).length
          }
          selected={status === label}
          onSelect={() => setParam("status", label)}
        />
      ))}
      search={<PatientSearchBox value={keyword} onChange={setKeyword} />}
      filters={
        <>
          <Input
            type="date"
            aria-label="日付"
            className="bg-background"
            value={date}
            onChange={(event) => {
              const value = event.target.value;
              setParam("date", value === "" || value === today ? null : value);
            }}
          />
          <FilterSelect
            label="来院目的"
            value={purposeId}
            options={purposes}
            onChange={(value) => setParam("purpose", value)}
          />
          <FilterSelect
            label="担当医"
            value={doctorId ?? ALL}
            options={doctors}
            onChange={(value) => setParam("doctor", value)}
          />
        </>
      }
      panel={
        selected ? (
          <SessionPanel
            key={selected.session.id}
            row={selected}
            now={now}
            onCancelled={() => setParam("selected", null)}
          />
        ) : (
          <EmptyPanel>一覧から患者を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      {date === today && (
        <ReceptionToday
          today={today}
          waitingToPay={(query.data?.sessions ?? []).filter(({ session }) => session.status === "会計待").length}
        />
      )}
      <ScreenTitle
        title={date === today ? "今日の受付" : `${formatDate(date)} の受付`}
        note={
          query.data &&
          `${rows.length}件${date === today && longestWait > 0 ? `　待ち時間は最長 ${longestWait} 分` : ""}`
        }
      >
        <Chips
          label="見せ方"
          options={["院内の図", "一覧"] as const}
          value={layout}
          onChange={(value) => setParam("layout", value === "一覧" ? "list" : null)}
        />
        <Button variant="secondary" className="h-9.5 px-5" onClick={() => setIsReadingCard(true)}>
          <IdCardIcon data-icon="inline-start" aria-hidden />
          カードで受付
        </Button>
        <Button className="h-9.5 px-5 font-bold" onClick={() => setAdding({})}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          受付を追加
        </Button>
      </ScreenTitle>

      <Loaded query={query}>
        {() =>
          layout === "院内の図" ? (
            <ReceptionFloor
              rows={candidates}
              now={now}
              isToday={date === today}
              status={status === ALL ? undefined : status}
              selectedId={selected?.session.id}
              onSelect={(id) => setParam("selected", id)}
            />
          ) : (
            <ReceptionTable
              rows={rows}
              today={today}
              selectedId={selected?.session.id}
              onSelect={(id) => setParam("selected", id)}
            />
          )
        }
      </Loaded>

      {adding && (
        <ReceptionDialog
          now={now}
          patient={adding.patient}
          onClose={() => setAdding(null)}
          onSaved={(id) => setParam("selected", String(id))}
        />
      )}
      {isReadingCard && (
        <QualificationDialog
          today={today}
          onClose={() => setIsReadingCard(false)}
          onReceive={(patient) => {
            setIsReadingCard(false);
            setAdding({ patient });
          }}
        />
      )}
    </ListLayout>
  );
}
