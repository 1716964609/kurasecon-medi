"use client";

import { FormDialog, SEPARATOR, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { UninsuredExplanationInput } from "@/gql/graphql";
import { useAllWards } from "@/lib/masters";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";

const CHOICES = graphql(`
  query ConsentChoices($patientId: Long!, $on: Date!) {
    nonInsuredServices(on: $on) {
      id
      name
      priceWithTax
      selectiveKind
      needsConsent
    }
    hospitalizations(patientId: $patientId) {
      hospitalization {
        id
        status
      }
      ward {
        name
      }
      room {
        name
      }
    }
  }
`);

const CHECK = graphql(`
  query UninsuredChargeCheck($input: UninsuredExplanationInput!) {
    uninsuredChargeCheck(input: $input) {
      service {
        id
        name
      }
      canCollect
      reasons
      explanation
    }
  }
`);

const EXPLAIN = graphql(`
  mutation ExplainUninsuredCharges($input: UninsuredExplanationInput!) {
    explainUninsuredCharges(input: $input) {
      state
    }
  }
`);

/** D17 保険外費用の説明（UC-057 の手順 1～3）。いくつかの費用を、一度に説明できる */
export function ConsentDialog({
  patientId,
  today,
  onClose,
}: {
  patientId: number;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { data } = useData(CHOICES, { patientId, on: today });
  const wards = useAllWards();
  if (!data || wards.length === 0) return null;
  const services = data.nonInsuredServices.filter(({ needsConsent }) => needsConsent);
  // 差額ベッドは、今の入院か、これからの入院についてだけ同意を得る
  const stay = data.hospitalizations.find(({ hospitalization }) => hospitalization.status !== "退院済");
  /** 差額ベッドは、選定療養の費用に病室を付けて表す */
  const selective = services.filter(({ selectiveKind }) => selectiveKind === "選定療養").map(({ id }) => String(id));
  const canChooseRoom = ({ services: chosen }: FormValues) =>
    stay !== undefined && (chosen ?? "").split(SEPARATOR).some((id) => selective.includes(id));
  // 設定を変えると新しい 1 件になるので、今日使っているものだけを出し、今の病室は名前で探す
  const rooms = wards
    .filter(({ ward }) => !ward.validTo || ward.validTo >= today)
    .flatMap(({ ward, rooms }) =>
      rooms
        .filter(({ validTo }) => !validTo || validTo >= today)
        .map(({ id, name }) => ({ value: String(id), label: `${ward.name}　${name}` })),
    );
  const currentRoom = rooms.find(({ label }) => label === `${stay?.ward?.name}　${stay?.room?.name}`);
  const hasRoom = (values: FormValues) => canChooseRoom(values) && !!values.room;

  function toInput(values: FormValues): UninsuredExplanationInput {
    return {
      patientId,
      hospitalizationId: stay?.hospitalization.id ?? null,
      charges: (values.services || "")
        .split(SEPARATOR)
        .filter(Boolean)
        .map((id) => ({
          nonInsuredServiceId: Number(id),
          roomId: hasRoom(values) && selective.includes(id) ? Number(values.room) : null,
        })),
      isMedicallyNecessary: hasRoom(values) && values.isMedicallyNecessary === YES,
      isForWardConvenience: hasRoom(values) && values.isForWardConvenience === YES,
    };
  }

  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title="保険外の費用を説明する"
      description="徴収できるかを確かめて、内容と金額を患者に説明します。"
      fields={[
        {
          name: "services",
          label: "費用",
          type: "multi",
          options: services.map(({ id, name, priceWithTax }) => ({
            value: String(id),
            label: `${name}　${formatYen(Number(priceWithTax))}`,
          })),
          required: true,
        },
        {
          name: "room",
          label: "差額ベッドの病室",
          type: "select",
          options: rooms,
          when: canChooseRoom,
        },
        {
          name: "isMedicallyNecessary",
          label: "治療のために、個室が必要",
          type: "check",
          width: "half",
          when: hasRoom,
        },
        {
          name: "isForWardConvenience",
          label: "病棟の管理の都合による",
          type: "check",
          width: "half",
          when: hasRoom,
        },
      ]}
      initial={{ room: currentRoom?.value ?? "" }}
      note={(values) => <Explanations input={toInput(values)} />}
      action="説明したことを記録"
      onSave={async (values) => {
        await act(EXPLAIN, { input: toInput(values) });
        onClose();
      }}
    />
  );
}

function Explanations({ input }: { input: UninsuredExplanationInput }) {
  const { data } = useData(CHECK, { input }, { enabled: input.charges.length > 0 });
  if (input.charges.length === 0) return null;
  return (
    <div className="flex flex-col gap-2">
      {data?.uninsuredChargeCheck.map(({ service, canCollect, reasons, explanation }) => (
        <Notice
          key={service.id}
          tone={canCollect ? "info" : "problem"}
          title={canCollect ? "説明する内容" : `「${service.name}」は徴収できません`}
        >
          <span className="whitespace-pre-line">{canCollect ? explanation : `${reasons.join("。")}。`}</span>
        </Notice>
      ))}
    </div>
  );
}
