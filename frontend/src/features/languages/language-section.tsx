"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Button } from "@/components/ui/button";
import { formatShortDate } from "@/lib/format";
import { useStaffName } from "@/lib/use-me";
import { usePatientLanguage } from "./language";
import { LanguageDialog } from "./language-dialog";
import { NameDialog, type NameTarget } from "./name-dialog";

/** S11 の「氏名の表記と言語」（UC-099） */
export function LanguageSection({ patientId }: { patientId: number }) {
  const query = usePatientLanguage(patientId);
  const staffName = useStaffName();
  const [isEditing, setIsEditing] = useState(false);
  const [name, setName] = useState<NameTarget | null>(null);

  return (
    <Section
      title="氏名の表記と言語"
      actions={
        <>
          <Button variant="secondary" size="sm" onClick={() => setName({})}>
            表記を足す
          </Button>
          <Button variant="secondary" size="sm" disabled={!query.data} onClick={() => setIsEditing(true)}>
            言語と配慮
          </Button>
        </>
      }
    >
      <Loaded query={query}>
        {({ patientLanguage: language }) => (
          <>
            {language.suggestedName && (
              <Notice
                tone="pending"
                title="保険の資格確認で、違う氏名が返りました"
                action="同じ人だと確かめて、表記に足す"
                onAction={() => setName({ name: language.suggestedName!, source: "保険の資格確認" })}
              >
                {language.suggestedName}
              </Notice>
            )}
            <dl className="grid grid-cols-[9rem_1fr_7rem_1fr] gap-y-2.5 rounded-lg bg-muted px-5 py-4">
              <dt className="text-muted-foreground">話せる言語</dt>
              <dd>{language.spokenLanguage ?? "登録なし（日本語）"}</dd>
              <dt className="text-muted-foreground">通訳</dt>
              <dd>{language.needsInterpreter ? "必要" : "不要"}</dd>
              <dt className="text-muted-foreground">配慮してほしいこと</dt>
              <dd className="col-span-3 whitespace-pre-wrap">{language.careRequest ?? "―"}</dd>
            </dl>
            {language.names.length > 0 && (
              <DataTable
                rows={language.names.map((item) => ({ ...item, id: String(item.id) }))}
                title={(row) => row.name}
                titleHeader="表記"
                columns={[
                  { header: "種類", width: "w-28", cell: (row) => row.kind },
                  { header: "確かめたもの", width: "w-36", cell: (row) => row.source },
                  {
                    header: "確かめた人",
                    width: "w-48",
                    cell: (row) => `${formatShortDate(row.confirmedAt)}　${staffName(row.confirmedBy)}`,
                  },
                  {
                    header: "操作",
                    width: "w-20",
                    cell: (row) => (
                      <Button
                        variant="ghost"
                        size="xs"
                        aria-label={`${row.name}を直す`}
                        onClick={() => setName({ ...row, id: Number(row.id) })}
                      >
                        直す
                      </Button>
                    ),
                  },
                ]}
              />
            )}
            {isEditing && <LanguageDialog language={language} onClose={() => setIsEditing(false)} />}
          </>
        )}
      </Loaded>
      {name && <NameDialog target={name} patientId={patientId} onClose={() => setName(null)} />}
    </Section>
  );
}
