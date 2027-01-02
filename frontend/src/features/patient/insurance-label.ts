/** 例：保険者番号 99999997　記号・番号 架空・18 */
export const insuranceNumbers = ({
  insurerNumber,
  symbol,
  number,
}: {
  insurerNumber: string;
  symbol: string | null;
  number: string;
}) =>
  [
    insurerNumber && `保険者番号 ${insurerNumber}`,
    number && `記号・番号 ${[symbol, number].filter(Boolean).join("・")}`,
  ]
    .filter(Boolean)
    .join("　");

/** 例：国保 3割。自費のときは割合を付けない */
export function insuranceLabel({ insuranceSystem, burdenRate }: { insuranceSystem: string; burdenRate: number }) {
  return insuranceSystem === "自費" ? "自費" : `${insuranceSystem} ${burdenRate}割`;
}
