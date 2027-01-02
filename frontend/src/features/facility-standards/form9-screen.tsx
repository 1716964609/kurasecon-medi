"use client";

import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { CLOSE, FormDialog } from "@/components/form-dialog";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { csvField, RejectedLines } from "@/features/settings/csv-import-dialog";
import { graphql } from "@/gql";
import type { ImportNursingShiftsMutation, WardStaffingQuery } from "@/gql/graphql";
import { downloadCsvText } from "@/lib/download";
import { addMonths, formatDateTime, formatMonth, formatShortDate, toLocal } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useWards } from "@/lib/masters";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { useUrlFilters } from "@/lib/use-url-filters";
import { StandardsMenu } from "./standards-menu";

const STAFFING = graphql(`
  query WardStaffing($wardId: Long!, $yearMonth: String!) {
    wardStaffing(wardId: $wardId, yearMonth: $yearMonth) {
      meetsRatio
      nightExcessHours
      nightExcessMonths
      nightNurses
      notice
      nursingRatio
      patientsFrom
      patientsTo
      report {
        averageNightHours
        averagePatients
        nursesPerDay
        requiredNurses
        status
      }
      people {
        countedHours
        excludedHours
        isNurse
        nightExclusion
        nightHours
        staff {
          id
          name
          occupation
        }
        shifts {
          id
          startsAt
          endsAt
          excludedMinutes
          nightMinutes
          isNightOnly
        }
      }
    }
  }
`);

const IMPORT = graphql(`
  mutation ImportNursingShifts(
    $wardId: Long!
    $yearMonth: String!
    $nightStartsAt: String!
    $csv: String!
    $isCheckOnly: Boolean
  ) {
    importNursingShifts(
      wardId: $wardId
      yearMonth: $yearMonth
      nightStartsAt: $nightStartsAt
      csv: $csv
      isCheckOnly: $isCheckOnly
    ) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const CORRECT = graphql(`
  mutation CorrectNursingShift($id: Long!, $excludedMinutes: Int!, $nightMinutes: Int!) {
    correctNursingShift(id: $id, excludedMinutes: $excludedMinutes, nightMinutes: $nightMinutes) {
      meetsRatio
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmWardStaffing($wardId: Long!, $yearMonth: String!) {
    confirmWardStaffing(wardId: $wardId, yearMonth: $yearMonth) {
      meetsRatio
    }
  }
`);

const EXPORT = graphql(`
  query ExportForm9($wardId: Long!, $yearMonth: String!) {
    exportForm9(wardId: $wardId, yearMonth: $yearMonth)
  }
`);

type Staffing = WardStaffingQuery["wardStaffing"];
type Person = Staffing["people"][number];
type Rejection = ImportNursingShiftsMutation["importNursingShifts"]["rejected"][number];

const NIGHT_LIMIT = 72;
const number = (value: string) => formatNumber(Number(value));

/** S27 様式9（UC-053） */
export function Form9Screen() {
  const now = useNow();
  return now && <Form9 today={now.slice(0, 10)} />;
}

function Form9({ today }: { today: string }) {
  const act = useAction();
  const { params, setParam } = useUrlFilters();
  const { isSending, reasons, submit, clear } = useSubmit();
  const wards = useWards(today);
  const [dialog, setDialog] = useState<"取り込み" | "確定" | "印刷" | null>(null);
  const [person, setPerson] = useState<number | null>(null);
  const close = () => setDialog(null);
  // 様式9 は、終わった月の実績で作る
  const month = params.get("month") ?? addMonths(`${today.slice(0, 7)}-01`, -1).slice(0, 7);
  const ward = wards.find(({ value }) => value === params.get("ward")) ?? wards[0];
  const wardId = Number(ward?.value);
  const query = useData(STAFFING, { wardId, yearMonth: month }, { enabled: ward !== undefined });
  const staffing = query.error ? undefined : query.data?.wardStaffing;
  const isFinal = staffing?.report.status === "確定";
  // 勤務表を取り込むまでは、結果がない
  const isMissing = query.error?.code === "NOT_FOUND" || query.error?.code === "INVALID";

  return (
    <ListLayout
      title="施設基準"
      menu={
        <>
          <StandardsMenu current="様式9" />
          {wards.map(({ value, label }) => (
            <ListMenuItem
              key={value}
              label={label}
              selected={value === ward?.value}
              onSelect={() => {
                clear();
                setParam("ward", value);
              }}
            />
          ))}
        </>
      }
      filters={
        <Input
          type="month"
          aria-label="対象の月"
          className="bg-background"
          value={month}
          onChange={(event) => {
            clear();
            if (event.target.value) setParam("month", event.target.value);
          }}
        />
      }
    >
      <ScreenTitle
        title={`様式9　${ward?.label ?? ""}　${formatMonth(month)}`}
        note={staffing && (isFinal ? "確定済み" : "まだ確定していません")}
      >
        {!isFinal && (
          <Button variant="secondary" disabled={!ward} onClick={() => setDialog("取り込み")}>
            勤務表（CSV）を取り込む
          </Button>
        )}
        {staffing &&
          (isFinal ? (
            <>
              <Button
                variant="secondary"
                disabled={isSending}
                onClick={() =>
                  submit(async () => {
                    const { exportForm9 } = await act(EXPORT, { wardId, yearMonth: month }, []);
                    downloadCsvText(`様式9_${ward?.label}_${month}.csv`, exportForm9);
                  })
                }
              >
                CSV に出力
              </Button>
              <Button onClick={() => setDialog("印刷")}>様式9 を印刷</Button>
            </>
          ) : (
            <Button onClick={() => setDialog("確定")}>確定する</Button>
          ))}
      </ScreenTitle>
      <div className="mb-4 empty:hidden">
        <Refusal reasons={reasons} />
      </div>

      {isMissing ? (
        <p className="rounded-lg bg-muted px-4 py-14 text-center text-muted-foreground">
          {query.error!.message}
          <br />
          勤務表の実績（CSV）を取り込むと、看護の配置と夜勤の時間を計算します。
        </p>
      ) : (
        ward && (
          <Loaded query={query}>
            {({ wardStaffing }) => (
              <>
                <Figures staffing={wardStaffing} />
                <People people={wardStaffing.people} onOpen={setPerson} />
              </>
            )}
          </Loaded>
        )
      )}

      {dialog === "取り込み" && <ImportDialog wardId={wardId} month={month} onClose={close} />}
      <ConfirmDialog
        open={dialog === "確定"}
        onOpenChange={close}
        title="様式9 を確定しますか"
        description="確定すると、時間を直せなくなります。結果は施設基準の実績に渡します。"
        action="確定する"
        onConfirm={() => act(CONFIRM, { wardId, yearMonth: month })}
      />
      {person !== null && staffing && (
        <PersonDialog
          person={staffing.people.find(({ staff }) => staff.id === person)!}
          isFinal={isFinal}
          onClose={() => setPerson(null)}
        />
      )}
      {dialog === "印刷" && staffing && (
        <Form9Print staffing={staffing} title={`${ward?.label}　${formatMonth(month)}`} onClose={close} />
      )}
    </ListLayout>
  );
}

function Figures({ staffing }: { staffing: Staffing }) {
  const { report, meetsRatio, nursingRatio, notice, nightNurses, patientsFrom, patientsTo } = staffing;
  const isOverNight = Number(staffing.nightExcessHours) > 0;
  return (
    <>
      <dl className="mb-4 grid grid-cols-4 gap-3">
        <Figure
          label="1 日平均入院患者数"
          value={`${report.averagePatients}人`}
          note={`${formatShortDate(patientsFrom)}～${formatShortDate(patientsTo)}`}
        />
        <Figure label="1 日に必要な人数" value={`${report.requiredNurses}人`} note={`${nursingRatio} 対 1`} />
        <Figure
          label="1 日看護配置数"
          value={`${number(report.nursesPerDay)}人`}
          note={meetsRatio ? "足りています" : "足りません"}
          isProblem={!meetsRatio}
        />
        <Figure
          label="月平均夜勤時間"
          value={`${number(report.averageNightHours)}時間`}
          note={`上限 ${NIGHT_LIMIT}時間　${number(nightNurses)}人の平均`}
          isProblem={isOverNight}
        />
      </dl>
      {isOverNight && (
        <Notice
          tone="pending"
          className="mb-4"
          title={`${number(staffing.nightExcessHours)} 時間、超えています（${staffing.nightExcessMonths} か月目）`}
        >
          {notice}
        </Notice>
      )}
    </>
  );
}

function People({ people, onOpen }: { people: Person[]; onOpen: (staffId: number) => void }) {
  return (
    <DataTable
      rows={people.map((person) => ({ ...person, id: String(person.staff.id) }))}
      title={({ staff }) => staff.name}
      titleHeader="氏名（選ぶと、勤務ごとに直せます）"
      detail={({ staff }) => staff.occupation}
      onSelect={(id) => onOpen(Number(id))}
      empty="この月の勤務はありません。"
      columns={[
        { header: "算入する時間", width: "w-28", align: "right", cell: (row) => number(row.countedHours) },
        { header: "うち夜勤", width: "w-24", align: "right", cell: (row) => number(row.nightHours) },
        { header: "算入しない時間", width: "w-32", align: "right", cell: (row) => number(row.excludedHours) },
        {
          header: "夜勤の人数",
          width: "w-56",
          wrap: true,
          cell: ({ isNurse, nightExclusion }) =>
            nightExclusion ? (
              <Badge variant="outline">除く（{nightExclusion}）</Badge>
            ) : isNurse ? (
              "数える"
            ) : (
              <Badge variant="outline">対象外</Badge>
            ),
        },
      ]}
    />
  );
}

/** 勤務表の実績を取り込む。先に検査し、読めない行があれば、何も登録しない */
function ImportDialog({ wardId, month, onClose }: { wardId: number; month: string; onClose: () => void }) {
  const act = useAction();
  const [csv, setCsv] = useState("");
  const [rejected, setRejected] = useState<Rejection[]>([]);
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="勤務表を取り込む"
      description="この月の勤務を、ファイルの内容で置き換えます。登録できない行があれば、何も置き換えません。"
      fields={[
        csvField((text) => {
          setCsv(text);
          setRejected([]);
        }),
        { name: "nightStartsAt", label: "夜勤の時間帯（16 時間）の始まり", type: "time", required: true },
      ]}
      initial={{ nightStartsAt: "17:00" }}
      note={() => (
        <div className="flex flex-col gap-3">
          <p className="text-xs text-muted-foreground">
            見出し：職員のメールアドレス、開始、終了、算入できない分、うち夜勤帯の分、夜勤専従
          </p>
          <RejectedLines rejected={rejected} />
        </div>
      )}
      action="取り込む"
      onSave={async ({ nightStartsAt }) => {
        const variables = { wardId, yearMonth: month, nightStartsAt, csv };
        const checked = await act(IMPORT, { ...variables, isCheckOnly: true }, []);
        setRejected(checked.importNursingShifts.rejected);
        if (checked.importNursingShifts.rejected.length > 0) return;
        await act(IMPORT, { ...variables, isCheckOnly: false });
        onClose();
      }}
    />
  );
}

type Shift = Person["shifts"][number];

/** 一人の勤務。算入できない時間（有給、残業、病棟の外の勤務など）を、勤務ごとに直す（BR-135） */
function PersonDialog({ person, isFinal, onClose }: { person: Person; isFinal: boolean; onClose: () => void }) {
  const act = useAction();
  const [editing, setEditing] = useState<Shift | null>(null);
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${person.staff.name}の勤務`}
      description="有給休暇、残業、手術室など病棟の外の勤務、委員会の時間は、算入できません。"
      fields={[]}
      action={CLOSE}
      onSave={onClose}
      note={() => (
        <>
          <DataTable
            rows={person.shifts.map((shift) => ({ ...shift, id: String(shift.id) }))}
            title={({ startsAt }) => formatDateTime(toLocal(startsAt))}
            titleHeader={isFinal ? "開始" : "開始（選ぶと直せます）"}
            onSelect={isFinal ? undefined : (id) => setEditing(person.shifts.find((shift) => String(shift.id) === id)!)}
            columns={[
              { header: "終了", width: "w-40", cell: ({ endsAt }) => formatDateTime(toLocal(endsAt)) },
              { header: "算入しない分", width: "w-28", align: "right", cell: (shift) => shift.excludedMinutes },
              { header: "夜勤の分", width: "w-24", align: "right", cell: (shift) => shift.nightMinutes },
            ]}
          />
          {editing && (
            <FormDialog
              open
              onOpenChange={() => setEditing(null)}
              title="勤務の時間を直す"
              description={`${formatDateTime(toLocal(editing.startsAt))} から ${formatDateTime(toLocal(editing.endsAt))}`}
              fields={[
                {
                  name: "excludedMinutes",
                  label: "算入しない時間",
                  type: "number",
                  unit: "分",
                  required: true,
                  width: "half",
                },
                {
                  name: "nightMinutes",
                  label: "夜勤の時間（除いた後）",
                  type: "number",
                  unit: "分",
                  required: true,
                  width: "half",
                },
              ]}
              initial={{
                excludedMinutes: String(editing.excludedMinutes),
                nightMinutes: String(editing.nightMinutes),
              }}
              onSave={async ({ excludedMinutes, nightMinutes }) => {
                await act(CORRECT, {
                  id: editing.id,
                  excludedMinutes: Number(excludedMinutes),
                  nightMinutes: Number(nightMinutes),
                });
                setEditing(null);
              }}
            />
          )}
        </>
      )}
    />
  );
}

function Form9Print({ staffing, title, onClose }: { staffing: Staffing; title: string; onClose: () => void }) {
  const { report, nursingRatio, people } = staffing;
  return (
    <PrintDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="様式9 のプレビュー"
      fileName={["様式9", title]}
    >
      <p className="text-center text-xl font-bold">入院基本料の施設基準に係る届出書　様式9</p>
      <p className="text-right text-sm">{title}</p>
      <PrintRows
        rows={[
          ["1 日平均入院患者数", `${report.averagePatients}人`],
          ["看護配置", `${nursingRatio} 対 1`],
          ["1 日に必要な人数", `${report.requiredNurses}人`],
          ["1 日看護配置数", `${number(report.nursesPerDay)}人`],
          ["月平均夜勤時間", `${number(report.averageNightHours)}時間`],
        ]}
      />
      <PrintRows
        rows={people.map((person) => [
          `${person.staff.name}（${person.staff.occupation}）`,
          `算入 ${number(person.countedHours)}　夜勤 ${number(person.nightHours)}　除く ${number(person.excludedHours)}`,
        ])}
      />
    </PrintDialog>
  );
}

function Figure({
  label,
  value,
  note,
  isProblem,
}: {
  label: string;
  value: string;
  note: string;
  isProblem?: boolean;
}) {
  return (
    <div className="rounded-lg bg-muted px-5 py-4">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className={isProblem ? "text-2xl font-bold text-problem" : "text-2xl font-bold"}>{value}</dd>
      <dd className="text-xs text-muted-foreground">{note}</dd>
    </div>
  );
}
