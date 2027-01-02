"use client";

import { PlusIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable, type Column } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { PatientSearchBox } from "@/components/layout/patient-search-box";
import { PATIENT_TAB_ICONS } from "@/components/layout/patient-tab-icons";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { AdmissionDialog } from "@/features/wards/admission-dialog";
import { formatBed } from "@/features/wards/bed";
import { graphql } from "@/gql";
import type { PatientListQuery } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useDoctors, useWards } from "@/lib/masters";
import { useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { useNow } from "@/lib/use-now";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { AlertBadges } from "./alert-badges";
import { PatientDialog } from "./patient-dialog";

/** 一度に出す人数。多いときは、絞り込んでもらう */
const LIMIT = 100;

const PATIENT_LIST = graphql(`
  query PatientList($category: PatientListCategory!, $search: String!, $doctorId: Long, $wardId: Long, $limit: Int!) {
    patientList(category: $category, search: $search, doctorId: $doctorId, wardId: $wardId, limit: $limit) {
      lastVisitedOn
      patient {
        age
        hasSameName
        alerts {
          ...PatientAlerts
        }
        patient {
          id
          patientNumber
          name
          kana
          sex
          note
        }
      }
      hospitalization {
        dayNumber
        hospitalization {
          status
          admittedOn
          dischargedOn
        }
        ward {
          name
        }
        room {
          name
        }
        location {
          bedPosition
        }
        doctor {
          name
        }
      }
    }
  }
`);

const PATIENT_COUNTS = graphql(`
  query PatientCounts($search: String!, $doctorId: Long, $wardId: Long) {
    patientListCounts(search: $search, doctorId: $doctorId, wardId: $wardId) {
      category
      count
    }
  }
`);

/** BR-233 */
const VIEWS = ["すべて", "入院中", "入院予定", "退院済み"] as const;
const TABS = [
  { label: "記録", path: "records" },
  { label: "データ", path: "data" },
  { label: "疾患", path: "diseases" },
  { label: "オーダー", path: "orders" },
  { label: "会計", path: "billing" },
  { label: "個人", path: "profile" },
  { label: "ファイル", path: "files" },
];

type Row = PatientListQuery["patientList"][number] & { id: string };

const bedOf = ({ hospitalization: stay }: Row) => (stay ? formatBed(stay) : "―");

const orUndecided = (date: string | null | undefined) => (date ? formatShortDate(date) : "未定");

const AGE: Column<Row> = {
  header: "年齢と性別",
  width: "w-28",
  cell: ({ patient }) => `${patient.age ?? "年齢不明"} ${patient.patient.sex}`,
};
const BED: Column<Row> = { header: "病棟と病室", width: "w-44", wrap: true, cell: bedOf };
const DOCTOR: Column<Row> = {
  header: "担当医",
  width: "w-28",
  cell: ({ hospitalization }) => hospitalization?.doctor?.name ?? "―",
};

const COLUMNS: Record<(typeof VIEWS)[number], Column<Row>[]> = {
  すべて: [
    AGE,
    {
      header: "最後の来院",
      width: "w-24",
      cell: ({ lastVisitedOn }) => (lastVisitedOn ? formatShortDate(lastVisitedOn) : "―"),
    },
    {
      header: "入院",
      width: "w-24",
      cell: ({ hospitalization: stay }) =>
        stay &&
        stay.hospitalization.status !== "退院済" && <Badge variant="accent">{stay.hospitalization.status}</Badge>,
    },
  ],
  入院中: [
    AGE,
    BED,
    DOCTOR,
    { header: "入院", width: "w-24", cell: ({ hospitalization }) => `${hospitalization?.dayNumber}日目` },
  ],
  入院予定: [
    AGE,
    BED,
    DOCTOR,
    { header: "入院日", width: "w-24", cell: (row) => orUndecided(row.hospitalization?.hospitalization.admittedOn) },
  ],
  退院済み: [
    AGE,
    BED,
    DOCTOR,
    { header: "退院日", width: "w-24", cell: (row) => orUndecided(row.hospitalization?.hospitalization.dischargedOn) },
  ],
};

/** S05 患者一覧（UC-014） */
export function PatientsScreen() {
  const now = useNow();
  return now && <Patients today={now.slice(0, 10)} />;
}

function Patients({ today }: { today: string }) {
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  // 氏名は個人情報なので URL に入れない（NFR-030）
  const [keyword, setKeyword] = useState("");
  const [isAdding, setIsAdding] = useState(false);
  const [isAdmitting, setIsAdmitting] = useState(false);
  const doctors = useDoctors(today);
  const wards = useWards(today);

  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const doctorId = params.get("doctor");
  const wardId = params.get("ward");
  const filter = {
    search: useDebounced(keyword.trim()),
    doctorId: doctorId ? Number(doctorId) : null,
    wardId: wardId ? Number(wardId) : null,
  };
  const query = useData(PATIENT_LIST, { ...filter, category: view, limit: LIMIT });
  const counts = useData(PATIENT_COUNTS, filter).data?.patientListCounts;
  const countOf = (label: string) => counts?.find(({ category }) => category === label)?.count;
  const rows: Row[] = (query.data?.patientList ?? []).map((row) => ({ ...row, id: String(row.patient.patient.id) }));
  const selected = rows.find((row) => row.id === params.get("selected"))?.patient;

  return (
    <ListLayout
      title="患者"
      panelLabel="選んだ患者"
      menu={VIEWS.map((label) => (
        <ListMenuItem
          key={label}
          label={label}
          count={countOf(label)}
          selected={view === label}
          onSelect={() => setParam("view", label)}
        />
      ))}
      search={<PatientSearchBox placeholder="患者番号、氏名" value={keyword} onChange={setKeyword} />}
      filters={
        <>
          <FilterSelect
            label="担当医"
            value={doctorId ?? ALL}
            options={doctors}
            onChange={(value) => setParam("doctor", value)}
          />
          <FilterSelect
            label="病棟"
            value={wardId ?? ALL}
            options={wards}
            onChange={(value) => setParam("ward", value)}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{selected.patient.name}</h2>
              <p className="text-xs text-muted-foreground">
                {selected.patient.patientNumber}　{selected.age ?? "年齢不明"} {selected.patient.sex}
              </p>
              {selected.patient.note && <p className="mt-3 rounded-lg bg-paper px-3 py-2">{selected.patient.note}</p>}
            </div>
            <ActionGroup>
              {TABS.map((tab) => (
                <ActionItem
                  key={tab.path}
                  icon={PATIENT_TAB_ICONS[tab.label]}
                  opensScreen
                  onClick={() => router.push(`/patients/${selected.patient.id}/${tab.path}`)}
                >
                  {tab.label}
                </ActionItem>
              ))}
            </ActionGroup>
            <ActionGroup>
              <ActionItem onClick={() => setIsAdmitting(true)}>入院を登録</ActionItem>
            </ActionGroup>
          </>
        ) : (
          <EmptyPanel>一覧から患者を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle
        title={view === "すべて" ? "患者一覧" : view}
        note={
          query.data &&
          (rows.length < LIMIT ? `${rows.length}件` : `初めの ${LIMIT}件。ほかの人は、番号や氏名で探してください`)
        }
      >
        <Button className="font-bold" onClick={() => setIsAdding(true)}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          患者を登録
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            number={(row) => row.patient.patient.patientNumber}
            title={(row) => row.patient.patient.name}
            titleHeader="患者"
            detail={({ patient: { patient, alerts, hasSameName } }) => (
              <>
                {patient.kana}
                <span className="ml-3 inline-flex flex-wrap gap-1 align-middle empty:hidden">
                  {hasSameName && <Badge variant="pending">同姓同名</Badge>}
                  <AlertBadges patientId={patient.id} alerts={alerts} />
                </span>
              </>
            )}
            selectedId={selected && String(selected.patient.id)}
            onSelect={(id) => setParam("selected", id)}
            columns={COLUMNS[view]}
          />
        )}
      </Loaded>
      {isAdmitting && selected && (
        <AdmissionDialog
          today={today}
          patient={selected.patient}
          onClose={() => setIsAdmitting(false)}
          onSaved={(id) => router.push(`/wards?view=入室予定&selected=${id}`)}
        />
      )}
      {isAdding && (
        <PatientDialog
          onClose={() => setIsAdding(false)}
          onSaved={(patient) => router.push(`/patients/${patient.id}/profile`)}
        />
      )}
    </ListLayout>
  );
}
