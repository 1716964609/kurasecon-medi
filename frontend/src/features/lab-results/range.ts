import { plain } from "@/features/orders/order-summary";

type Range = { lowerLimit: string | null; upperLimit: string | null };

const formatLimit = (limit: string | null) => (limit === null ? "" : plain(limit));

/** 基準値。例：3000～9000、～0.3 */
export const formatRange = (range: Range | null) =>
  range ? `${formatLimit(range.lowerLimit)}～${formatLimit(range.upperLimit)}` : "―";
