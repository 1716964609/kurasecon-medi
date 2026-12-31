/** 例：国保 3割。自費のときは割合を付けない */
export function insuranceLabel({ insuranceSystem, burdenRate }: { insuranceSystem: string; burdenRate: number }) {
  return insuranceSystem === "自費" ? "自費" : `${insuranceSystem} ${burdenRate}割`;
}
