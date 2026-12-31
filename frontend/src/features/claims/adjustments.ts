import type { AdjustmentFieldsFragment, NoticeFieldsFragment } from "@/gql/graphql";

type Notice = NoticeFieldsFragment;

/** 通知の変更箇所 1 件。通知とレセプトの内容も一緒に持つ */
export type AdjustmentRow = AdjustmentFieldsFragment & {
  id: string;
  notice: Notice["notice"];
  receipt: Omit<Notice["receipts"][number], "adjustments">;
};

export const toRows = (notices: Notice[]): AdjustmentRow[] =>
  notices.flatMap(({ notice, receipts }) =>
    receipts.flatMap(({ adjustments, ...receipt }) =>
      adjustments.map((view) => ({ ...view, id: String(view.adjustment.id), notice, receipt })),
    ),
  );
