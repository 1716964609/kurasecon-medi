"use client";

import { useRouter } from "next/navigation";
import type { Institution } from "@/bff/session";
import { Notice } from "@/components/notice";
import { useFakeStore } from "@/fake/store";
import { selectInstitution } from "@/lib/api";
import { openFresh } from "@/lib/navigation";
import { useSubmit } from "@/lib/use-submit";

/** S02 医療機関の選択（UC-003 の手順 3） */
export function InstitutionsScreen({ institutions }: { institutions: Institution[] }) {
  const { isSending, error, submit } = useSubmit();
  return (
    <>
      <InstitutionList
        names={institutions.map((institution) => institution.name)}
        disabled={isSending}
        onSelect={(index) =>
          submit(async () => {
            await selectInstitution(institutions[index].id);
            openFresh("/reception");
          })
        }
      />
      {error && <Notice tone="problem">{error}</Notice>}
    </>
  );
}

/** バックエンドにつながないときの選択 */
export function SampleInstitutions() {
  const { data, update } = useFakeStore();
  const router = useRouter();
  return (
    <InstitutionList
      names={data.institutionNames}
      onSelect={(index) => {
        update((d) => ({ institution: { ...d.institution, name: d.institutionNames[index] } }));
        router.push("/reception");
      }}
    />
  );
}

function InstitutionList({
  names,
  disabled,
  onSelect,
}: {
  names: string[];
  disabled?: boolean;
  onSelect: (index: number) => void;
}) {
  return (
    <ul className="flex flex-wrap justify-center gap-4">
      {names.map((name, index) => (
        <li key={index}>
          <button
            type="button"
            disabled={disabled}
            className="flex h-36 w-64 flex-col items-center justify-center gap-2 rounded-xl bg-background px-4 text-lg font-bold outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring disabled:opacity-60"
            onClick={() => onSelect(index)}
          >
            {name}
          </button>
        </li>
      ))}
    </ul>
  );
}
