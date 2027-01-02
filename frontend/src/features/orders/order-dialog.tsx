"use client";

import { FormDialog, YES } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { StandardRehabilitationLimitQueryVariables } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { AllergyNote } from "./allergy-note";
import { useSaveOrder, type Encounter, type OrderEntry } from "./order-actions";
import { initialValues, ORDER_FORMS, ORDER_PARTS, withParts, type FormOrderKind } from "./order-forms";
import { useOrderMasters } from "./order-masters";
import { SLIP_NAMES, SlipPatient } from "./order-slip";
import type { OrderKind, OrderView } from "./order-view";
import { PrescriptionDialog } from "./prescription-dialog";

const REHABILITATION_LIMIT = graphql(`
  query StandardRehabilitationLimit(
    $diseaseCategory: RehabilitationOrderDetailDiseaseCategory!
    $startDateForLimit: Date!
  ) {
    standardRehabilitationLimit(diseaseCategory: $diseaseCategory, startDateForLimit: $startDateForLimit)
  }
`);

/** 入力のときに、薬剤か食品のアレルギーを見せる種類（BR-224） */
const SHOWS_ALLERGIES: OrderKind[] = ["処方", "注射", "食事"];

/** previous は直す元、copyOf は複製する元 */
export type OrderTarget = { kind: OrderKind; previous?: OrderView; copyOf?: OrderView };

type Props = {
  target: OrderTarget;
  patientId: number;
  encounter: Encounter;
  /** 職員が代わりに入力するときの担当医 */
  doctorId: number | null;
  /** 日本時間の今 */
  now: string;
  onClose: () => void;
};

/** D08 オーダーの入力 */
export function OrderDialog({ target, encounter, doctorId, ...props }: Props) {
  const { kind, previous, copyOf } = target;
  const { patientId, now, onClose } = props;
  const isDoctor = useMe()?.staff.role === "医師";
  const save = useSaveOrder();
  const note = SHOWS_ALLERGIES.includes(kind) && <AllergyNote patientId={patientId} kind={kind} />;

  async function saveAndClose<Kind extends OrderKind>(entry: OrderEntry<Kind>) {
    await save(entry, encounter, isDoctor ? null : doctorId);
    onClose();
  }

  if (kind === "処方") {
    return (
      <PrescriptionDialog
        patientId={patientId}
        isInpatient={encounter.hospitalizationId !== undefined}
        hospitalizationId={encounter.hospitalizationId}
        previous={previous}
        copyOf={copyOf}
        today={now.slice(0, 10)}
        isDoctor={isDoctor}
        note={note}
        onSave={saveAndClose}
        onClose={onClose}
      />
    );
  }
  return (
    <OrderFormDialog
      {...props}
      target={target}
      kind={kind}
      isInpatient={encounter.hospitalizationId !== undefined}
      note={note}
      onSave={saveAndClose}
    />
  );
}

/** 処方のほかは、どれも同じ部品で入力する */
function OrderFormDialog({
  target: { previous, copyOf },
  kind,
  patientId,
  isInpatient,
  now,
  note,
  onSave,
  onClose,
}: Omit<Props, "encounter" | "doctorId"> & {
  kind: FormOrderKind;
  isInpatient: boolean;
  note: React.ReactNode;
  onSave: (entry: OrderEntry) => Promise<unknown>;
}) {
  const on = now.slice(0, 10);
  const masters = useOrderMasters({ on, patientId, needsBlood: kind === "輸血" });
  const form = ORDER_FORMS[kind];
  const context = { on, now, isInpatient, masters, source: previous ?? copyOf, isChange: !!previous };
  if (!masters) return null;

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${kind}を${previous ? "直す" : copyOf ? "複製" : "追加"}`}
      description={form.description}
      fields={withParts(kind, form.fields(context))}
      slip={{
        name: SLIP_NAMES[kind],
        head: <SlipPatient patientId={patientId} today={on} />,
        parts: ORDER_PARTS[kind].parts,
      }}
      initial={initialValues(kind, context)}
      validate={(values) => form.validate?.(values, context) ?? {}}
      onValuesChange={form.onValuesChange}
      note={(values) => (
        <div className="flex flex-col gap-2.5">
          {note}
          {kind === "リハビリ" && values.category && values.countedFrom && (
            <RehabilitationLimit diseaseCategory={values.category as "運動器"} startDateForLimit={values.countedFrom} />
          )}
        </div>
      )}
      onSave={(values, acceptsWarnings) =>
        onSave({
          kind,
          input: form.input(values, context),
          previous,
          // もう投薬した注射は、実施した日のオーダーにする
          startDate:
            values.undecided === YES
              ? null
              : values.isDone === YES
                ? values.performedAt.slice(0, 10)
                : values.startDate,
          note: values.note ?? previous?.order.note,
          acceptsWarnings,
        })
      }
    />
  );
}

/** 標準的算定日数に達する日を、目安として示す（BR-237） */
function RehabilitationLimit(variables: StandardRehabilitationLimitQueryVariables) {
  const { data } = useData(REHABILITATION_LIMIT, variables);
  return (
    data && (
      <Notice tone="info">
        標準的算定日数に達する日は、{formatShortDate(data.standardRehabilitationLimit)} です。
      </Notice>
    )
  );
}
