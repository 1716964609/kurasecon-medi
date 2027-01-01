"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Refusal } from "@/components/refusal";
import { usePatientFiles } from "@/features/files/patient-files";
import { AnswerButtons, BilingualPhrase, PatientView } from "@/features/languages/patient-view";
import { graphql } from "@/gql";
import { fileUrl } from "@/lib/api";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { nameOf, type PatientForeignMedicine } from "./foreign-medicine";

const CONFIRM = graphql(`
  mutation ConfirmForeignMedicineByPatient($id: Long!, $usageByPatient: String!) {
    confirmForeignMedicineByPatient(id: $id, usageByPatient: $usageByPatient) {
      ...PatientForeignMedicineFields
    }
  }
`);

const REMOVE = graphql(`
  mutation DeletePatientForeignMedicine($id: Long!) {
    deletePatientForeignMedicine(id: $id)
  }
`);

/** 患者に、薬と飲み方を確かめてもらう（UC-100 の手順 5、6） */
export function PatientConfirmView({
  view,
  language,
  onClose,
}: {
  view: PatientForeignMedicine;
  language: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { reasons, submit } = useSubmit();
  const [isAnswered, setIsAnswered] = useState(false);
  const { record } = view;
  const photo = usePatientFiles(record.patientId, { enabled: record.photoFileId !== null }).data?.patientFiles.find(
    ({ id }) => id === record.photoFileId,
  );

  if (isAnswered) {
    return (
      <FormDialog
        open
        onOpenChange={(open) => !open && onClose()}
        title={nameOf(view)}
        description={<BilingualPhrase name="飲み方" language={language} className="text-base" />}
        fields={[
          {
            name: "usageByPatient",
            label: "患者が言った、飲み方と目的",
            type: "textarea",
            required: true,
            maxLength: 500,
          },
        ]}
        initial={{ usageByPatient: record.usageByPatient ?? "" }}
        onSave={async ({ usageByPatient }) => {
          await act(CONFIRM, { id: record.id, usageByPatient });
          onClose();
        }}
      />
    );
  }
  return (
    <PatientView title="薬の確認" language={language} onClose={onClose}>
      <div className="flex flex-1 items-center gap-10">
        {photo && (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={fileUrl(photo.storageKey)} alt="薬の箱" className="max-h-96 max-w-1/2 rounded-xl object-contain" />
        )}
        <p className="text-2xl leading-loose font-bold whitespace-pre-wrap">{record.readText}</p>
      </div>
      <Refusal reasons={reasons} />
      <AnswerButtons
        label="患者の答え"
        answers={["はい", "違います"]}
        language={language}
        onAnswer={(answer) =>
          answer === "はい"
            ? setIsAnswered(true)
            : submit(async () => {
                await act(REMOVE, { id: record.id });
                onClose();
              })
        }
      />
    </PatientView>
  );
}
