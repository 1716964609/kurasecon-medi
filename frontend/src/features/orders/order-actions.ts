import { graphql } from "@/gql";
import type {
  AccountingRequestInput,
  ImagingOrderInput,
  InjectionInput,
  LabTestOrderInput,
  MealOrderInput,
  OrderChangeInput,
  OrderHeaderInput,
  PhysiologicalOrderInput,
  PrescriptionInput,
  RehabilitationInput,
  TransfusionInput,
  TypedDocumentString,
} from "@/gql/graphql";
import { useAction } from "@/lib/query";
import type { OrderKind, OrderView } from "./order-view";

/** 種類ごとの入力。オーダーを出すときと、直すときで同じ */
export type OrderInputs = {
  処方: PrescriptionInput;
  注射: InjectionInput;
  検体検査: LabTestOrderInput;
  生体検査: PhysiologicalOrderInput;
  照射: ImagingOrderInput;
  リハビリ: RehabilitationInput;
  食事: MealOrderInput;
  会計依頼: AccountingRequestInput;
  輸血: TransfusionInput;
};

type Documents<Variables> = {
  [Kind in OrderKind]: TypedDocumentString<unknown, Variables & { input: OrderInputs[Kind] }>;
};

const PLACE: Documents<{ header: OrderHeaderInput }> = {
  処方: graphql(`
    mutation OrderPrescription($header: OrderHeaderInput!, $input: PrescriptionInput!) {
      orderPrescription(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  注射: graphql(`
    mutation OrderInjection($header: OrderHeaderInput!, $input: InjectionInput!) {
      orderInjection(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  検体検査: graphql(`
    mutation OrderLabTests($header: OrderHeaderInput!, $input: LabTestOrderInput!) {
      orderLabTests(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  生体検査: graphql(`
    mutation OrderPhysiologicalTests($header: OrderHeaderInput!, $input: PhysiologicalOrderInput!) {
      orderPhysiologicalTests(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  照射: graphql(`
    mutation OrderImaging($header: OrderHeaderInput!, $input: ImagingOrderInput!) {
      orderImaging(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  リハビリ: graphql(`
    mutation OrderRehabilitation($header: OrderHeaderInput!, $input: RehabilitationInput!) {
      orderRehabilitation(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  食事: graphql(`
    mutation OrderMeal($header: OrderHeaderInput!, $input: MealOrderInput!) {
      orderMeal(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  会計依頼: graphql(`
    mutation RequestAccounting($header: OrderHeaderInput!, $input: AccountingRequestInput!) {
      requestAccounting(header: $header, input: $input) {
        doctorName
      }
    }
  `),
  輸血: graphql(`
    mutation OrderTransfusion($header: OrderHeaderInput!, $input: TransfusionInput!) {
      orderTransfusion(header: $header, input: $input) {
        doctorName
      }
    }
  `),
};

const CHANGE: Omit<Documents<{ id: number; change: OrderChangeInput }>, "リハビリ"> = {
  処方: graphql(`
    mutation ChangePrescription($id: Long!, $change: OrderChangeInput!, $input: PrescriptionInput!) {
      changePrescription(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  注射: graphql(`
    mutation ChangeInjection($id: Long!, $change: OrderChangeInput!, $input: InjectionInput!) {
      changeInjection(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  検体検査: graphql(`
    mutation ChangeLabTests($id: Long!, $change: OrderChangeInput!, $input: LabTestOrderInput!) {
      changeLabTests(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  生体検査: graphql(`
    mutation ChangePhysiologicalTests($id: Long!, $change: OrderChangeInput!, $input: PhysiologicalOrderInput!) {
      changePhysiologicalTests(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  照射: graphql(`
    mutation ChangeImaging($id: Long!, $change: OrderChangeInput!, $input: ImagingOrderInput!) {
      changeImaging(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  食事: graphql(`
    mutation ChangeMeal($id: Long!, $change: OrderChangeInput!, $input: MealOrderInput!) {
      changeMeal(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  会計依頼: graphql(`
    mutation ChangeAccountingRequest($id: Long!, $change: OrderChangeInput!, $input: AccountingRequestInput!) {
      changeAccountingRequest(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
  輸血: graphql(`
    mutation ChangeTransfusion($id: Long!, $change: OrderChangeInput!, $input: TransfusionInput!) {
      changeTransfusion(id: $id, change: $change, input: $input) {
        doctorName
      }
    }
  `),
};

const UPDATE_REHABILITATION = graphql(`
  mutation UpdateRehabilitation($orderId: Long!, $startDate: Date!, $note: String, $input: RehabilitationInput!) {
    updateRehabilitation(orderId: $orderId, startDate: $startDate, note: $note, input: $input) {
      doctorName
    }
  }
`);

/** 取り消したオーダーを、実施する職員が確かめる（UC-047 の A6） */
export const CONFIRM_CANCELLATION = graphql(`
  mutation ConfirmOrderCancellation($id: Long!) {
    confirmOrderCancellation(id: $id) {
      doctorName
    }
  }
`);

/** オーダーを出す相手。受付か入院の、どちらか一つ */
export type Encounter =
  { sessionId: number; hospitalizationId?: undefined } | { sessionId?: undefined; hospitalizationId: number };

/** 入力の画面から受け取る内容。直すときは previous を渡す */
export type OrderEntry<Kind extends OrderKind = OrderKind> = {
  kind: Kind;
  input: OrderInputs[Kind];
  previous?: OrderView;
  /** 空なら日付未定 */
  startDate: string | null;
  note?: string | null;
  acceptsWarnings: boolean;
  /** 中身を一行で表したもの。セットに入れるときに見せる */
  summary?: string;
};

/** オーダーを新しく出すか、直す。doctorId は、職員が代わりに入力するときの担当医 */
export function useSaveOrder() {
  const act = useAction();
  return <Kind extends OrderKind>(entry: OrderEntry<Kind>, encounter: Encounter, doctorId: number | null) => {
    const { kind, input, previous, startDate, acceptsWarnings } = entry;
    const note = entry.note ?? null;
    const common = { startDate, isDateUndecided: startDate === null, note, acceptsWarnings };
    if (!previous) return act(PLACE[kind], { header: { ...encounter, ...common, doctorId }, input });
    const { id, insuranceCombinationId } = previous.order;
    if (kind === "リハビリ") {
      const rehabilitation = input as RehabilitationInput;
      return act(UPDATE_REHABILITATION, { orderId: id, startDate: startDate!, note, input: rehabilitation });
    }
    const document = CHANGE[kind as Exclude<OrderKind, "リハビリ">];
    return act(document as Documents<{ id: number; change: OrderChangeInput }>[Kind], {
      id,
      change: { ...common, insuranceCombinationId },
      input,
    });
  };
}
