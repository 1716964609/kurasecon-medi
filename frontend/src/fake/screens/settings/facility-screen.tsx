"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { FormDialog, YES } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Button } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import { MasterSection } from "./master-section";
import { ROOM_MASTER, WARD_MASTER } from "./masters";
import { SettingsLayout } from "./settings-layout";
import { useCanEditMasters } from "./use-master";

const TABS = ["医療機関", "病棟", "病室"] as const;

/** S28 施設（UC-001） */
export function FacilityScreen() {
  const [tab, setTab] = useState<(typeof TABS)[number]>("医療機関");
  return (
    <SettingsLayout current="施設">
      <div className="mb-5">
        <Chips label="設定する対象" options={TABS} value={tab} onChange={setTab} />
      </div>
      {tab === "医療機関" && <Institution />}
      {tab === "病棟" && <MasterSection key="病棟" master={WARD_MASTER} />}
      {tab === "病室" && <MasterSection key="病室" master={ROOM_MASTER} />}
    </SettingsLayout>
  );
}

function Institution() {
  const { data, update } = useFakeStore();
  const canEdit = useCanEditMasters();
  const [isEditing, setIsEditing] = useState(false);
  const { institution } = data;
  const rows: [string, string][] = [
    ["医療機関名", institution.name],
    ["医療機関番号", institution.number],
    ["住所", institution.address],
    ["電話番号", institution.phone],
    ["労災保険指定機関番号", institution.laborNumber],
    ["責任者", institution.director],
    ["非課税の医療機関", institution.isTaxExempt ? "はい" : "いいえ"],
    ["リフィル処方", institution.usesRefill ? "使う" : "使わない"],
  ];

  return (
    <>
      <ScreenTitle title="医療機関">
        <Button disabled={!canEdit} onClick={() => setIsEditing(true)}>
          直す
        </Button>
      </ScreenTitle>
      <dl className="grid max-w-3xl grid-cols-[12rem_1fr] gap-y-3 rounded-lg bg-muted px-6 py-5">
        {rows.map(([label, value]) => (
          <div key={label} className="contents">
            <dt className="text-muted-foreground">{label}</dt>
            <dd className="font-medium">{value || "―"}</dd>
          </div>
        ))}
      </dl>
      <FormDialog
        open={isEditing}
        onOpenChange={setIsEditing}
        wide
        title="医療機関の情報を直す"
        fields={[
          { name: "name", label: "医療機関名", required: true, width: "half" },
          { name: "number", label: "医療機関番号", required: true, width: "half" },
          { name: "address", label: "住所", required: true },
          { name: "phone", label: "電話番号", width: "half" },
          { name: "laborNumber", label: "労災保険指定機関番号", width: "half" },
          { name: "director", label: "責任者", width: "half" },
          { name: "isTaxExempt", label: "非課税の医療機関", type: "check", width: "half" },
          { name: "usesRefill", label: "リフィル処方を使う", type: "check", width: "half" },
        ]}
        initial={{
          ...institution,
          isTaxExempt: institution.isTaxExempt ? YES : "",
          usesRefill: institution.usesRefill ? YES : "",
        }}
        onSave={(values) => {
          update((d) => ({
            institution: {
              ...d.institution,
              ...values,
              isTaxExempt: values.isTaxExempt === YES,
              usesRefill: values.usesRefill === YES,
            },
          }));
          setIsEditing(false);
        }}
      />
    </>
  );
}
