"use client";

import { Barcode } from "@/components/barcode";
import { PrintDialog } from "@/components/print-dialog";
import { graphql } from "@/gql";
import type { PrintPatientLabelMutation } from "@/gql/graphql";
import { formatDate } from "@/lib/format";
import { formatBed } from "./bed";

export const PRINT_PATIENT_LABEL = graphql(`
  mutation PrintPatientLabel($kind: BarcodeLabelKind!, $patientId: Long!) {
    printLabels(kind: $kind, patientId: $patientId) {
      kind
      label {
        code
      }
      patient {
        patientNumber
        name
        kana
        birthDate
        sex
      }
      stay {
        ward {
          name
        }
        room {
          name
          bedCount
        }
        location {
          bedPosition
        }
        department {
          name
        }
        doctor {
          name
        }
      }
    }
  }
`);

export type PatientLabel = PrintPatientLabelMutation["printLabels"][number];

/** D18 のうち、リストバンドとベッドネーム（UC-048） */
export function PatientLabelDialog({
  sheet: { kind, label, patient, stay },
  onClose,
}: {
  sheet: PatientLabel;
  onClose: () => void;
}) {
  return (
    <PrintDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${kind}のプレビュー`}
      fileName={[kind, patient.patientNumber]}
    >
      <div className="m-auto flex w-full flex-col items-center gap-4 rounded-lg border-2 border-black px-6 py-5">
        <div className="self-start">
          <p className="text-2xl font-bold">{patient.name} 様</p>
          <p>{patient.kana}</p>
          <p className="mt-2 text-sm">
            {patient.patientNumber}　{patient.birthDate && `${formatDate(patient.birthDate)}生　`}
            {patient.sex}
          </p>
          {kind === "ベッドネーム" && stay && (
            <p className="text-sm">
              {formatBed(stay)}　{stay.department?.name}　担当 {stay.doctor?.name}
            </p>
          )}
        </div>
        <Barcode value={label!.code} />
      </div>
    </PrintDialog>
  );
}
