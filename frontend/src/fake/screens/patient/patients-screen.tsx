"use client";

import { PlusIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { Patient } from "@/fake/types";
import { formatAge, formatShortDate } from "@/lib/format";
import { matchesSearch } from "@/lib/search";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { stayDays } from "@/fake/screens/wards/rooms";
import { bedLabel, isInHospital, wardOf } from "@/fake/screens/wards/stay";
import { FilterSelect } from "@/components/filter-select";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { insuranceLabel } from "@/features/patient/insurance-label";
import { PatientDialog } from "./patient-dialog";

const VIEWS = ["すべて", "今日の外来", "入院中", "入院予定", "退院済み"] as const;
const TABS = [
  { label: "記録", path: "records" },
  { label: "データ", path: "data" },
  { label: "疾患", path: "diseases" },
  { label: "オーダー", path: "orders" },
  { label: "会計", path: "billing" },
  { label: "個人", path: "profile" },
  { label: "ファイル", path: "files" },
];

/** バックエンドにつながないときの S05 患者一覧 */
export function SamplePatientsScreen() {
  const { data } = useFakeStore();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [isAdding, setIsAdding] = useState(false);

  const today = data.now.slice(0, 10);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const doctor = params.get("doctor") ?? ALL;
  const wardName = params.get("ward") ?? ALL;
  const lastVisit = (patient: Patient) =>
    data.sessions
      .filter((s) => s.patientId === patient.id)
      .map((s) => s.scheduledAt)
      .sort()
      .at(-1);
  /** 退院予定の人は、まだ入院中に数える（BR-233） */
  const stayOf = (patient: Patient, name: (typeof VIEWS)[number]) =>
    data.hospitalizations.find(
      (h) =>
        h.patientId === patient.id &&
        (name === "入院中" ? isInHospital(h) : h.status === (name === "退院済み" ? "退院済" : name)),
    );
  const isIn = (patient: Patient, name: (typeof VIEWS)[number]) =>
    name === "すべて" || (name === "今日の外来" ? !!lastVisit(patient)?.startsWith(today) : !!stayOf(patient, name));
  /** 今の入院。なければ、入院の予定 */
  const currentStay = (patient: Patient) => stayOf(patient, "入院中") ?? stayOf(patient, "入院予定");
  const shownStay = (patient: Patient) =>
    view === "すべて" || view === "今日の外来" ? currentStay(patient) : stayOf(patient, view);
  const doctorsOf = (patient: Patient) => [
    shownStay(patient)?.doctor,
    ...data.sessions.filter((s) => s.patientId === patient.id && s.scheduledAt.startsWith(today)).map((s) => s.doctor),
  ];
  const wardNameOf = (patient: Patient) => {
    const found = shownStay(patient);
    return found && wardOf(data, found)?.name;
  };
  const isStayView = view === "入院中" || view === "入院予定" || view === "退院済み";

  const candidates = data.patients
    .filter((p) => matchesSearch(keyword, p.patientNumber, p.name, p.kana))
    .filter((p) => doctor === ALL || doctorsOf(p).includes(doctor))
    .filter((p) => wardName === ALL || wardNameOf(p) === wardName)
    .sort((a, b) => a.patientNumber.localeCompare(b.patientNumber));
  const rows = candidates.filter((p) => isIn(p, view));
  const selected = rows.find((p) => p.id === params.get("selected"));

  return (
    <ListLayout
      title="患者"
      panelLabel="選んだ患者"
      menu={VIEWS.map((label) => (
        <ListMenuItem
          key={label}
          label={label}
          count={candidates.filter((p) => isIn(p, label)).length}
          selected={view === label}
          onSelect={() => setParam("view", label)}
        />
      ))}
      filters={
        <>
          <Input
            type="search"
            aria-label="患者を探す"
            placeholder="患者番号、氏名"
            className="bg-background"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <FilterSelect
            label="担当医"
            value={doctor}
            options={data.doctors}
            onChange={(value) => setParam("doctor", value)}
          />
          <FilterSelect
            label="病棟"
            value={wardName}
            options={data.wards.map((w) => w.name)}
            onChange={(value) => setParam("ward", value)}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{selected.name}</h2>
              <p className="text-xs text-muted-foreground">
                {selected.patientNumber}　{formatAge(selected.birthDate, today)} {selected.sex}
              </p>
              {selected.note && <p className="mt-3 rounded-lg bg-paper px-3 py-2">{selected.note}</p>}
            </div>
            <ActionGroup>
              {TABS.map((tab) => (
                <ActionItem key={tab.path} onClick={() => router.push(`/patients/${selected.id}/${tab.path}`)}>
                  {tab.label}
                </ActionItem>
              ))}
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から患者を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={view === "すべて" ? "患者一覧" : view} note={`${rows.length}件`}>
        <Button className="font-bold" onClick={() => setIsAdding(true)}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          患者を登録
        </Button>
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(p) => p.name}
        titleHeader="患者"
        detail={(p) => (
          <>
            {p.patientNumber}　{p.kana}
          </>
        )}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        columns={[
          {
            header: "注意事項",
            width: "w-36",
            cell: (p) => (
              <span className="flex flex-wrap gap-1">
                <CautionBadges patientId={p.id} />
              </span>
            ),
          },
          { header: "年齢と性別", width: "w-28", cell: (p) => `${formatAge(p.birthDate, today)} ${p.sex}` },
          ...(isStayView
            ? [
                {
                  header: "病棟と病室",
                  width: "w-36",
                  cell: (p: Patient) => bedLabel(data, shownStay(p)!.roomId, shownStay(p)!.bed),
                },
                { header: "担当医", width: "w-28", cell: (p: Patient) => shownStay(p)!.doctor },
                {
                  header: view === "入院中" ? "入院" : view === "入院予定" ? "入院日" : "退院日",
                  width: "w-24",
                  cell: (p: Patient) => {
                    const found = shownStay(p)!;
                    if (view === "入院中") return `${stayDays(found, today)}日目`;
                    const on = view === "入院予定" ? found.admittedOn : found.dischargedOn;
                    return on ? formatShortDate(on) : "未定";
                  },
                },
              ]
            : [
                { header: "保険", width: "w-32", cell: (p: Patient) => insuranceLabel(p.insurance) },
                {
                  header: "最後の来院",
                  width: "w-24",
                  cell: (p: Patient) => {
                    const visit = lastVisit(p);
                    return visit ? formatShortDate(visit) : "―";
                  },
                },
                {
                  header: "入院",
                  width: "w-24",
                  cell: (p: Patient) => currentStay(p) && <Badge variant="accent">{currentStay(p)!.status}</Badge>,
                },
              ]),
        ]}
      />
      <PatientDialog
        open={isAdding}
        onOpenChange={setIsAdding}
        onSaved={(patient) => router.push(`/patients/${patient.id}/profile`)}
      />
    </ListLayout>
  );
}
