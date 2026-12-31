"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { nextId, useFakeStore } from "@/fake/store";
import { formatYen } from "@/lib/money";

/** 差額ベッドを徴収できない場合（BR-146） */
const ROOM_BLOCKERS = [
  { name: "isTherapeutic", label: "治療のために個室が必要" },
  { name: "isWardReason", label: "病棟の管理の都合による" },
];

function isRoom(values: FormValues) {
  return values.serviceName?.startsWith("差額ベッド") ?? false;
}

/** D17 保険外費用の同意（UC-057） */
export function ConsentDialog({
  patientId,
  open,
  onOpenChange,
}: {
  patientId: string;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const { data, update } = useFakeStore();
  const services = data.nonInsuredServices.filter((service) => service.needsConsent);
  const serviceOf = (values: FormValues) => services.find((service) => service.name === values.serviceName);
  const isBlocked = (values: FormValues) =>
    isRoom(values) && ROOM_BLOCKERS.some((blocker) => values[blocker.name] === YES);

  const files = data.patientFiles.filter((file) => file.patientId === patientId && file.folder === "同意書");

  return (
    <FormDialog
      open={open}
      onOpenChange={onOpenChange}
      title="保険外費用の同意"
      description="同意書のある費用だけを、同意日から会計に入れます。"
      fields={[
        {
          name: "serviceName",
          label: "費用",
          type: "select",
          options: services.map((service) => service.name),
          required: true,
        },
        ...ROOM_BLOCKERS.map((blocker) => ({
          ...blocker,
          type: "check" as const,
          width: "half" as const,
          when: isRoom,
        })),
        { name: "explained", label: "内容と金額を説明した", type: "check", width: "half" },
        { name: "signed", label: "同意書に署名をもらった", type: "check", width: "half" },
        { name: "agreedOn", label: "同意日", type: "date", required: true, width: "half" },
        {
          name: "file",
          label: "同意書のファイル",
          type: "select",
          options: files.map((file) => file.title),
          width: "half",
        },
      ]}
      initial={{ agreedOn: data.now.slice(0, 10) }}
      validate={(values) => ({
        serviceName: isBlocked(values) ? "この場合は徴収できません。" : undefined,
        agreedOn:
          values.explained !== YES || values.signed !== YES ? "説明と署名が済んでから登録してください。" : undefined,
      })}
      note={(values) => {
        const service = serviceOf(values);
        if (!service) return null;
        return isBlocked(values) ? (
          <Notice tone="problem" title="徴収できません">
            治療に必要な個室と、病棟の都合による個室では、差額を受け取れません。
          </Notice>
        ) : (
          <Notice tone="info" title="説明する内容">
            {service.name}は、保険の対象外です。1 日または 1 回につき {formatYen(service.amount)}（税込）がかかります。
          </Notice>
        );
      }}
      action="同意を登録"
      onSave={(values) => {
        const service = serviceOf(values)!;
        update((d) => ({
          consents: [
            // 金額か内容が変わったときは、前の同意を無効にする（UC-057 の A3）
            ...d.consents.map((c) =>
              c.patientId === patientId && c.serviceName === service.name && !c.revokedOn
                ? { ...c, revokedOn: values.agreedOn }
                : c,
            ),
            {
              id: nextId(d.consents),
              patientId,
              serviceName: service.name,
              amount: service.amount,
              explainedAt: d.now,
              explainedBy: d.currentStaff,
              agreedOn: values.agreedOn,
              fileId: files.find((file) => file.title === values.file)?.id,
            },
          ],
        }));
        onOpenChange(false);
      }}
    />
  );
}
