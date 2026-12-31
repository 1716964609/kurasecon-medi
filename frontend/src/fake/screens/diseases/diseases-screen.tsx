"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { accidentOptions } from "@/fake/screens/accidents/combination";
import { PatientLayout, withPatient } from "@/fake/screens/layout/patient-layout";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import { DPC_ROLES, OUTCOMES, type Disease, type Patient } from "@/fake/types";
import { DpcDialog } from "@/fake/screens/dpc/dpc-dialog";
import { formatShortDate } from "@/lib/format";
import { useDocuments } from "@/fake/screens/consultation/use-documents";
import { ALL_RECEIPTS, receiptOptions } from "@/fake/screens/patient/combinations";
import { DiseaseDialog } from "./disease-dialog";

const VIEWS = ["続いている", "転帰あり", "すべて"] as const;

/** S08 疾患（UC-029、UC-063） */
export const DiseasesScreen = withPatient(function Diseases({ patient }: { patient: Patient }) {
  const { data, update } = useFakeStore();
  const [view, setView] = useState<(typeof VIEWS)[number]>("続いている");
  const [checked, setChecked] = useState<string[]>([]);
  const [dialog, setDialog] = useState<"追加" | "転帰" | "DPC" | null>(null);
  const [editing, setEditing] = useState<Disease | null>(null);

  const { addDiseases } = useDocuments();

  const today = data.now.slice(0, 10);
  const receipts = receiptOptions(data, patient, today);
  const accidents = accidentOptions(data, patient.id);
  const stay = data.hospitalizations.find(
    (h) => h.patientId === patient.id && (h.status === "入院中" || h.status === "退院予定"),
  );
  const ward = data.wards.find((w) => w.id === data.rooms.find((r) => r.id === stay?.roomId)?.wardId);
  const diseases = data.diseases
    .filter((d) => d.patientId === patient.id)
    .filter((d) => view === "すべて" || (view === "転帰あり") === (d.outcome !== undefined))
    .sort((a, b) => Number(b.isMain) - Number(a.isMain) || b.startDate.localeCompare(a.startDate));

  function change(ids: string[], values: Partial<Disease>) {
    update((d) => ({ diseases: d.diseases.map((x) => (ids.includes(x.id) ? { ...x, ...values } : x)) }));
  }

  return (
    <PatientLayout patient={patient} currentTab="疾患">
      <div className="flex items-center gap-2.5">
        <Chips
          label="表示"
          options={VIEWS}
          value={view}
          onChange={(value) => {
            setView(value);
            setChecked([]);
          }}
        />
        <div className="ml-auto flex gap-2.5">
          {ward?.isDpc && (
            <Button variant="secondary" onClick={() => setDialog("DPC")}>
              DPC 分類
            </Button>
          )}
          <Button variant="secondary" disabled={checked.length === 0} onClick={() => setDialog("転帰")}>
            転帰を入れる
          </Button>
          <Button className="font-bold" onClick={() => setDialog("追加")}>
            <PlusIcon data-icon="inline-start" aria-hidden />
            傷病名を追加
          </Button>
        </div>
      </div>
      <DataTable
        rows={diseases}
        title={(d) => d.displayName}
        titleHeader="傷病名"
        detail={(d) => d.icd10}
        checked={checked}
        onCheck={setChecked}
        columns={[
          {
            header: "区分",
            width: "w-48",
            cell: (d) => (
              <span className="flex gap-1.5">
                {d.isMain && <Badge variant="secondary">主病</Badge>}
                {d.isSuspected && <Badge variant="pending">疑い</Badge>}
                {d.proxyBy && (
                  <Badge variant="pending" title={`${d.proxyBy} さんが入力`}>
                    未承認
                  </Badge>
                )}
                <span>{d.scope}</span>
                {d.accidentId && <Badge variant="outline">事故</Badge>}
              </span>
            ),
          },
          ...(stay ? [{ header: "DPC での役割", width: "w-48", cell: (d: Disease) => d.dpcRole ?? "―" }] : []),
          { header: "載せるレセプト", width: "w-36", cell: (d) => d.receipt ?? ALL_RECEIPTS },
          { header: "開始日", width: "w-24", cell: (d) => formatShortDate(d.startDate) },
          {
            header: "転帰",
            width: "w-32",
            cell: (d) => (d.outcome ? `${d.outcome}　${formatShortDate(d.endDate!)}` : "―"),
          },
          {
            header: "操作",
            width: "w-18",
            cell: (d) => (
              <Button variant="ghost" size="xs" aria-label={`${d.displayName}を直す`} onClick={() => setEditing(d)}>
                直す
              </Button>
            ),
          },
        ]}
        empty="傷病名はありません。"
      />

      <DiseaseDialog
        open={dialog === "追加"}
        onOpenChange={(open) => !open && setDialog(null)}
        masters={data.diseaseMasters}
        receipts={receipts}
        accidents={accidents}
        today={today}
        defaultScope={stay ? "入院" : "外来"}
        onSave={(input) => {
          addDiseases([{ ...input, patientId: patient.id }]);
          setDialog(null);
        }}
      />
      <FormDialog
        open={dialog === "転帰"}
        onOpenChange={(open) => !open && setDialog(null)}
        title="転帰を入れる"
        description={`選んだ ${checked.length} 件に、同じ転帰を入れます。`}
        fields={[
          { name: "outcome", label: "転帰", type: "select", options: OUTCOMES, required: true, width: "half" },
          { name: "endDate", label: "転帰日", type: "date", required: true, width: "half" },
        ]}
        initial={{ endDate: today }}
        onSave={({ outcome, endDate }) => {
          change(checked, { outcome: outcome as Disease["outcome"], endDate });
          setChecked([]);
          setDialog(null);
        }}
      />
      {editing && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setEditing(null)}
          title="傷病名を直す"
          description={`${editing.displayName}　${editing.icd10}`}
          fields={[
            {
              name: "scope",
              label: "入外区分",
              type: "select",
              options: ["外来", "入院", "入院・外来"],
              required: true,
              width: "half",
            },
            { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
            { name: "receipt", label: "載せるレセプト", type: "select", options: receipts, required: true },
            {
              name: "accidentId",
              label: "原因の事故",
              type: "select",
              options: accidents,
              when: () => accidents.length > 0,
            },
            { name: "dpcRole", label: "DPC での役割", type: "select", options: DPC_ROLES, when: () => !!stay },
            { name: "outcome", label: "転帰", type: "select", options: OUTCOMES, width: "half" },
            { name: "endDate", label: "転帰日", type: "date", required: true, width: "half", when: (v) => !!v.outcome },
          ]}
          initial={{
            scope: editing.scope,
            startDate: editing.startDate,
            receipt: editing.receipt ?? ALL_RECEIPTS,
            accidentId: editing.accidentId ?? "",
            dpcRole: editing.dpcRole ?? "",
            outcome: editing.outcome ?? "",
            endDate: editing.endDate ?? today,
          }}
          validate={({ startDate, endDate, outcome, dpcRole }) => ({
            endDate: outcome && endDate < startDate ? "開始日より前にはできません。" : undefined,
            dpcRole:
              dpcRole &&
              data.diseases.some((d) => d.patientId === patient.id && d.id !== editing.id && d.dpcRole === dpcRole) &&
              dpcRole.startsWith("医療資源を")
                ? "この役割は、1 件だけに付けられます。"
                : undefined,
          })}
          onSave={(values) => {
            change([editing.id], {
              scope: values.scope as Disease["scope"],
              startDate: values.startDate,
              receipt: values.receipt === ALL_RECEIPTS ? undefined : values.receipt,
              accidentId: values.accidentId || undefined,
              dpcRole: (values.dpcRole || undefined) as Disease["dpcRole"],
              outcome: (values.outcome || undefined) as Disease["outcome"],
              endDate: values.outcome ? values.endDate : undefined,
            });
            setEditing(null);
          }}
        />
      )}
      <DpcDialog stay={dialog === "DPC" && stay ? stay : null} onClose={() => setDialog(null)} />
    </PatientLayout>
  );
});
